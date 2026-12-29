package com.candyai

import androidx.compose.ui.zIndex
import com.candyai.NewLook.concise
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.statusBarsPadding
import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject


/** The conversation with Candy: she is the wallpaper, replies are written word by word, and every reply has its action row. */
@Composable
fun ChatScreen(
    startId: String?,
    projectId: String? = null,
    notebookId: String? = null,
    menuOnLeft: Boolean,
    sendOnLeft: Boolean,
    onMenu: () -> Unit,
    onConversation: (String) -> Unit,
    onOpenMemory: () -> Unit,
    onOpenNotes: () -> Unit = {},
    onNewChat: () -> Unit = {},
    onOpenPlanner: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
    onOpenChat: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val candy = LocalCandy.current

    // A new chat only becomes a real conversation on the first message, so empty chats never pile up.
    var convId by remember { mutableStateOf(startId) }
    // a different friendly line every time a new chat opens
    val greetings = stringArrayResource(R.array.ai_greetings)
    val greeting = remember { greetings.random() }
    val msgs = remember { mutableStateListOf<AiMsg>() }
    var loading by remember { mutableStateOf(startId != null) }
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val tapView = androidx.compose.ui.platform.LocalView.current
    var wasSending by remember { mutableStateOf(false) }
    LaunchedEffect(sending) {
        if (sending != wasSending && Store.haptics) tapView.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        wasSending = sending
    }
    var role by remember { mutableStateOf("owner") }                       // my role here: owner, editor or viewer (a shared project or notebook)
    var whyFor by remember { mutableStateOf<Long?>(null) }               // "why did you say that" for this reply
    var candyMode by remember { mutableStateOf<String?>(null) }           // how much Candy talks in this shared space
    var shared by remember { mutableStateOf(false) }                      // the chat is in a space shared with other people
    var error by remember { mutableStateOf("") }
    var errorCanRetry by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf("") }               // a small message that goes away by itself
    var failed by remember { mutableStateOf<FailedSend?>(null) } // a message that never left the phone
    var stickToEnd by remember { mutableStateOf(true) }        // follow new text only while the reader is at the end
    var unseen by remember { mutableStateOf(false) }           // something new arrived below the reader
    var autoScrolling by remember { mutableStateOf(false) }
    // notes Candy wrote in her last reply: she then asks when to remind about them
    var reminderAsk by remember { mutableStateOf<ReminderAsk?>(null) }
    var agentActions by remember { mutableStateOf<List<AgentAction>>(emptyList()) }
    var research by remember { mutableStateOf<List<String>>(emptyList()) }
    var sentAt by remember { mutableStateOf(0L) }
    var thought by remember { mutableStateOf("") }
    var liveSteps by remember { mutableStateOf<List<String>>(emptyList()) }
    var deep by remember { mutableStateOf(false) }                          // "think deeper", for the next message only
    var deepResearch by remember { mutableStateOf(false) }                  // a researched report, for the next message only
    var temp by remember { mutableStateOf(false) }   // a temporary chat: not listed, no memory, deleted on leaving
    DisposableEffect(Unit) {
        onDispose {
            val id = convId
            if (temp && id != null) kotlinx.coroutines.MainScope().launch { try { Api.deleteConversation(id) } catch (_: Exception) { } }
        }
    }
    var searchOn by remember { mutableStateOf(ChatOpts.search(startId)) }   // web search in this chat
    var shareFor by remember { mutableStateOf<AiMsg?>(null) }
    var shareUpTo by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf(false) }                      // the message box holds an old message being reworded
    val altPick = remember { mutableStateMapOf<Long, Int>() }              // which version of a re-answered reply is on the screen
    var viewImage by remember { mutableStateOf<AttRef?>(null) }            // a picture shown full screen
    var jobId by remember { mutableStateOf<String?>(null) }
    var talkTick by remember { mutableStateOf(0) }
    var talkMs by remember { mutableStateOf(0L) }
    var lastActive by remember { mutableStateOf(System.currentTimeMillis()) }
    var voice by remember { mutableStateOf(VoiceStatus(false, 0, 0, false)) }
    var voiceBusy by remember { mutableStateOf(-1L) }
    var listening by remember { mutableStateOf(false) }
    val recorder = remember { VoiceRecorder(ctx) }
    val live = remember { LiveSpeech(ctx) }
    var liveMode by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recPaused by remember { mutableStateOf(false) }
    var limitReached by remember { mutableStateOf(false) }
    var recElapsed by remember { mutableStateOf(0L) }
    // what is waiting to be sent with the next message (pictures and text files), and the camera's target file
    val pending = remember { mutableStateListOf<Pending>() }
    var attachMenu by remember { mutableStateOf(false) }
    // the first-use card watches for the real actions
    LaunchedEffect(attachMenu) { if (attachMenu) Coach.did(2) }
    var camFile by remember { mutableStateOf<File?>(null) }
    val amps = remember { mutableStateListOf<Float>() }
    val listState = rememberLazyListState()
    var quoteFrom by remember { mutableStateOf<String?>(null) }
    val reduceMotion = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val animated = !reduceMotion && !LivePrefs.calm

    fun showError(e: Throwable) {
        error = errorMessage(ctx, e)
        // a limit that resets tomorrow cannot be fixed by trying again, so it gets no "try again" button
        errorCanRetry = !(e is ApiException && (e.code == "daily_limit" || e.code == "image_limit" || e.code == "voice_limit"))
    }

    fun showNote(res: Int) { note = ctx.getString(res) }

    suspend fun scrollToEnd(animate: Boolean) {
        autoScrolling = true
        try {
            val total = listState.layoutInfo.totalItemsCount
            if (total > 0) {
                if (animate) listState.animateScrollToItem(total - 1) else listState.scrollToItem(total - 1)
                listState.scrollBy(1_000_000f)
            }
        } finally {
            autoScrolling = false
            stickToEnd = true
            unseen = false
        }
    }

    fun refreshVoice() {
        scope.launch { try { voice = Api.voiceStatus() } catch (_: Exception) { } }
    }

    // pictures Candy drew go to the gallery by themselves when the person asked for that in the settings
    fun autoSavePictures(list: List<AttRef>) {
        if (!Store.autoSaveImages || !ImageKit.canSaveSilently(ctx)) return
        scope.launch {
            for (a in list) {
                if (a.kind != "image" || a.id <= 0 || Store.imageSaved(a.id)) continue
                try {
                    if (ImageKit.saveToGallery(ctx, Api.attachmentBytes(a.id))) Store.markImageSaved(a.id)
                } catch (_: Exception) { }
            }
        }
    }

    fun reload() {
        val id = convId
        if (id == null) { loading = false; return }
        scope.launch {
            try {
                val load = Api.messagesFull(id)
                role = load.role
                shared = load.shared
                candyMode = load.candyMode
                msgs.clear()
                msgs.addAll(load.msgs)
                error = ""
            } catch (e: Exception) {
                showError(e)
            }
            loading = false
        }
    }

    // Follows one reply while the server writes it: the bubble grows word by word, and at the end it is replaced by the final text.
    suspend fun follow(job: String) {
        jobId = job
        var idx = -1
        var since = 0
        var fails = 0
        var needReload = false
        while (true) {
            val p = try {
                Api.poll(job, since)
            } catch (e: IOException) {
                // a short network hiccup: try again before giving up
                fails++
                if (fails > 5) throw e
                delay(1500)
                continue
            }
            fails = 0
            val piece = if (p.full) p.text else p.delta
            if (piece.isNotEmpty()) {
                if (idx < 0) {
                    msgs.add(AiMsg(-System.nanoTime(), "assistant", piece, System.currentTimeMillis()))
                    idx = msgs.lastIndex
                    talkMs = 90_000L   // her mouth moves while the words come
                    talkTick++
                } else if (p.full) {
                    msgs[idx] = msgs[idx].withText(piece)
                } else {
                    msgs[idx] = msgs[idx].withText(msgs[idx].text + piece)
                }
            }
            since = p.next
            if (p.progress.isNotEmpty()) research = p.progress
            thought = if (p.status == "running") p.thought else ""
            liveSteps = if (p.status == "running") p.steps else emptyList()
            if (p.status != "running") ReplySteps.save(p.messageId, p.steps)
            if (p.status != "running") {
                research = emptyList()
                val fin = p.final
                if (idx >= 0) {
                    val old = msgs[idx]
                    val text = fin ?: old.text
                    if (text.isBlank() && p.atts.isEmpty()) {
                        msgs.removeAt(idx)
                    } else {
                        msgs[idx] = AiMsg(
                            if (p.messageId > 0) p.messageId else old.n, "assistant", text,
                            System.currentTimeMillis(), p.memAdded, p.memRemoved, 0, p.atts,
                        )
                    }
                    if (p.full) needReload = true
                } else if (fin.isNullOrBlank()) {
                    needReload = true   // nothing arrived: show what the server kept
                }
                if (p.status == "error") error = ctx.getString(R.string.err_reply)
                if (p.atts.isNotEmpty()) autoSavePictures(p.atts)
                if (p.actions.isNotEmpty()) {
                    // a message for the capsule goes up at once (no card to confirm); everything else asks first
                    val (toCapsule, rest) = p.actions.partition { it.type == "capsule" }
                    toCapsule.forEach { CapsuleOutbox.say(it.arg(0), it.arg(1)) }
                    // new files, tasks and events without guests are made at once when the person allows it; everything else asks first
                    val (auto, others) = rest.partition { GoogleEdit.autoRun(it) }
                    auto.forEach { GoogleEdit.run(ctx, it) }
                    if (others.isNotEmpty()) agentActions = others
                }
                if (p.notes.isNotEmpty()) {
                    val ids = p.notes
                    scope.launch {
                        try {
                            val all = Api.notes()
                            for (id in ids) {
                                val n = all.firstOrNull { it.id == id } ?: continue
                                val a = askFor(ctx, n)
                                if (a != null) { reminderAsk = a; break }
                            }
                        } catch (_: Exception) { }
                    }
                }
                break
            }
        }
        talkMs = 0L
        talkTick++
        jobId = null
        if (needReload) reload()
    }

    // In a shared space other members write too: every few seconds the chat is brought in line with the server,
    // and a reply someone else is waiting on is followed as it is written.
    suspend fun syncShared() {
        val id = convId ?: return
        if (sending || jobId != null || recording || listening) return
        val load = Api.messagesFull(id)
        role = load.role
        candyMode = load.candyMode
        val a = load.msgs.lastOrNull()
        val b = msgs.lastOrNull()
        if (load.msgs.size != msgs.size || a?.n != b?.n || a?.text != b?.text) {
            msgs.clear()
            msgs.addAll(load.msgs)
        }
        val run = load.running
        if (run != null && !sending && jobId == null) {
            sending = true
            try { follow(run) } catch (_: Exception) { } finally { sending = false }
        }
    }

    // plays Candy's reply n out loud. The server keeps what it already voiced, so playing a reply again costs nothing.
    fun speak(n: Long) {
        if (n <= 0 || voiceBusy == n) return
        if (VoicePlayer.playingKey == "ai#$n") {
            VoicePlayer.stop()
            return
        }
        scope.launch {
            voiceBusy = n
            try {
                val bytes = Api.voiceBytes(n)
                val f = File(ctx.cacheDir, "ai_voice_$n.mp3")
                withContext(Dispatchers.IO) { f.writeBytes(bytes) }
                VoicePlayer.toggle("ai#$n", f)
                if (VoicePlayer.playingKey == "ai#$n") {
                    talkMs = VoicePlayer.durationMs.toLong() + 300L
                    talkTick++
                }
                refreshVoice()
            } catch (e: Exception) {
                showError(e)
            } finally {
                voiceBusy = -1L
            }
        }
    }

    // sends one message; with speakReply Candy's answer is read out loud as soon as it is complete (messages that came from the mic)
    fun sendText(text: String, speakReply: Boolean) {
        Coach.did(1)
        if ((text.isEmpty() && pending.isEmpty()) || sending) return
        CapsuleBrain.noteMood(text)
        sending = true
        error = ""
        failed = null
        editing = false
        stickToEnd = true
        input = ""
        val files = pending.toList()
        pending.clear()
        scope.launch {
            var sent = false
            try {
                val cid = convId ?: Api.createConversation(projectId, notebookId, temp).also { convId = it; ChatOpts.save(it, searchOn); onConversation(it) }
                // links this phone reads better than the server (your own Google Docs, ChatGPT's shared chats) travel with the message as text
                if (LinkReader.wants(text) || GoogleData.wants(text)) showNote(R.string.link_reading)
                val fromLinks = try { LinkReader.attachmentsFor(ctx, text, AttachKit.MAX_FILES - files.size) } catch (_: Exception) { emptyList() }
                // her Google Calendar / Tasks, when the message is about them (so she can change or delete the right one)
                val fromGoogle = try { GoogleData.attachmentsFor(ctx, text, AttachKit.MAX_FILES - files.size - fromLinks.size) } catch (_: Exception) { emptyList() }
                val all = files + fromLinks + fromGoogle
                val job = Api.sendMessageOrNull(cid, text, all, deep, searchOn, deepResearch)
                sent = true
                deep = false
                deepResearch = false
                thought = ""
                liveSteps = emptyList()
                msgs.add(
                    AiMsg(
                        -System.nanoTime(), "user", Persona.strip(text), System.currentTimeMillis(),
                        atts = all.mapIndexed { i, p -> AttRef(-(i + 1).toLong(), p.kind, p.name, p.thumb) },
                    ),
                )
                // in a shared space Candy may just listen: then there is no reply to follow
                if (job != null) {
                    follow(job)
                    // read out loud: always after a voice message, and after every reply when "read replies" is on (while voice is available)
                    val autoRead = Store.autoRead && voice.ttsOn && (voice.ttsLimit == 0 || voice.ttsLeft > 0)
                    if (speakReply || autoRead) {
                        val last = msgs.lastOrNull()
                        if (last != null && !last.mine && last.n > 0) speak(last.n)
                    }
                }
            } catch (e: Exception) {
                // the message never reached the server: it stays in the chat as "not sent", with a button to send it again
                if (!sent) failed = FailedSend(text, files, errorMessage(ctx, e)) else showError(e)
            } finally {
                sending = false
                jobId = null
            }
        }
    }

    fun stop() {
        val j = jobId ?: return
        scope.launch { try { Api.cancel(j) } catch (_: Exception) { } }
    }

    // like / dislike: shown at once, then saved (put back if that fails)
    fun react(n: Long, v: Int) {
        val idx = msgs.indexOfFirst { it.n == n }
        if (idx < 0) return
        val old = msgs[idx]
        msgs[idx] = old.withReact(v)
        scope.launch {
            try {
                Api.react(n, v)
            } catch (e: Exception) {
                val at = msgs.indexOfFirst { it.n == n }
                if (at >= 0) msgs[at] = msgs[at].withReact(old.react)
                showError(e)
            }
        }
    }

    // "send again": Candy answers the last message once more and the new answer takes the place of the old one
    fun regenerate() {
        val cid = convId ?: return
        val last = msgs.lastOrNull() ?: return
        if (sending || last.mine || last.n <= 0) return
        sending = true
        error = ""
        // the answer that is about to be replaced is kept on the phone, so the person can flip back to it
        val replacedAt = msgs.lastIndex
        val question = msgs.getOrNull(replacedAt - 1)?.takeIf { it.mine }?.text ?: ""
        msgs.removeAt(msgs.lastIndex)
        scope.launch {
            var started = false
            try {
                val job = Api.regenerate(cid)
                started = true
                if (question.isNotEmpty()) Alts.add(cid, replacedAt, question, last.text)
                follow(job)
                val autoRead = Store.autoRead && voice.ttsOn && (voice.ttsLimit == 0 || voice.ttsLeft > 0)
                if (autoRead) {
                    val fresh = msgs.lastOrNull()
                    if (fresh != null && !fresh.mine && fresh.n > 0) speak(fresh.n)
                }
            } catch (e: Exception) {
                showError(e)
                if (!started) msgs.add(last)
            } finally {
                sending = false
                jobId = null
            }
        }
    }

    // share: Candy's reply as a picture, in the colours of the chat
    val snapColors = AiSnapColors(
        bg = cs.background.toArgb(),
        bubble = cs.surfaceContainerHigh.toArgb(),
        text = cs.onSurface.toArgb(),
        accent = candy.userBubble.toArgb(),
        mineText = candy.onUserBubble.toArgb(),
    )
    fun shareReply(text: String) {
        scope.launch {
            if (!shareAiReply(ctx, text, snapColors)) showNote(R.string.ai_share_fail)
        }
    }

    // the whole conversation on the screen (only messages the server already saved)
    fun shareChat() {
        // your own messages count too (a message you just sent has no server id yet); only a reply still being written is left out
        val list = msgs.filter { it.mine || it.n > 0 }.map { AiSnapMsg(it.text, it.mine) }
        if (list.isEmpty()) return
        scope.launch {
            if (!shareAiConversation(ctx, list, snapColors)) showNote(R.string.ai_share_fail)
        }
    }

    // the conversation as a PDF or a text file (only messages the server already saved, plus the person's own)
    fun exportChat(pdf: Boolean) {
        val list = msgs.filter { it.mine || it.n > 0 }
        if (list.isEmpty()) return
        scope.launch {
            if (!ExportKit.run(ctx, ctx.getString(R.string.export_default_title), list, pdf)) showNote(R.string.export_fail)
        }
    }

    fun send() = sendText(input.trim(), false)

    // ───── the + button: camera, gallery, text file ─────
    fun addImages(uris: List<Uri>) {
        val room = AttachKit.MAX_FILES - pending.size
        if (room <= 0) { showNote(R.string.attach_max); return }
        scope.launch {
            for (u in uris.take(room)) {
                val p = AttachKit.fromImage(ctx, u)
                if (p != null) pending.add(p) else showNote(R.string.attach_fail)
            }
        }
    }
    quoteFrom?.let { whole ->
        QuoteDialog(whole, onDismiss = { quoteFrom = null }) { part -> quoteFrom = null; input = "> $part\n" + input }
    }
    LaunchedEffect(input) { if (input.startsWith("/")) Coach.did(3) }
    LaunchedEffect(Coach.ask) { if (Coach.ask.isNotEmpty()) { input = Coach.ask; Coach.ask = "" } }
    // what another app shared with Candy lands in the box, ready to send
    LaunchedEffect(Incoming.version) {
        val (text, uris) = Incoming.take() ?: return@LaunchedEffect
        if (text.isNotBlank()) input = if (input.isBlank()) text else input + "\n" + text
        val pictures = uris.filter { ctx.contentResolver.getType(it)?.startsWith("image/") == true }
        if (pictures.isNotEmpty()) addImages(pictures.take(AttachKit.MAX_FILES))
        for (uri in uris - pictures.toSet()) {
            if (pending.size >= AttachKit.MAX_FILES) { showNote(R.string.attach_max); break }
            val p = AttachKit.fromDocument(ctx, uri)
            if (p != null) pending.add(p) else showNote(R.string.attach_fail)
        }
    }
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(AttachKit.MAX_FILES)) { uris ->
        if (uris.isNotEmpty()) addImages(uris)
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = camFile
        camFile = null
        if (f != null) {
            if (ok) {
                scope.launch {
                    val p = if (pending.size < AttachKit.MAX_FILES) AttachKit.fromImage(ctx, Uri.fromFile(f)) else null
                    if (p != null) pending.add(p) else showNote(R.string.attach_fail)
                    f.delete()
                }
            } else {
                f.delete()
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (pending.size >= AttachKit.MAX_FILES) { showNote(R.string.attach_max); return@rememberLauncherForActivityResult }
            scope.launch {
                val p = AttachKit.fromDocument(ctx, uri)
                if (p != null) pending.add(p) else showNote(R.string.attach_fail)
            }
        }
    }
    fun openCamera() {
        if (pending.size >= AttachKit.MAX_FILES) { showNote(R.string.attach_max); return }
        try {
            val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
            val f = File.createTempFile("cam_", ".jpg", dir)
            camFile = f
            cameraLauncher.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", f))
        } catch (e: Exception) {
            showNote(R.string.attach_fail)
        }
    }

    // ───── talking to her: record, turn it into text on the server, send it and hear the answer ─────
    // the phone's recogniser broke while she was speaking
    fun liveFailed() {
        if (live.text.isBlank()) {
            // nothing was heard yet: go on the old way, record and turn it into text on the server
            error = "الكلام المباشر وقف: " + live.diag + "فبسجّل وأحوّل على السيرفر"
            live.cancel()
            liveMode = false
            if (recorder.start()) {
                recPaused = false
                limitReached = false
                recElapsed = 0L
                amps.clear()
            } else {
                recording = false
                showNote(R.string.voice_record_failed)
            }
        } else {
            // some words were heard: keep them; the recording stops here and the person can send or delete
            recPaused = true
            limitReached = true
        }
    }

    fun startRecording() {
        error = ""
        // first choice: the words show while she speaks (the phone's own recogniser). If it cannot start, the old way
        if (live.start { liveFailed() }) {
            liveMode = true
            recording = true
            recPaused = false
            limitReached = false
            recElapsed = 0L
            amps.clear()
            return
        }
        liveMode = false
        val why = live.diag
        if (recorder.start()) {
            recording = true
            recPaused = false
            limitReached = false
            recElapsed = 0L
            amps.clear()
            // when the live words could not start, the reason is shown (so it can be fixed)
            error = if (why.isNotBlank()) "الكلام المباشر مش شغال: " + why + "فبسجّل وأحوّل على السيرفر" else ""
        } else {
            showNote(R.string.voice_record_failed)
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else showNote(R.string.voice_no_permission)
    }

    fun onMicClick() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startRecording()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun discardVoice() {
        if (liveMode) live.cancel() else recorder.cancel()
        liveMode = false
        recording = false
        recPaused = false
        limitReached = false
        amps.clear()
    }

    fun sendVoice() {
        if (liveMode) {
            liveMode = false
            recording = false
            recPaused = false
            limitReached = false
            amps.clear()
            scope.launch {
                listening = true
                error = ""
                val t = live.finish().trim()
                listening = false
                if (t.isEmpty()) showNote(R.string.ai_stt_empty) else sendText(t, true)
            }
            return
        }
        val done = recorder.finish()
        recording = false
        recPaused = false
        limitReached = false
        amps.clear()
        if (done == null || done.second < 800L) {
            done?.first?.delete()
            showNote(R.string.voice_too_short)
            return
        }
        scope.launch {
            listening = true
            error = ""
            try {
                val bytes = withContext(Dispatchers.IO) { done.first.readBytes() }
                done.first.delete()
                val t = Api.transcribe(Base64.encodeToString(bytes, Base64.NO_WRAP)).trim()
                listening = false
                if (t.isEmpty()) showNote(R.string.ai_stt_empty) else sendText(t, true)
            } catch (e: Exception) {
                showError(e)
            } finally {
                listening = false
            }
        }
    }

    LaunchedEffect(Unit) {
        reload()
        refreshVoice()
    }

    // a message a work's screen handed over ("fix this error", or the changes asked for in its bar): sent once, when this chat is ready
    LaunchedEffect(loading, convId) {
        if (!loading && !sending) ChatHandoff.take(convId)?.let { sendText(it, false) }
    }

    LaunchedEffect(convId, shared) {
        if (!shared) return@LaunchedEffect
        while (true) {
            delay(4000)
            try { syncShared() } catch (_: Exception) { }
        }
    }

    LaunchedEffect(recording, recPaused) {
        while (recording) {
            recElapsed = if (liveMode) live.elapsedMs else recorder.elapsedMs
            if (!recPaused) {
                val level = if (liveMode) live.amplitude else recorder.amplitude
                amps.add((level / 32767f).coerceIn(0f, 1f))
                if (amps.size > 40) amps.removeAt(0)
                if (recElapsed >= 60_000L) {
                    if (liveMode) live.pause() else recorder.pause()
                    recPaused = true
                    limitReached = true
                }
            }
            delay(100)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            live.cancel()
            VoicePlayer.stop()
        }
    }

    // when her voice stops (it ended, or you stopped it) her mouth stops too
    val voicePlaying = VoicePlayer.playingKey?.startsWith("ai#") == true
    LaunchedEffect(voicePlaying) {
        lastActive = System.currentTimeMillis()
        if (!voicePlaying && talkTick > 0 && !sending) {
            talkMs = 0L
            talkTick++
        }
    }

    // typing, sending and new messages count as someone being there, like a touch
    LaunchedEffect(input, msgs.size, sending) { lastActive = System.currentTimeMillis() }

    // what Candy is doing on the stage: listening to you, thinking, searching the web, sorry when something fails, pleased after a search
    var reaction by remember { mutableStateOf<StagePose?>(null) }
    LaunchedEffect(note) {
        if (note.isNotBlank()) {
            delay(4000)
            note = ""
        }
    }
    var searched by remember { mutableStateOf(false) }
    LaunchedEffect(error, failed) {
        if (error.isNotBlank() || failed != null) {
            reaction = StagePose.Sorry
            delay(3500)
            if (reaction == StagePose.Sorry) reaction = null
        }
    }
    LaunchedEffect(sending) { sentAt = if (sending) android.os.SystemClock.elapsedRealtime() else 0L }
    var longReply by remember { mutableStateOf(false) }
    LaunchedEffect(sending) {
        longReply = false
        if (sending) { delay(LONG_REPLY_MS); longReply = true }
    }
    LaunchedEffect(research.size, sending) { if (sending && research.isNotEmpty()) searched = true }
    LaunchedEffect(sending) {
        if (sending) {
            searched = false
            reaction = null
        } else if (searched && error.isBlank()) {
            searched = false
            reaction = StagePose.Success
            delay(2200)
            if (reaction == StagePose.Success) reaction = null
        }
    }
    val stagePose = when {
        listening || recording -> StagePose.Listening
        reaction != null -> reaction ?: StagePose.Idle
        sending && research.isNotEmpty() -> StagePose.Searching
        sending -> StagePose.Thinking
        else -> StagePose.Idle
    }

    // Follow the newest text only while the reader is at the end. Scrolling up stops it (so older messages can be read
    // while Candy writes), scrolling back to the end starts it again, and a button offers the way down.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (autoScrolling) return@collect
            if (scrolling) {
                stickToEnd = false
            } else {
                stickToEnd = !listState.canScrollForward
                if (stickToEnd) unseen = false
            }
        }
    }
    LaunchedEffect(msgs.size, sending, listening, failed, error) {
        if (stickToEnd) scrollToEnd(animate = true) else unseen = true
    }
    val lastLen = msgs.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(lastLen) {
        if (!sending) return@LaunchedEffect
        if (stickToEnd) scrollToEnd(animate = false) else unseen = true
    }

    // the empty home screen (nothing sent yet): its cards sit on one soft veil that spans the whole screen width
    val homeEmpty = !loading && msgs.isEmpty() && error.isBlank() && failed == null && !sending
    val chatBackdrop = rememberGlassBackdrop()
    val composerBackdrop = rememberGlassBackdrop()
    // the height of the message bar, so the messages can pass behind it and still stop above it when you are at the end
    var composerH by remember { mutableStateOf(0) }
    val composerDp = with(LocalDensity.current) { composerH.toDp() }
    CompositionLocalProvider(LocalOpenImage provides { a: AttRef -> viewImage = a }, LocalGlassBackdrop provides chatBackdrop) {
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            // watches every touch without consuming it; once a second is enough to keep her awake
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial)
                    val now = System.currentTimeMillis()
                    if (now - lastActive > 1000L) lastActive = now
                }
            }
        },
    ) {
        // what the message bar looks through: everything on the screen except the bar itself, so the messages pass behind it
        Box(Modifier.fillMaxSize().glassSource(composerBackdrop)) {
        // what the rest of the glass looks through: the soft background with her on it
        Box(Modifier.fillMaxSize().glassSource(chatBackdrop)) {
            // the same 450 ms glide as a change of theme
            androidx.compose.animation.Crossfade(LivePrefs.seeChat, animationSpec = androidx.compose.animation.core.tween(450), label = "candy") { shown ->
                if (shown) CandyStage(animated, talkTick, talkMs, lastActive, stagePose)
                else NewLookBg(cs.background)
            }
            if (homeEmpty) {
                // full width on purpose: inside the list it stopped at the list padding and left a lighter strip on both sides.
                // It is part of what the glass looks through, so the home cards blur this veil too and do not show a different picture.
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.66f).background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(0f to Color.Transparent, 0.18f to cs.background.copy(alpha = 0.55f), 0.34f to cs.background.copy(alpha = 0.93f), 1f to cs.background.copy(alpha = 0.93f)),
                        ),
                    ),
                )
            }
        }
        // The living capsule. It floats over the chat, so growing never pushes the messages, and it sits beside the menu button.
        run {
            // the menu button is at the start side (or not); the capsule keeps clear of it, and by default sits on the other side
            val menuAtStartTop = menuOnLeft != (LocalLayoutDirection.current == LayoutDirection.Rtl)
            val capAtStart = if (LivePrefs.capsuleSide == 1) menuAtStartTop else !menuAtStartTop
            Box(
                Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp)
                    // in the centre it keeps the same room on both sides
                    .padding(start = if (menuAtStartTop || LivePrefs.capsuleSide == 2) 66.dp else 10.dp, end = if (menuAtStartTop && LivePrefs.capsuleSide != 2) 10.dp else 66.dp)
                    .zIndex(2f),
                contentAlignment = if (LivePrefs.capsuleSide == 2) Alignment.TopCenter else if (capAtStart) Alignment.TopStart else Alignment.TopEnd,
            ) {
                // the reply's status takes the capsule's place: "still working" always, one word only when you have scrolled away
                val pill = when {
                    !sending || LivePrefs.capsuleLook == 2 -> null
                    longReply -> stringResource(R.string.pill_still)
                    !stickToEnd -> stringResource(replyWord(thought.ifBlank { liveSteps.lastOrNull().orEmpty() }, msgs.lastOrNull()?.mine == false))
                    else -> null
                }
                val showTemp = (convId == null && projectId == null && notebookId == null) || temp
                val tempButton: @Composable () -> Unit = {
                    if (showTemp) Box(
                        Modifier.size(52.dp).clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) { if (convId == null) temp = !temp },
                    ) {
                        val tempBrush = Brush.linearGradient(NewLook.colors())
                        // its name shows for a moment when switched on, so people learn what it is
                        var named by remember { mutableStateOf(false) }
                        var was by remember { mutableStateOf(temp) }
                        LaunchedEffect(temp) {
                            if (temp && !was) { was = true; named = true; kotlinx.coroutines.delay(1800); named = false }
                            else { was = temp; named = false }
                        }
                        if (named) androidx.compose.ui.window.Popup(
                            alignment = Alignment.TopCenter,
                            offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.roundToPx() }),
                        ) {
                            androidx.compose.material3.Text(
                                stringResource(R.string.temp_label), color = cs.onSurface, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(cs.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        androidx.compose.material3.Icon(
                            painterResource(R.drawable.ic_temp_blob),
                            contentDescription = stringResource(if (temp) R.string.temp_on else R.string.temp_off),
                            tint = Color.Black,
                            modifier = Modifier.fillMaxSize()
                                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                                .drawWithContent { drawContent(); drawRect(tempBrush, blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop) },
                        )
                        androidx.compose.material3.Icon(
                            painterResource(R.drawable.ic_temp_bubbles), contentDescription = null,
                            tint = if (NewLook.on) Color.White else candy.onCta,
                            // switched on: the bubbles grow a little, since the blob is fully coloured either way
                            modifier = Modifier.fillMaxSize().graphicsLayer { val k = if (temp) 1.15f else 1f; scaleX = k; scaleY = k },
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!capAtStart && LivePrefs.capsuleSide != 2) tempButton()
                Box(Modifier.alpha(if (pill != null) 0f else 1f)) {
                if (LivePrefs.seeCapsule) CandyCapsule(
                    pose = stagePose,
                    voiceLeft = if (voice.ttsLimit > 0 && voice.ttsLeft <= 5) voice.ttsLeft else null,
                    voiceLimit = voice.ttsLimit,
                    busy = input.isNotBlank() || recording || listening || sending,
                    onOpenNotes = onOpenNotes,
                    onVoice = { onMicClick() },
                    onOpenMemory = onOpenMemory,
                    // "new chat" only makes sense when this chat already has something in it
                    onNewChat = if (convId != null) onNewChat else null,
                    onSeeScreen = { lookAtScreen(ctx, scope) },
                    onOpenPlanner = onOpenPlanner,
                    onOpenWeek = onOpenWeek,
                    options = buildList {
                        if (deepResearch) add(CapOption("Deep", stringResource(R.string.opt_research)) { deepResearch = false })
                        if (deep) add(CapOption("Think", stringResource(R.string.opt_deep)) { deep = false })
                        if (!searchOn) add(CapOption("No Web", stringResource(R.string.cap_no_web)) { searchOn = true; ChatOpts.save(convId, true) })
                    },
                )
                }
                if (capAtStart && LivePrefs.capsuleSide != 2) tempButton()
                }
                // with the capsule in the centre, the temporary chat button takes the side opposite the menu
                if (LivePrefs.capsuleSide == 2) Box(
                    Modifier.align(if (menuAtStartTop) Alignment.TopEnd else Alignment.TopStart).offset(x = if (menuAtStartTop) 56.dp else (-56).dp),
                ) { tempButton() }
                if (pill != null) ReplyPill(pill) { stickToEnd = true; scope.launch { scrollToEnd(animate = true) } }
            }
        }
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            // the menu button (it sits on the same side as the drawer); the living capsule floats over the chat beside it
            val menuAtStart = menuOnLeft != (LocalLayoutDirection.current == LayoutDirection.Rtl)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = if (menuAtStart) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).glassBg(CircleShape, cs.background.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIconButton(Icons.Rounded.Menu, stringResource(R.string.menu), onMenu, tint = cs.onBackground)
                }
            }

            // messages
            Box(Modifier.weight(1f).fillMaxWidth()) {
            // once there are messages they take at most about half the screen (from the bottom), so Candy's face stays
            // visible; older lines melt away under a soft fade at the top instead of being cut off
            val listCap = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
            val fadePx = with(LocalDensity.current) { 56.dp.toPx() }
            val listModifier = if (homeEmpty || !LivePrefs.seeChat) Modifier.fillMaxSize() else Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = listCap + composerDp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = fadePx),
                        blendMode = BlendMode.DstIn,
                    )
                }
            LazyColumn(
                state = listState,
                modifier = listModifier,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp + composerDp),
                verticalArrangement = Arrangement.spacedBy(6.dp, if (LivePrefs.seeChat || homeEmpty) Alignment.Bottom else Alignment.Top), // without her the chat starts at the top
            ) {
                if (homeEmpty) {
                    item(key = "empty") {
                        // without her character the logo and greeting go up and the cards sit at the bottom
                        val spread = !LivePrefs.seeChat && androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 640
                        Column(
                            // no box around it: the veil behind the list keeps the text readable over the picture
                            Modifier.fillMaxWidth().then(if (spread) Modifier.fillParentMaxHeight() else Modifier)
                                .padding(top = if (spread) 72.dp else 36.dp).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // she is the picture when she is shown; the logo only takes her place when she is hidden
                            if (LivePrefs.seeChat) Spacer(Modifier.height(112.dp)) else Image(
                                painter = painterResource(R.drawable.candy_logo),
                                colorFilter = if (ThemeMode.palette == "sunset") androidx.compose.ui.graphics.ColorFilter.tint(androidx.compose.ui.graphics.Color.White) else null,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.height(112.dp),
                            )
                            Text(
                                greeting,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onBackground,
                                textAlign = TextAlign.Center,
                            )
                            if (spread) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(6.dp))
                            HomeSuggestions { input = it }
                            Spacer(Modifier.height(4.dp))
                            Muted(stringResource(R.string.ai_disclaimer))
                        }
                    }
                }
                itemsIndexed(msgs, key = { _, m -> m.n }) { i, m ->
                    val newDay = i == 0 || !sameDay(msgs[i - 1].at, m.at)
                    // older versions of this answer (kept when she answered the same question again)
                    val question = if (!m.mine && i > 0 && msgs[i - 1].mine) msgs[i - 1].text else ""
                    val altsVersion = Alts.version
                    val alts = remember(convId, i, question, altsVersion, m.n) {
                        val cid = convId
                        if (cid != null && question.isNotEmpty()) Alts.get(cid, i, question) else emptyList()
                    }
                    val picked = (altPick[m.n] ?: alts.size).coerceIn(0, alts.size)
                    val oldVersion = picked < alts.size
                    val shown = if (oldVersion) m.withText(alts[picked]) else m
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (newDay) AiDayChip(aiDayLabel(ctx, m.at))
                        if (!m.mine && m.n > 0 && !oldVersion) {
                            val done = remember(m.n) { ReplySteps.of(m.n) }
                            if (done.isNotEmpty()) StepsSummary(done)
                        }
                        // what she is building right now sits where the summary will be
                        val (words, preparing) = if (!m.mine && sending && i == msgs.lastIndex) splitPreparing(shown.text) else shown.text to null
                        if (preparing != null) ResearchCard(listOf(preparing), searching = false)
                        AiBubble(if (preparing != null) shown.withText(words) else shown)
                        if (m.mine && m.author == null && role != "viewer" && !sending && m.text.isNotBlank()) {
                            UserMsgActions(
                                onCopy = { copyRawText(ctx, m.text) },
                                onEdit = { input = m.text; editing = true },
                            )
                        }
                        if (alts.isNotEmpty()) {
                            AltSwitcher(picked, alts.size + 1, { altPick[m.n] = picked - 1 }, { altPick[m.n] = picked + 1 })
                        }
                        if (m.memAdded.isNotEmpty() || m.memRemoved.isNotEmpty()) AiMemChips(m, onOpenMemory)
                        // the buttons stay under the last reply; an older one shows them when asked
                        var opened by remember(m.n) { mutableStateOf(false) }
                        val answerable = !m.mine && m.n > 0 && !(sending && i == msgs.lastIndex)
                        if (answerable && i != msgs.lastIndex && !opened) androidx.compose.material3.Text(
                            "⋯", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.clickable { opened = true }.padding(horizontal = 16.dp, vertical = 2.dp),
                        )
                        if (answerable && (i == msgs.lastIndex || opened)) {
                            AiActionRow(
                                onQuote = { quoteFrom = m.text },
                                voice = !oldVersion,
                                playing = VoicePlayer.playingKey == "ai#${m.n}",
                                loading = voiceBusy == m.n,
                                onVoice = { speak(m.n) },
                                react = m.react,
                                onLike = { react(m.n, if (m.react == 1) 0 else 1) },
                                onDislike = { react(m.n, if (m.react == -1) 0 else -1) },
                                onCopy = { copyAiText(ctx, shown.text.replace(PICTURE_MARK, "")) },
                                onShare = { shareFor = shown },
                                onShareUpTo = { shareUpTo = m.n },
                                onWhy = if (oldVersion) null else ({ Seen.mark("why"); whyFor = m.n }),
                                // answering again only makes sense for the last reply
                                onResend = if (!sending && role != "viewer" && i == msgs.lastIndex) ({ regenerate() }) else null,
                                onBranch = if (temp || oldVersion || sending || role != "owner" || m.n <= 0) null else ({
                                    val cid = convId
                                    if (cid != null) scope.launch {
                                        try { onOpenChat(Api.branch(cid, m.n.toLong())) }
                                        catch (e: Exception) { error = ctx.getString(R.string.branch_failed) }
                                    }
                                }),
                                saved = Favs.isSaved(m.n),
                                onSave = if (oldVersion) null else ({
                                    if (Favs.isSaved(m.n)) Favs.removeMsg(m.n) else Favs.add(m.text, convId, m.n)
                                }),
                            )
                            if (i == msgs.lastIndex && !sending && role != "viewer" && LivePrefs.quick) {
                                QuickReplies(quickRepliesFor(ctx, m.text, m.atts.any { it.kind == "image" })) { sendText(it, false) }
                            }
                        }
                    }
                }
                if (research.isNotEmpty() && sending) item(key = "research") { ResearchCard(research) }
                if ((sending || listening) && (msgs.lastOrNull()?.mine != false)) item(key = "typing") {
                    AiTypingBubble(stringResource(if (listening) R.string.ai_listening else R.string.ai_thinking), if (listening) 0L else sentAt, if (listening || research.isNotEmpty()) "" else (liveSteps.takeLast(3) + thought).filter { it.isNotBlank() }.distinct().joinToString("\n"))
                }
                failed?.let { f ->
                    item(key = "failed") {
                        FailedBubble(
                            text = f.text,
                            reason = f.reason,
                            onResend = { failed = null; pending.addAll(f.files); sendText(f.text, false) },
                            onEdit = { failed = null; input = f.text; pending.addAll(f.files) },
                        )
                    }
                }
                if (error.isNotBlank()) {
                    item(key = "error") {
                        ErrorCard(error, onRetry = if (errorCanRetry) ({ error = ""; reload() }) else null, onDismiss = { error = "" })
                    }
                }
            }
            if (!stickToEnd && unseen) {
                JumpChip(
                    stringResource(R.string.chat_new_reply),
                    Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = (if (note.isNotBlank()) 64.dp else 8.dp) + composerDp),
                ) { scope.launch { scrollToEnd(animate = true) } }
            }
            if (note.isNotBlank()) {
                NoteSnack(note, { note = "" }, Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp + composerDp))
            }
            }
        }
        }
        }
        // the message bar floats over the bottom of the screen: the messages pass behind it, and it looks through them
        CompositionLocalProvider(LocalGlassBackdrop provides composerBackdrop) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().onSizeChanged { composerH = it.height }) {
            // the message box, or the bar while you record (a viewer of a shared space only reads)
            if (role == "viewer") {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.sp_viewer_note), color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
            } else if (recording) {
                if (liveMode) LiveCaption(live.text)
                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    RecordingBar(
                        elapsedMs = recElapsed,
                        amps = amps,
                        paused = recPaused,
                        limitReached = limitReached,
                        onDelete = { discardVoice() },
                        onTogglePause = {
                            if (recPaused) {
                                if (liveMode) live.resume() else recorder.resume()
                                recPaused = false
                            } else {
                                if (liveMode) live.pause() else recorder.pause()
                                recPaused = true
                            }
                        },
                        onSend = { sendVoice() },
                    )
                }
            } else {
                val showMic = input.isBlank() && pending.isEmpty()
                val canSend = !listening && (showMic || input.isNotBlank() || pending.isNotEmpty())
                // which side the send / voice button sits on (picked in the settings)
                val buttonFirst = sendOnLeft != (LocalLayoutDirection.current == LayoutDirection.Rtl)
                if (editing) EditBanner { editing = false; input = "" }
                // the capsule carries these; the chips stay for when it is hidden or shown as a dot
                if ((deep || deepResearch || !searchOn) && !(LivePrefs.seeCapsule && LivePrefs.capsuleLook < 1)) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (deep) OptChip(stringResource(R.string.opt_deep) + "  ✕") { deep = false }
                    if (deepResearch) OptChip(stringResource(R.string.opt_research) + "  ✕") { deepResearch = false }
                    if (!searchOn) OptChip(stringResource(R.string.opt_search_off) + "  ✕") { searchOn = true; ChatOpts.save(convId, true) }
                }
                if (pending.isNotEmpty()) PendingStrip(pending) { pending.remove(it) }
                if (shared && !sending && input.isBlank() && pending.isEmpty()) {
                    GroupCandyStrip(candyMode, onCall = { input = ctx.getString(R.string.grp_call) + " " }, onSend = { sendText(it, false) })
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // a tap on the home screen widget
                    LaunchedEffect(Quick.waiting) {
                        val what = Quick.waiting
                        if (what.isEmpty()) return@LaunchedEffect
                        Quick.waiting = ""
                        if (what == "snap") openCamera() else if (what == "record" && !listening) onMicClick()
                    }

                    val inputBox: @Composable () -> Unit = {
                    GlassSurface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().background(cs.surfaceContainerHigh, MaterialTheme.shapes.extraLarge).concise(MaterialTheme.shapes.extraLarge).then(if (sending) Modifier.shimmerFrame(MaterialTheme.shapes.extraLarge) else Modifier),
                    ) {
                        Column {
                            Box(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp)) {
                                if (input.isEmpty()) {
                                    Text(stringResource(R.string.ai_hint), color = cs.onSurfaceVariant)
                                }
                                BasicTextField(
                                    value = input,
                                    onValueChange = { input = it.take(100_000) },
                                    textStyle = LocalTextStyle.current.copy(color = cs.onSurface),
                                    cursorBrush = SolidColor(cs.primary),
                                    maxLines = 5,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val round = Modifier.size(44.dp).clip(CircleShape).background(cs.background.copy(alpha = 0.85f))
                            val plusButton: @Composable () -> Unit = {
                                Box(round, contentAlignment = Alignment.Center) {
                            Box {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape)
                                        .clickable(enabled = !sending) { attachMenu = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.attach), tint = cs.onSurfaceVariant)
                                }
                                AttachMenu(
                                    expanded = attachMenu,
                                    onDismiss = { attachMenu = false },
                                    onCamera = { openCamera() },
                                    onGallery = {
                                        galleryPicker.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    onFile = { filePicker.launch(arrayOf("*/*")) },
                                    // the newest photos are picked right in the sheet (several at once); the phone's own picker stays as the fallback
                                    onPhotos = { addImages(it) },
                                    room = AttachKit.MAX_FILES - pending.size,
                                    deep = deep,
                                    onDeep = { deep = it },
                                    search = searchOn,
                                    onSearch = { searchOn = it; if (!it) deepResearch = false; ChatOpts.save(convId, it) },
                                    research = deepResearch,
                                    // research needs the web, so it switches search on with it
                                    onResearch = { deepResearch = it; if (it && !searchOn) { searchOn = true; ChatOpts.save(convId, true) } },
                                )
                            }
                                }
                            }
                            val voiceAndSend: @Composable () -> Unit = {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!sending) Box(round.clickable(enabled = !listening) { onMicClick() }, contentAlignment = Alignment.Center) {
                                        Icon(painterResource(R.drawable.ic_wave), contentDescription = stringResource(R.string.ai_act_record), tint = cs.onSurface, modifier = Modifier.size(22.dp))
                                    }
                                    Box(
                                        Modifier.size(44.dp).clip(CircleShape)
                                            .background(Brush.linearGradient(NewLook.colors().map { it.copy(alpha = if (sending || (canSend && !showMic)) 1f else 0.28f) }))
                                            .clickable(enabled = sending || (canSend && !showMic)) { if (sending) stop() else send() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        val tint = if (!sending && (showMic || !canSend)) cs.onSurfaceVariant else if (NewLook.on) Color.White else candy.onCta
                                        if (sending) Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.stop), tint = tint)
                                        else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = stringResource(R.string.send), tint = tint)
                                    }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (buttonFirst) { voiceAndSend(); plusButton() } else { plusButton(); voiceAndSend() }
                            }
                        }
                    }
                    }
                    Column(Modifier.fillMaxWidth()) {
                        SlashMenu(input) { input = it }
                        inputBox()
                    }
                }
            }
        }
        }
        }
    }
    viewImage?.let { a -> ImageViewerOverlay(a) { viewImage = null } }
    }

    reminderAsk?.let { a -> NoteReminderFlow(a, onFinished = { reminderAsk = null }) }
    if (agentActions.isNotEmpty()) {
        ActionConfirm(
            agentActions,
            // what a Drive or Gmail read found goes to Candy as a new message (it appears in the chat with its attachment)
            onFollowUp = { text, att -> pending.add(att); sendText(text, false) },
            conversationId = convId ?: "",
            onRan = { reload() },
        ) { agentActions = emptyList() }
    }

    whyFor?.let { id -> WhyDialog(id) { whyFor = null } }
    shareUpTo?.let { upto ->
        val cid = convId
        if (cid != null) {
            ShareCopyDialog(cid, upto) { shareUpTo = null }
        }
    }

    // after an update: what is new, once
    var showNew by remember { mutableStateOf(WhatsNew.due(ctx)) }
    if (showNew) WhatsNewDialog(onDismiss = { WhatsNew.markSeen(ctx); showNew = false })

    shareFor?.let { target ->
        AlertDialog(
            modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
            onDismissRequest = { shareFor = null },
            containerColor = glassContainer(cs.surfaceContainerHigh),
            titleContentColor = cs.onSurface,
            title = { Text(stringResource(R.string.ai_share_title)) },
            text = {
                Column {
                    AiShareChoice(stringResource(R.string.ai_share_one)) {
                        shareFor = null
                        shareReply(target.text)
                    }
                    AiShareChoice(stringResource(R.string.ai_share_all)) {
                        shareFor = null
                        shareChat()
                    }
                    AiShareChoice(stringResource(R.string.export_pdf)) {
                        shareFor = null
                        exportChat(true)
                    }
                    AiShareChoice(stringResource(R.string.export_text)) {
                        shareFor = null
                        exportChat(false)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { shareFor = null }) { Text(stringResource(R.string.cancel), color = cs.onSurfaceVariant) }
            },
        )
    }
}

