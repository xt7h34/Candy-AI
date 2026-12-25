package com.candyai

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Tells the person when a scheduled task has its answer: an alarm a few minutes after each run, then a look at the server. */
object TaskAlerts {
    private const val CHANNEL = "candy_tasks"
    private const val CODE = 7400

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("candy_tasks", Context.MODE_PRIVATE)

    private fun schedule(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, CODE, Intent(ctx, TaskReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (at == 0L) {
            am.cancel(pi)
            return
        }
        prefs(ctx).edit().putLong("next", at).apply()
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: Exception) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } catch (_: Exception) { }
        }
    }

    /** One alarm for the soonest thing to look at among all the tasks. */
    fun sync(ctx: Context, tasks: List<CandyTask>) {
        val now = System.currentTimeMillis()
        val p = prefs(ctx)
        val times = tasks.mapNotNull { t ->
            when {
                t.lastReplyId > p.getLong(t.id, 0L) -> now + 5_000
                t.running -> now + 2 * 60_000
                t.enabled -> t.nextRun + 3 * 60_000
                else -> null
            }
        }
        schedule(ctx.applicationContext, times.minOrNull() ?: 0L)
    }

    /** After a reboot: ring at the saved time, or right away if it has passed. */
    fun restore(ctx: Context) {
        val at = prefs(ctx).getLong("next", 0L)
        if (at > 0) schedule(ctx, maxOf(at, System.currentTimeMillis() + 60_000))
    }

    suspend fun check(ctx: Context) {
        val p = prefs(ctx)
        try {
            val tasks = withTimeout(8_000) { Api.tasks() }
            for (t in tasks) if (t.lastReplyId > p.getLong(t.id, 0L)) {
                show(ctx, t)
                p.edit().putLong(t.id, t.lastReplyId).apply()
            }
            p.edit().putInt("fails", 0).apply()
            sync(ctx, tasks)
        } catch (_: Exception) {
            // server unreachable: try again a few times, then give up until the app is opened
            val fails = p.getInt("fails", 0) + 1
            p.edit().putInt("fails", fails).apply()
            if (fails <= 6) schedule(ctx, System.currentTimeMillis() + 10 * 60_000)
        }
    }

    private fun show(ctx: Context, t: CandyTask) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.tasks), NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            ctx, t.id.hashCode(),
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_conv", t.conversationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(ctx)
        nm.notify(
            t.id.hashCode(),
            b.setSmallIcon(R.drawable.ic_edge_tile).setContentTitle(ctx.getString(R.string.tasks_ready)).setContentText(t.prompt)
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class TaskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context.applicationContext)
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { TaskAlerts.check(context.applicationContext) } finally { done.finish() }
        }
    }
}

/** «كل يوم 8 الصبح لخصيلي الأخبار»: the list of tasks and the form to add one. */
@Composable
fun TasksScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<CandyTask>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<CandyTask?>(null) }
    var formOpen by remember { mutableStateOf(false) }
    val dayNames = stringArrayResource(R.array.tasks_days)
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(reload) {
        while (true) {
            try {
                val list = Api.tasks()
                tasks = list
                TaskAlerts.sync(ctx, list)
                error = null
                if (list.none { it.running }) break
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorMessage(ctx, e)
                break
            }
            delay(4_000)
        }
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                error = null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorMessage(ctx, e)
            }
            reload++
        }
    }

    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        ScreenHeader(title = stringResource(R.string.tasks), onBack = onBack)
        error?.let { Text(it, color = c.userBubble, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
        val list = tasks
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
            if (list != null && list.isEmpty()) {
                item { Text(stringResource(R.string.tasks_empty), color = c.subtext, fontSize = 14.sp, modifier = Modifier.padding(vertical = 16.dp)) }
            }
            items(list ?: emptyList(), key = { it.id }) { t ->
                GlassSurface(shape = RoundedCornerShape(14.dp), color = c.surface, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable { editing = t; formOpen = true }.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.prompt, color = c.text, fontSize = 15.sp, maxLines = 3, style = TextStyle(textDirection = TextDirection.Content))
                                val days = if (t.days == 127) stringResource(R.string.tasks_daily) else dayNames.filterIndexed { i, _ -> t.days and (1 shl i) != 0 }.joinToString("، ")
                                Text(String.format(java.util.Locale.US, "%02d:%02d", t.hour, t.minute) + " · " + days, color = c.subtext, fontSize = 12.sp)
                                if (t.error.isNotEmpty()) Text(stringResource(R.string.tasks_failed), color = c.userBubble, fontSize = 12.sp)
                            }
                            GradientSwitch(checked = t.enabled, onCheckedChange = { on -> act { Api.saveTask(t.id, t.prompt, t.hour, t.minute, t.days, on) } })
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(enabled = !t.running, onClick = { act { Api.runTask(t.id) } }) {
                                Text(stringResource(if (t.running) R.string.tasks_running else R.string.tasks_run), color = c.accent)
                            }
                            if (t.conversationId.isNotEmpty()) TextButton(onClick = { onOpenChat(t.conversationId) }) { Text(stringResource(R.string.library_open_chat), color = c.subtext) }
                            TextButton(onClick = { act { Api.deleteTask(t.id) } }) { Text(stringResource(R.string.delete), color = c.subtext) }
                        }
                    }
                }
            }
        }
        GlassButton(
            onClick = { editing = null; formOpen = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
        ) { Text(stringResource(R.string.tasks_new)) }
    }

    if (formOpen) TaskForm(editing, dayNames, onDismiss = { formOpen = false }) { prompt, h, m, days ->
        formOpen = false
        val t = editing
        act { Api.saveTask(t?.id, prompt, h, m, days, t?.enabled ?: true) }
    }
}

@Composable
private fun TaskForm(task: CandyTask?, dayNames: Array<String>, onDismiss: () -> Unit, onSave: (String, Int, Int, Int) -> Unit) {
    val c = LocalCandy.current
    val ctx = LocalContext.current
    var prompt by remember { mutableStateOf(task?.prompt ?: "") }
    var hour by remember { mutableIntStateOf(task?.hour ?: 8) }
    var minute by remember { mutableIntStateOf(task?.minute ?: 0) }
    var days by remember { mutableIntStateOf(task?.days ?: 127) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tasks_new), color = c.text) },
        text = {
            Column {
                OutlinedTextField(prompt, { prompt = it.take(1000) }, placeholder = { Text(stringResource(R.string.tasks_hint)) }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = { TimePickerDialog(ctx, { _, h, m -> hour = h; minute = m }, hour, minute, false).show() }) {
                    Text("⏰ " + String.format(java.util.Locale.US, "%02d:%02d", hour, minute), color = c.accent, fontSize = 18.sp)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayNames.forEachIndexed { i, name ->
                        FilterChip(selected = days and (1 shl i) != 0, onClick = { days = days xor (1 shl i) }, label = { Text(name) })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = prompt.isNotBlank() && days != 0, onClick = { onSave(prompt.trim(), hour, minute, days) }) { Text(stringResource(R.string.tasks_save), color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}
