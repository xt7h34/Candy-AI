package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The welcome tour: every page is a small moving picture of the real feature (it repeats by itself), a title and two lines.
 * First launch shows the short version; the settings (App → tour) show all of it. A page can have a "try it" button that opens the feature.
 */
private class TourStep(val demo: Int, val title: Int, val body: Int, val tryKey: String? = null, val tryLabel: Int = 0)

private val allTourSteps = listOf(
    TourStep(0, R.string.tour2_t0, R.string.tour2_b0),
    TourStep(1, R.string.tour2_t1, R.string.tour2_b1),
    TourStep(2, R.string.tour2_t2, R.string.tour2_b2, "capsule", R.string.tour2_try_capsule),
    TourStep(3, R.string.tour2_t3, R.string.tour2_b3),
    TourStep(4, R.string.tour2_t4, R.string.tour2_b4, "memory", R.string.tour2_try_memory),
    TourStep(5, R.string.tour2_t5, R.string.tour2_b5),
    TourStep(6, R.string.tour2_t6, R.string.tour2_b6, "friends", R.string.tour2_try_friends),
    TourStep(7, R.string.tour2_t7, R.string.tour2_b7),
    TourStep(8, R.string.tour2_t8, R.string.tour2_b8, "look", R.string.tour2_try_look),
)

/** The pages of the short version, by position in [allTourSteps]. */
private val shortTourSteps = listOf(0, 1, 2, 3, 8)

@Composable
fun TourScreen(onDone: () -> Unit, full: Boolean = false, onTry: (String) -> Unit = {}) {
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    val pages = remember(full) { if (full) allTourSteps else shortTourSteps.map { allTourSteps[it] } }
    val pager = rememberPagerState(pageCount = { pages.size })
    BackHandler { onDone() }
    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
            if (pager.currentPage < pages.lastIndex) {
                TextButton(onClick = onDone, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.tour_skip), color = c.subtext) }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            val p = pages[i]
            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                // only the page in front moves
                if (pager.currentPage == i) TourDemo(p.demo) else Spacer(Modifier.size(width = 290.dp, height = 210.dp))
                Text(stringResource(p.title), color = c.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(stringResource(p.body), color = c.subtext, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                if (p.tryKey != null) {
                    TextButton(onClick = { onTry(p.tryKey) }) { Text(stringResource(p.tryLabel), color = c.userBubble) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.Center) {
            for (i in pages.indices) {
                val on = i == pager.currentPage
                Box(Modifier.padding(horizontal = 4.dp).size(if (on) 10.dp else 8.dp).clip(CircleShape).background(if (on) c.cta else c.border))
            }
        }
        val last = pager.currentPage == pages.lastIndex
        GlassButton(
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp).height(56.dp),
        ) { Text(stringResource(if (last) R.string.tour_start else R.string.tour_next), style = MaterialTheme.typography.titleMedium) }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// the moving pictures

@Composable
private fun rememberClock(): State<Float> {
    val tr = rememberInfiniteTransition(label = "tour")
    return tr.animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart), label = "t")
}

/** 0 before [a], 1 after [b], in between a straight line. */
private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)

@Composable
internal fun TourDemo(kind: Int) {
    val c = LocalCandy.current
    val t by rememberClock()
    // the pictures are laid out left to right in either language, so the positions of the hand always match
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            Modifier.size(width = 290.dp, height = 210.dp).clip(RoundedCornerShape(28.dp)).background(c.surface)
                .border(1.dp, c.border, RoundedCornerShape(28.dp)),
        ) {
            when (kind) {
                0 -> DemoChat(t)
                1 -> DemoVoice(t)
                2 -> DemoCapsule(t)
                3 -> DemoSee(t)
                4 -> DemoMemory(t)
                5 -> DemoTools(t)
                6 -> DemoFriends(t)
                7 -> DemoShare(t)
                else -> DemoStyle(t)
            }
        }
    }
}

@Composable
private fun BoxScope.Bubble(text: String, mine: Boolean, a: Float, modifier: Modifier = Modifier) {
    val c = LocalCandy.current
    Box(
        modifier.align(if (mine) Alignment.TopEnd else Alignment.BottomStart).padding(14.dp)
            .graphicsLayer { alpha = a; translationY = (1f - a) * 14f }
            .clip(RoundedCornerShape(18.dp)).background(if (mine) c.userBubble else c.border).padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(text, color = if (mine) c.onUserBubble else c.text, fontSize = 13.sp) }
}

@Composable
private fun BoxScope.DemoChat(t: Float) {
    Bubble(stringResource(R.string.tourd_q), true, seg(t, 0.05f, 0.2f))
    val dots = seg(t, 0.25f, 0.32f) * (1f - seg(t, 0.45f, 0.5f))
    Bubble("• • •", false, dots)
    Bubble(stringResource(R.string.tourd_a), false, seg(t, 0.5f, 0.62f))
}

