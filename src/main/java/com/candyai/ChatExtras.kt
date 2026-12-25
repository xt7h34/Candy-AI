package com.candyai

import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.candyai.NewLook.concise
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

/** Settings the chat must notice the moment they change (the rest of [Store] is read when a screen opens). */
object LivePrefs {
    var quick by mutableStateOf(true)
        private set
    var calm by mutableStateOf(false)
        private set
    var homeIcons by mutableStateOf(true)
        private set
    var capsuleCare by mutableStateOf(true)
        private set
    var capsuleLook by mutableStateOf(0)
        private set
    var capsuleSide by mutableStateOf(0)
        private set

    var showAll by mutableStateOf(true)
        private set
    var showChat by mutableStateOf(true)
        private set
    var showCapsule by mutableStateOf(true)
        private set
    var showFloat by mutableStateOf(true)
        private set
    val seeChat get() = showAll && showChat
    val seeCapsule get() = showAll && showCapsule

    fun updateShow(all: Boolean = showAll, chat: Boolean = showChat, capsule: Boolean = showCapsule, float: Boolean = showFloat) {
        Store.showCandy = all; Store.showCandyChat = chat; Store.showCandyCapsule = capsule; Store.showCandyFloat = float
        showAll = all; showChat = chat; showCapsule = capsule; showFloat = float
    }

    fun load() {
        showAll = Store.showCandy
        showChat = Store.showCandyChat
        showCapsule = Store.showCandyCapsule
        showFloat = Store.showCandyFloat
        quick = Store.quickReplies
        calm = Store.calmCandy
        homeIcons = Store.homeIcons
        capsuleCare = Store.capsuleCare
        capsuleLook = Store.capsuleLook
        capsuleSide = Store.capsuleSide
    }

    fun updateHomeIcons(v: Boolean) { Store.homeIcons = v; homeIcons = v }
    fun updateQuick(v: Boolean) { Store.quickReplies = v; quick = v }
    fun updateCalm(v: Boolean) { Store.calmCandy = v; calm = v }
    fun updateCapsuleCare(v: Boolean) { Store.capsuleCare = v; capsuleCare = v }
    fun updateCapsuleLook(v: Int) { Store.capsuleLook = v; capsuleLook = v }
    fun updateCapsuleSide(v: Int) { Store.capsuleSide = v; capsuleSide = v }
}

/**
 * The older answers of a question that Candy answered again ("send again" replaces the answer on the server, so the app
 * keeps the replaced ones on the phone and lets the person flip between them). Keyed by conversation and the place of the
 * answer in it; a check text (the question) guards against a shifted list.
 */
object Alts {
    private const val MAX_PER = 5
    private const val MAX_KEYS = 100

    /** Bumps whenever something is added, so screens showing the switcher redraw. */
    var version by mutableIntStateOf(0)
        private set

    private class Entry(val check: Int, val texts: List<String>)

    private val mem = LinkedHashMap<String, Entry>()
    private var loaded = false

    private fun prefs() = Store.context().getSharedPreferences("candy_alts", Context.MODE_PRIVATE)

    private fun ensure() {
        if (loaded) return
        loaded = true
        try {
            val o = JSONObject(prefs().getString("all", "{}") ?: "{}")
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                val a = e.getJSONArray("t")
                mem[k] = Entry(e.optInt("c"), (0 until a.length()).map { a.getString(it) })
            }
        } catch (_: Exception) {
        }
    }

    private fun save() {
        val o = JSONObject()
        for ((k, e) in mem) o.put(k, JSONObject().put("c", e.check).put("t", JSONArray(e.texts)))
        prefs().edit().putString("all", o.toString()).apply()
    }

    private fun key(conv: String, index: Int) = "$conv#$index"

    fun get(conv: String, index: Int, question: String): List<String> {
        ensure()
        val e = mem[key(conv, index)] ?: return emptyList()
        return if (e.check == question.hashCode()) e.texts else emptyList()
    }

    fun add(conv: String, index: Int, question: String, oldReply: String) {
        if (oldReply.isBlank()) return
        ensure()
        val k = key(conv, index)
        val old = mem[k]?.takeIf { it.check == question.hashCode() }?.texts ?: emptyList()
        mem.remove(k)
        mem[k] = Entry(question.hashCode(), (old + oldReply).takeLast(MAX_PER))
        while (mem.size > MAX_KEYS) mem.remove(mem.keys.first())
        save()
        version++
    }
}