@Composable
private fun AiShareChoice(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 14.dp),
    )
}


/**
 * "Look at my screen" from the capsule: Candy steps aside (the app goes to the back), a screenshot of whatever is behind is taken
 * through the accessibility service (no "share your screen" prompt), and Candy See opens with the picture attached.
 * Without the accessibility service (or before Android 11) there is no silent way to do it, so the person is told.
 */
private fun lookAtScreen(ctx: Context, scope: kotlinx.coroutines.CoroutineScope) {
    val svc = CandyAgentService.inst
    if (svc == null || Build.VERSION.SDK_INT < 30) {
        Toast.makeText(ctx, ctx.getString(R.string.capsule_see_need), Toast.LENGTH_LONG).show()
        return
    }
    val app = ctx.applicationContext
    var c: Context? = ctx
    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
    (c as? android.app.Activity)?.moveTaskToBack(true)
    scope.launch {
        delay(800)   // let the other screen come up before the picture
        val shot = svc.screenshotBitmap()
        if (shot == null) {
            Toast.makeText(app, app.getString(R.string.see_no_screen), Toast.LENGTH_LONG).show()
            return@launch
        }
        SeeHolder.shot = shot
        try {
            // started from the accessibility service, which the system lets open a screen while Candy is in the background
            svc.startActivity(android.content.Intent(svc, EdgeActivity::class.java).putExtra("shot", true).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            Toast.makeText(app, app.getString(R.string.see_no_screen), Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun OptChip(label: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        label, color = cs.onPrimaryContainer, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(CircleShape).background(cs.primaryContainer).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