@Composable
private fun BoxScope.DemoVoice(t: Float) {
    val c = LocalCandy.current
    val words = stringResource(R.string.tourd_voice_words).split(" ")
    val n = (seg(t, 0.1f, 0.7f) * words.size).toInt().coerceAtMost(words.size)
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 18.dp).clip(RoundedCornerShape(16.dp)).background(c.border).padding(horizontal = 14.dp, vertical = 10.dp),
    ) { Text(words.take(n).joinToString(" ").ifEmpty { " " }, color = c.text, fontSize = 14.sp) }
    val ring = (t * 3f) % 1f
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).size(52.dp)
            .graphicsLayer { scaleX = 1f + ring * 0.9f; scaleY = 1f + ring * 0.9f; alpha = (1f - ring) * 0.5f }
            .clip(CircleShape).background(c.cta),
    )
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).size(52.dp).clip(CircleShape).background(c.cta), contentAlignment = Alignment.Center) {
        Text("🎤", fontSize = 22.sp)
    }
    Box(
        Modifier.align(Alignment.BottomStart).padding(12.dp).graphicsLayer { alpha = seg(t, 0.75f, 0.85f) }
            .clip(RoundedCornerShape(12.dp)).background(c.border).padding(horizontal = 9.dp, vertical = 4.dp),
    ) { Text("Hey Candy", color = c.subtext, fontSize = 11.sp) }
}

@Composable
private fun BoxScope.DemoCapsule(t: Float) {
    val c = LocalCandy.current
    val drop = seg(t, 0.02f, 0.14f)
    val done = seg(t, 0.7f, 0.78f)
    Column(
        Modifier.align(Alignment.TopCenter).padding(14.dp).fillMaxWidth()
            .graphicsLayer { translationY = -(1f - drop) * 260f; alpha = 1f - done }
            .clip(RoundedCornerShape(22.dp)).background(c.border).padding(14.dp),
    ) {
        Text(stringResource(R.string.tourd_cap), color = c.text, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.cta).padding(horizontal = 14.dp, vertical = 7.dp)) {
                Text(stringResource(R.string.tourd_cap_ok), color = c.onCta, fontSize = 12.sp)
            }
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(c.surface).padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text(stringResource(R.string.tourd_cap_snooze), color = c.subtext, fontSize = 12.sp)
            }
        }
    }
    Box(
        Modifier.align(Alignment.TopCenter).padding(14.dp).fillMaxWidth().graphicsLayer { alpha = done }
            .clip(RoundedCornerShape(22.dp)).background(c.cta).padding(vertical = 26.dp),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.tourd_cap_done), color = c.onCta, fontSize = 15.sp) }
    // the finger
    val move = seg(t, 0.3f, 0.55f)
    val press = seg(t, 0.58f, 0.64f) * (1f - seg(t, 0.66f, 0.7f))
    Box(
        Modifier.offset(x = (200f - 154f * move).dp, y = (190f - 100f * move).dp)
            .graphicsLayer { scaleX = 1f - press * 0.35f; scaleY = 1f - press * 0.35f; alpha = seg(t, 0.28f, 0.34f) * (1f - seg(t, 0.7f, 0.76f)) }
            .size(30.dp).clip(CircleShape).background(c.userBubble.copy(alpha = 0.5f)).border(2.dp, c.userBubble, CircleShape),
    )
}

@Composable
private fun BoxScope.DemoSee(t: Float) {
    val c = LocalCandy.current
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 22.dp).size(width = 230.dp, height = 96.dp).clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF9A76), Color(0xFF6A4BD6)))),
    )
    Canvas(Modifier.fillMaxSize()) {
        val sweep = 360f * seg(t, 0.15f, 0.55f)
        drawArc(
            color = c.cta, startAngle = -90f, sweepAngle = sweep, useCenter = false,
            topLeft = Offset(size.width / 2f - 125.dp.toPx(), 14.dp.toPx()), size = Size(250.dp.toPx(), 112.dp.toPx()),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
        )
    }
    Bubble(stringResource(R.string.tourd_see), false, seg(t, 0.65f, 0.78f))
}

@Composable
private fun BoxScope.DemoMemory(t: Float) {
    val c = LocalCandy.current
    val texts = listOf(R.string.tourd_m1, R.string.tourd_m2, R.string.tourd_m3)
    Column(Modifier.align(Alignment.Center).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (i in 0..2) {
            val gone = if (i == 1) seg(t, 0.62f, 0.8f) else 0f
            val pick = if (i == 1) seg(t, 0.35f, 0.45f) * (1f - seg(t, 0.6f, 0.62f)) else 0f
            Row(
                Modifier.fillMaxWidth().graphicsLayer { alpha = (1f - gone) * seg(t, 0.02f + i * 0.06f, 0.12f + i * 0.06f); translationX = gone * 120f }
                    .clip(RoundedCornerShape(14.dp)).background(c.border)
                    .then(if (pick > 0f) Modifier.border(2.dp, c.cta, RoundedCornerShape(14.dp)) else Modifier).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(texts[i]), color = c.text, fontSize = 13.sp)
                if (i == 1) Text("🗑", fontSize = 13.sp, modifier = Modifier.graphicsLayer { alpha = seg(t, 0.45f, 0.55f) })
            }
        }
    }
}

