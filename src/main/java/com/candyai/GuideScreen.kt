package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * The long guide: an index of chapters, and in each chapter one feature from start to end, a screen at a time.
 * Opened from Settings → App, or from the "?" on a settings page (which opens that page's chapter).
 */
@Composable
fun GuideScreen(onClose: () -> Unit, startChapter: String? = null, onTry: (String) -> Unit = {}) {
    val c = LocalCandy.current
    val arabic = Lang.code(LocalContext.current) == "ar"
    var chapter by remember { mutableStateOf(GuideData.byId(startChapter)) }
    val back: () -> Unit = { if (chapter != null) { chapter = null } else { onClose() } }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIconButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), { back() }, tint = c.text)
            Text(
                chapter?.title?.get(arabic) ?: stringResource(R.string.guide_title),
                color = c.text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp), maxLines = 2,
            )
        }
        val ch = chapter
        if (ch == null) GuideIndex(arabic) { chapter = it } else GuideChapterView(ch, arabic, onTry, onIndex = { chapter = null })
    }
}

@Composable
private fun GuideIndex(arabic: Boolean, onOpen: (GuideChapter) -> Unit) {
    val c = LocalCandy.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = CandyDims.screenPad, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.guide_intro), color = c.subtext, style = MaterialTheme.typography.bodyMedium)
        val goals = Store.goalSet()
        val mine = GuideData.relevant(goals)
        var query by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
        androidx.compose.material3.OutlinedTextField(
            query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
            placeholder = { Text(stringResource(R.string.guide_search)) },
        )
        val q = query.trim()
        for (ch in GuideData.chaptersFor(goals).filter { ch ->
            q.isEmpty() || ch.title.get(arabic).contains(q, true) || ch.steps.any { it.title.get(arabic).contains(q, true) || it.body.get(arabic).contains(q, true) }
        }) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(20.dp))
                    .clickable { onOpen(ch) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(c.border), contentAlignment = Alignment.Center) { Text(ch.emoji, fontSize = 24.sp) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(ch.title.get(arabic), color = c.text, style = MaterialTheme.typography.titleMedium)
                    Text(ch.sub.get(arabic), color = c.subtext, style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.guide_steps, ch.steps.size) + if (ch.id in mine) " · " + stringResource(R.string.guide_for_you) else "", color = c.userBubble, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GuideChapterView(ch: GuideChapter, arabic: Boolean, onTry: (String) -> Unit, onIndex: () -> Unit) {
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { ch.steps.size })
    val last = pager.currentPage == ch.steps.lastIndex
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.border)) {
            Box(Modifier.fillMaxWidth((pager.currentPage + 1f) / ch.steps.size).fillMaxHeight().background(c.cta))
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            val step = ch.steps[i]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                if (step.demo >= 0 && pager.currentPage == i) {
                    TourDemo(step.demo)
                } else {
                    // a plain picture (also stands in for a moving one while its page is not the one in front)
                    Box(
                        Modifier.size(width = 290.dp, height = 210.dp).clip(RoundedCornerShape(28.dp)).background(c.surface)
                            .border(1.dp, c.border, RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(step.emoji, fontSize = 64.sp) }
                }
                Text(step.title.get(arabic), color = c.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(step.body.get(arabic), color = c.subtext, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
        Text(
            "${pager.currentPage + 1} / ${ch.steps.size}", color = c.subtext, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = TextAlign.Center,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(
                onClick = { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onIndex() },
                modifier = Modifier.height(52.dp),
            ) { Text(stringResource(if (pager.currentPage > 0) R.string.guide_prev else R.string.guide_index), color = c.subtext) }
            if (last && ch.tryKey != null) {
                GlassButton(
                    onClick = { onTry(ch.tryKey) },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(ch.tryLabel?.get(arabic) ?: stringResource(R.string.guide_try), style = MaterialTheme.typography.titleMedium) }
            } else {
                GlassButton(
                    onClick = { if (last) onIndex() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) { Text(stringResource(if (last) R.string.guide_index else R.string.tour_next), style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