/** "2 / 3" with arrows, under an answer that has older versions. [position] counts from 0; the last one is the newest. */
@Composable
fun AltSwitcher(position: Int, total: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    val c = LocalCandy.current
    Row(Modifier.padding(start = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(CandyDims.tap).clip(RoundedCornerShape(50)).clickable(enabled = position > 0, role = Role.Button, onClick = onPrev),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.alt_prev),
                tint = if (position > 0) c.text else c.border,
            )
        }
        Text("${position + 1} / $total", color = c.subtext, style = MaterialTheme.typography.labelLarge)
        Box(
            Modifier.size(CandyDims.tap).clip(RoundedCornerShape(50)).clickable(enabled = position < total - 1, role = Role.Button, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.alt_next),
                tint = if (position < total - 1) c.text else c.border,
            )
        }
    }
}

/** The quick replies that fit what Candy just wrote (at most four). */
internal fun quickRepliesFor(ctx: Context, reply: String, hasPictures: Boolean): List<String> {
    fun s(id: Int) = ctx.getString(id)
    val hasCode = reply.contains("```") || Regex("\\[\\[artifact:[a-z0-9]+\\|(html|code)\\|").containsMatchIn(reply)
    val out = ArrayList<String>()
    when {
        hasPictures -> {
            out.add(s(R.string.qr_redraw))
            out.add(s(R.string.qr_describe))
        }
        hasCode -> {
            out.add(s(R.string.qr_code_explain))
            out.add(s(R.string.qr_code_improve))
            out.add(s(R.string.qr_code_example))
        }
        else -> {
            out.add(s(R.string.qr_more))
            out.add(s(R.string.qr_example))
            if (aiPlain(reply).length > 500) out.add(s(R.string.qr_short)) else out.add(s(R.string.qr_simpler))
            out.add(s(R.string.qr_translate))
        }
    }
    return out.take(4)
}

/** A row of tappable chips under Candy's last answer; a tap sends that sentence. */
@Composable
fun QuickReplies(items: List<String>, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 40.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (t in items) ChipPill(t, false, { onPick(t) })
    }
}

private class HomeCard(
    val emoji: String,
    val icon: ImageVector,
    val dark: Color,
    val light: Color,
    val title: Int,
    val sub: Int,
    val prompt: Int,
)

private val homePool = listOf(
    HomeCard("✍️", Icons.Rounded.Edit, Color(0xFFFF8FB1), Color(0xFFB02F8A), R.string.home_1_t, R.string.home_1_s, R.string.home_1_p),
    HomeCard("📚", Icons.Rounded.School, Color(0xFF8EE08A), Color(0xFF2E7D32), R.string.home_2_t, R.string.home_2_s, R.string.home_2_p),
    HomeCard("🧠", Icons.Rounded.Lightbulb, Color(0xFFFFA86B), Color(0xFFB45309), R.string.home_3_t, R.string.home_3_s, R.string.home_3_p),
    HomeCard("📝", Icons.Rounded.Notes, Color(0xFFA8B5FF), Color(0xFF4452C8), R.string.home_4_t, R.string.home_4_s, R.string.home_4_p),
    HomeCard("💻", Icons.Rounded.Code, Color(0xFFFFD166), Color(0xFFA87500), R.string.home_5_t, R.string.home_5_s, R.string.home_5_p),
    HomeCard("🍳", Icons.Rounded.Restaurant, Color(0xFFFF8A75), Color(0xFFC23B22), R.string.home_6_t, R.string.home_6_s, R.string.home_6_p),
    HomeCard("🌍", Icons.Rounded.Translate, Color(0xFF7FB9E9), Color(0xFF2A74B8), R.string.home_7_t, R.string.home_7_s, R.string.home_7_p),
    HomeCard("🎨", Icons.Rounded.Brush, Color(0xFF6FE0D6), Color(0xFF0E8A80), R.string.home_8_t, R.string.home_8_s, R.string.home_8_p),
    HomeCard("💬", Icons.Rounded.ChatBubbleOutline, Color(0xFFBC96E6), Color(0xFFE0365F), R.string.home_9_t, R.string.home_9_s, R.string.home_9_p),
)