@Composable
private fun BoxScope.DemoTools(t: Float) {
    val c = LocalCandy.current
    val items = listOf("📁" to R.string.tourd_t1, "📓" to R.string.tourd_t2, "📝" to R.string.tourd_t3, "🫙" to R.string.tourd_t4, "🌿" to R.string.tourd_t5, "🔖" to R.string.tourd_t6)
    Column(Modifier.align(Alignment.Center).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (r in 0..1) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (k in 0..2) {
                    val i = r * 3 + k
                    val p = seg(t, 0.05f + i * 0.08f, 0.2f + i * 0.08f)
                    Column(
                        Modifier.size(width = 80.dp, height = 74.dp).graphicsLayer { alpha = p; scaleX = 0.5f + 0.5f * p; scaleY = 0.5f + 0.5f * p }
                            .clip(RoundedCornerShape(16.dp)).background(c.border),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(items[i].first, fontSize = 22.sp)
                        Text(stringResource(items[i].second), color = c.text, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.DemoFriends(t: Float) {
    val c = LocalCandy.current
    val faces = listOf("🧑", "👩", "🧔")
    Row(Modifier.align(Alignment.TopCenter).padding(top = 34.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        for (i in 0..2) {
            val p = seg(t, 0.05f + i * 0.12f, 0.2f + i * 0.12f)
            Box(Modifier.graphicsLayer { alpha = p; translationY = (1f - p) * 30f }) {
                Box(Modifier.size(54.dp).clip(CircleShape).background(c.cta), contentAlignment = Alignment.Center) { Text(faces[i], fontSize = 24.sp) }
                val pulse = ((t * 3f) % 1f)
                Box(
                    Modifier.align(Alignment.BottomEnd).size(14.dp).graphicsLayer { scaleX = 1f + pulse * 0.25f; scaleY = 1f + pulse * 0.25f }
                        .clip(CircleShape).background(if (i == 2) c.subtext else Color(0xFF3DDC84)).border(2.dp, c.surface, CircleShape),
                )
            }
        }
    }
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).graphicsLayer { alpha = seg(t, 0.55f, 0.7f); translationY = (1f - seg(t, 0.55f, 0.7f)) * 12f }
            .clip(RoundedCornerShape(16.dp)).background(c.border).padding(horizontal = 14.dp, vertical = 9.dp),
    ) { Text(stringResource(R.string.tourd_space), color = c.text, fontSize = 13.sp) }
}

@Composable
private fun BoxScope.DemoShare(t: Float) {
    val c = LocalCandy.current
    val img = seg(t, 0.05f, 0.25f)
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 22.dp).size(width = 200.dp, height = 100.dp)
            .graphicsLayer { alpha = img; scaleX = 0.8f + 0.2f * img; scaleY = 0.8f + 0.2f * img }
            .clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFC371), Color(0xFFB05BD6)))),
        contentAlignment = Alignment.Center,
    ) { Text("🍬", fontSize = 40.sp) }
    val chip = seg(t, 0.45f, 0.6f)
    Box(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp).graphicsLayer { alpha = chip; translationY = (1f - chip) * 30f }
            .clip(RoundedCornerShape(18.dp)).background(c.cta).padding(horizontal = 16.dp, vertical = 10.dp),
    ) { Text(stringResource(R.string.tourd_share), color = c.onCta, fontSize = 13.sp) }
}

@Composable
private fun BoxScope.DemoStyle(t: Float) {
    val c = LocalCandy.current
    val g = seg(t, 0.35f, 0.55f) * (1f - seg(t, 0.9f, 0.98f))
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 22.dp).size(width = 230.dp, height = 110.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFF9A76), Color(0xFF6A4BD6)))),
    )
    Box(
        Modifier.align(Alignment.TopCenter).padding(top = 52.dp).size(width = 150.dp, height = 48.dp).clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF2A1340).copy(alpha = 1f - g))
            .background(Color.White.copy(alpha = 0.25f * g))
            .border(1.dp, Color.White.copy(alpha = 0.7f * g), RoundedCornerShape(24.dp)),
    )
    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val cols = listOf(Color(0xFF3A1B5C), Color(0xFF4A6B2C), Color(0xFF3B7FB0))
        val on = ((t * 3f).toInt()).coerceIn(0, 2)
        for (i in 0..2) {
            Box(Modifier.size(if (i == on) 28.dp else 22.dp).clip(CircleShape).background(cols[i]).then(if (i == on) Modifier.border(2.dp, c.cta, CircleShape) else Modifier))
        }
    }
}
