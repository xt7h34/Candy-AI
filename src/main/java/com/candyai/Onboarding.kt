package com.candyai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private class TourPage(val emoji: String, val title: Int, val body: Int)

private val tourPages = listOf(
    TourPage("🍬", R.string.tour_1_title, R.string.tour_1_body),
    TourPage("⭕", R.string.tour_2_title, R.string.tour_2_body),
    TourPage("🗂️", R.string.tour_3_title, R.string.tour_3_body),
    TourPage("🎨", R.string.tour_4_title, R.string.tour_4_body),
    TourPage("⚙️", R.string.tour_5_title, R.string.tour_5_body),
)

/** A short welcome tour (first launch, and again from the settings): what Candy can do and where to find it. */
@Composable
fun TourScreen(onDone: () -> Unit) {
    val c = LocalCandy.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { tourPages.size })
    BackHandler { onDone() }
    Column(Modifier.fillMaxSize().screenBg().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
            if (pager.currentPage < tourPages.lastIndex) {
                TextButton(onClick = onDone, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.tour_skip), color = c.subtext) }
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            val p = tourPages[i]
            Column(
                Modifier.fillMaxSize().padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
            ) {
                Box(
                    Modifier.size(132.dp).clip(RoundedCornerShape(40.dp)).glassBg(RoundedCornerShape(40.dp), MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) { Text(p.emoji, fontSize = 60.sp) }
                Text(stringResource(p.title), color = c.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(stringResource(p.body), color = c.subtext, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.Center) {
            for (i in tourPages.indices) {
                val on = i == pager.currentPage
                Box(
                    Modifier.padding(horizontal = 4.dp).size(if (on) 10.dp else 8.dp).clip(CircleShape)
                        .background(if (on) c.cta else c.border),
                )
            }
        }
        val last = pager.currentPage == tourPages.lastIndex
        GlassButton(
            onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            colors = ButtonDefaults.buttonColors(containerColor = c.cta, contentColor = c.onCta),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 20.dp).height(56.dp),
        ) { Text(stringResource(if (last) R.string.tour_start else R.string.tour_next), style = MaterialTheme.typography.titleMedium) }
    }
}
