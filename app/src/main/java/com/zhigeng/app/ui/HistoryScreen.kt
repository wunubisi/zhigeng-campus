package com.zhigeng.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AppState
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HistoryScreen(state: AppState) {
    val grouped = state.events
        .sortedByDescending { it.createdAt }
        .groupBy { Formats.local(it.createdAt).toLocalDate() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 40.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(top = 12.dp, bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("变更记录", style = MaterialTheme.typography.headlineLarge, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "谁改了什么、依据哪句原文，都留在这里。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                        )
                    }
                    TonePill("${state.events.size} 条记录", InkMuted, PaperDeep)
                }
                Spacer(Modifier.height(14.dp))
                InlineNotice("记录不是装饰：每次确认都会写下新值、旧值、来源原文的时间；不采用、撤回和手动标记状态也会单独记一笔。")
            }
        }
        if (grouped.isEmpty()) {
            item(key = "empty") {
                EmptyNote(
                    title = "还没有记录",
                    body = "新建或确认一项任务变化后，来龙去脉会出现在这里。",
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        grouped.forEach { (day: LocalDate, dayEvents) ->
            item(key = "day_$day") {
                DayLabel(day)
            }
            dayEvents.forEach { event ->
                item(key = event.id) {
                    EventCard(event)
                }
            }
        }
        item(key = "footer") {
            Text(
                "当前记录只保存在这台设备。0.1 没有云同步、导出或跨设备恢复；卸载或清空数据会丢失本地记录。",
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun DayLabel(day: LocalDate) {
    Row(
        modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${day.monthValue}月${day.dayOfMonth}日",
            style = MaterialTheme.typography.titleSmall,
            color = Ink,
        )
        Text(
            "  ${day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.CHINA)}",
            style = MaterialTheme.typography.labelSmall,
            color = InkFaint,
        )
    }
}