/**
 * What an empty chat offers: four cards (picked differently each time) that fill the message box with a way to begin.
 * Each has a tinted tile (a line icon, or an emoji if the person picked that in the settings), a title, a short line
 * under it and a small arrow; the card is slightly see-through so the picture shows behind it.
 */
@Composable
fun HomeSuggestions(onPick: (String) -> Unit) {
    val c = LocalCandy.current
    val dark = rememberDark()
    val cards = remember { pickHome(Store.goalSet()) }
    val icons = LivePrefs.homeIcons
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(22.dp)
    val tileShape = RoundedCornerShape(14.dp)
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (LivePrefs.seeChat) 0.72f else 1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in cards.chunked(2)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (card in row) {
                    val prompt = stringResource(card.prompt)
                    val tint = if (dark) card.dark else card.light
                    // Solid: the usual see-through card. Glass: the real glass of the chosen style (blur and, for Liquid, the bent edge)
                    val cardLook: Modifier = if (CandyGlass.current == GlassStyle.Solid) {
                        Modifier.clip(shape).background(fill).concise(shape)
                    } else {
                        Modifier.glassFill(shape).concise(shape)
                    }
                    val tileLook: Modifier = if (CandyGlass.current == GlassStyle.Solid) {
                        Modifier.clip(tileShape).background(tint.copy(alpha = 0.16f)).border(1.dp, tint.copy(alpha = 0.30f), tileShape)
                    } else {
                        Modifier.glassFill(tileShape, heavy = false).background(tint.copy(alpha = 0.20f))
                    }
                    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    val down by touch.collectIsPressedAsState()
                    val size by androidx.compose.animation.core.animateFloatAsState(if (down) 0.95f else 1f, label = "press")
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .heightIn(min = 108.dp)
                            .graphicsLayer { scaleX = size; scaleY = size }
                            .then(cardLook)
                            .clickable(interactionSource = touch, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button) { onPick(prompt) }
                            .padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .then(tileLook),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (icons) Icon(card.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                                else Text(card.emoji, fontSize = 20.sp)
                            }
                            Icon(
                                Icons.Rounded.NorthEast, null, tint = c.subtext,
                                modifier = Modifier.padding(top = 2.dp).size(18.dp).graphicsLayer { scaleX = if (rtl) -1f else 1f },
                            )
                        }
                        Column {
                            Text(stringResource(card.title), color = c.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(card.sub), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Copy and edit under one of the person's own messages. */
@Composable
fun UserMsgActions(onCopy: () -> Unit, onEdit: () -> Unit) {
    val c = LocalCandy.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        for ((icon, desc, act) in listOf(
            Triple(Icons.Rounded.ContentCopy, R.string.ai_act_copy, onCopy),
            Triple(Icons.Rounded.Edit, R.string.msg_edit_resend, onEdit),
        )) {
            Box(
                Modifier.size(CandyDims.tap).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = act),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, stringResource(desc), tint = c.subtext, modifier = Modifier.size(17.dp)) }
        }
        Spacer(Modifier.width(2.dp))
    }
}

/** Above the message box while an old message is being reworded: it will go as a new message. */
@Composable
fun EditBanner(onCancel: () -> Unit) {
    val c = LocalCandy.current
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Edit, null, tint = c.subtext, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.edit_banner), color = c.subtext, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(CandyDims.tap).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel), tint = c.subtext, modifier = Modifier.size(18.dp)) }
    }
}

// which suggestion cards (positions in homePool) fit each answer to "what do you use Candy for?"
private val goalCards = mapOf(
    "study" to setOf(1, 2, 3),
    "work" to setOf(0, 3, 4, 6),
    "chat" to setOf(5, 7, 8, 2),
)

/** Four cards: up to three that fit your goals first, then random ones. With no goals picked it is just random. */
private fun pickHome(goals: Set<String>): List<HomeCard> {
    val want = goals.flatMap { goalCards[it] ?: emptySet() }.toSet()
    val first = homePool.filterIndexed { i, _ -> i in want }.shuffled().take(3)
    return (first + homePool.shuffled()).distinct().take(4)
}
