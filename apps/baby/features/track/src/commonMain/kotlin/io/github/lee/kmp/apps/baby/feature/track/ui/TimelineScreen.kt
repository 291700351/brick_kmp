package io.github.lee.kmp.apps.baby.feature.track.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.lee.kmp.apps.baby.feature.track.data.DiaperOptions
import io.github.lee.kmp.apps.baby.feature.track.model.BabyEvent
import io.github.lee.kmp.apps.baby.feature.track.model.DiaperDetail
import io.github.lee.kmp.apps.baby.feature.track.model.EventKind
import io.github.lee.kmp.apps.baby.feature.track.model.FeedDetail
import io.github.lee.kmp.apps.baby.feature.track.model.TodaySummary

/**
 * 时间线一屏：**上面回答问题，下面记录，再下面看流水**。
 *
 * 页面只收回调和状态，不认识 ViewModel、Koin、NavController——所以 `@Preview` 里塞一份假状态就能看。
 */
@Composable
fun TimelineScreen(
    state: TimelineUiState,
    onFeedBreast: (String, Int) -> Unit,
    onFeedBottle: (Int) -> Unit,
    onDiaper: (String) -> Unit,
    onStartSleep: () -> Unit,
    onEndSleep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SummaryHeadline(summary = state.summary, now = state.now)

        RecordPanel(
            sleeping = state.summary?.sleepingSince != null,
            onFeedBreast = onFeedBreast,
            onFeedBottle = onFeedBottle,
            onDiaper = onDiaper,
            onStartSleep = onStartSleep,
            onEndSleep = onEndSleep,
        )

        // 失败提示只用一行字：v1 没有全局 Snackbar 宿主，多引一层不如少引一层
        state.message?.let { message ->
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Text("过去 24 小时", style = MaterialTheme.typography.labelLarge)
        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.events, key = { it.id }) { event ->
                EventRow(event = event, now = state.now)
            }
        }
    }
}

/** 这一屏最上面那行大字：真正要回答的只有"上次喂奶多久前"。 */
@Composable
private fun SummaryHeadline(summary: TodaySummary?, now: Long) {
    val since = summary?.sinceLastFeedMinutes
    val headline = when {
        summary == null -> "读取中…"
        since == null -> "还没记录喂奶"
        since < 1 -> "刚刚喂过"
        since < 60 -> "距上次喂奶 $since 分钟"
        else -> "距上次喂奶 ${since / 60} 小时 ${since % 60} 分"
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(headline, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Start)
        Spacer(Modifier.height(4.dp))
        Text(
            text = summary?.let {
                "喂 ${it.feedCount} 次 · 睡 ${it.sleepMinutes / 60} 小时 ${it.sleepMinutes % 60} 分 · 尿布 ${it.diaperCount} 次"
            } ?: "",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** 记录区：两排按钮，全部一键完成，不做弹窗填写（夜里单手操作，每多一步就少一次记录）。 */
@Composable
private fun RecordPanel(
    sleeping: Boolean,
    onFeedBreast: (String, Int) -> Unit,
    onFeedBottle: (Int) -> Unit,
    onDiaper: (String) -> Unit,
    onStartSleep: () -> Unit,
    onEndSleep: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onFeedBreast("L", 10) }, modifier = Modifier.weight(1f)) { Text("左 10 分") }
            Button(onClick = { onFeedBreast("R", 10) }, modifier = Modifier.weight(1f)) { Text("右 10 分") }
            Button(onClick = { onFeedBottle(90) }, modifier = Modifier.weight(1f)) { Text("瓶喂 90") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { if (sleeping) onEndSleep() else onStartSleep() },
                modifier = Modifier.weight(1.4f),
            ) { Text(if (sleeping) "醒了" else "睡着了") }
            Button(onClick = { onDiaper(DiaperDetail.PEE) }, modifier = Modifier.weight(1f)) { Text("尿") }
            Button(onClick = { onDiaper(DiaperDetail.POO) }, modifier = Modifier.weight(1f)) { Text("便") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 标签统一两三个字：夜里单手点，按钮越短越好点
            DiaperOptions.all.forEach { (wire, label) ->
                Button(onClick = { onDiaper(wire) }, modifier = Modifier.weight(1f)) { Text(label) }
            }
        }
    }
}

@Composable
private fun EventRow(event: BabyEvent, now: Long) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(titleOf(event), style = MaterialTheme.typography.titleSmall)
                Text(subtitleOf(event, now), style = MaterialTheme.typography.bodySmall)
            }
            Text(relativeTime(event.startedAt, now), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun titleOf(event: BabyEvent): String = when (event.kind) {
    EventKind.FEED -> FeedDetail.describe(event.detail)
    EventKind.SLEEP -> "睡眠"
    EventKind.DIAPER -> DiaperDetail.describe(event.detail)
}

private fun subtitleOf(event: BabyEvent, now: Long): String = when (event.kind) {
    EventKind.SLEEP -> {
        val end = event.endedAt
        if (end == null) "进行中" else "共 ${(end - event.startedAt) / 60_000} 分钟"
    }

    else -> ""
}

/** 相对时间。v1 不显示"几点几分"：那需要本地时区，等接日期库一起做，别用 UTC 糊弄。 */
private fun relativeTime(at: Long, now: Long): String {
    val minutes = ((now - at) / 60_000).coerceAtLeast(0)
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes} 分钟前"
        else -> "${minutes / 60} 小时前"
    }
}
