package com.zhigeng.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhigeng.app.domain.ChangeRules
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.TaskStatus
import java.time.LocalDateTime

private enum class HomeFilter(val label: String) {
    ALL("全部"),
    TODO("待处理"),
    SUBMITTED("已交 · 待确认"),
    FINISHED("已结束"),
}

@Composable
fun HomeScreen(
    state: AppState,
    onAbout: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenTask: (String) -> Unit,
) {
    val pending = state.proposals.filter { it.status == ProposalStatus.PENDING }
    val conflictIds = ChangeRules.conflictIds(state.proposals)
    val pendingByTask = pending.groupBy { it.taskId }
    var filter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    val filteredTasks = state.tasks
        .filter { task ->
            when (filter) {
                HomeFilter.ALL -> true
                HomeFilter.TODO -> task.status == TaskStatus.NOT_STARTED || task.status == TaskStatus.IN_PROGRESS
                HomeFilter.SUBMITTED -> task.status == TaskStatus.SUBMITTED_PENDING
                HomeFilter.FINISHED -> task.status == TaskStatus.DONE || task.status == TaskStatus.CANCELLED
            }
        }
        .sortedWith(
            compareBy<com.zhigeng.app.model.Task> { task ->
                val unresolved = pendingByTask[task.id].orEmpty()
                when {
                    unresolved.any { it.id in conflictIds } -> 0
                    unresolved.isNotEmpty() -> 1
                    else -> 2
                }
            }.thenBy { it.status == TaskStatus.DONE || it.status == TaskStatus.CANCELLED }
                .thenBy { it.dueAt ?: Long.MAX_VALUE },
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            BrandHeader(demoMode = state.demoMode, onAbout = onAbout)
        }
        item(key = "hero") {
            TodayHero(
                pendingCount = pending.size,
                conflictTaskCount = conflictIds.mapNotNull { id ->
                    pending.firstOrNull { it.id == id }?.taskId
                }.distinct().size,
                onReview = onOpenInbox,
            )
        }
        item(key = "section") {
            Column(Modifier.padding(top = 10.dp)) {
                Text(
                    text = "${Formats.todayTitle(System.currentTimeMillis())} · 今天先对清楚",
                    style = MaterialTheme.typography.labelMedium,
                    color = Ochre,
                )
                Spacer(Modifier.height(5.dp))
                SectionHeading(
                    title = "现在要处理",
                    subtitle = if (pending.isNotEmpty()) {
                        "未确认前，原任务值不会变。先看来源，再决定采用哪条说法。"
                    } else {
                        "没有悬而未决的说法。按当前记录推进，完成后留下一笔。"
                    },
                )
            }
        }
        item(key = "filters") {
            SelectablePillRow(
                options = HomeFilter.entries.map { it to it.label },
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (filteredTasks.isEmpty()) {
            item(key = "empty") {
                EmptyNote(
                    title = if (state.tasks.isEmpty()) "还没有任务" else "这个筛选下没有任务",
                    body = if (state.tasks.isEmpty()) {
                        "点击右下角“新建任务”，先记下你现在确定的状态。也可以从右上角恢复演示数据。"
                    } else {
                        "换一个筛选看看，或新建一项任务。"
                    },
                )
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                val unresolved = pendingByTask[task.id].orEmpty()
                val taskConflictCount = unresolved.count { it.id in conflictIds }
                TaskCard(
                    task = task,
                    pendingCount = unresolved.size,
                    conflictCount = taskConflictCount,
                    onClick = { onOpenTask(task.id) },
                )
            }
        }
        item(key = "footer") {
            Text(
                "离线演示版 · 不读取通知、不登录教务、不上传数据",
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp),
            )
        }
    }
}

@Composable
private fun TodayHero(
    pendingCount: Int,
    conflictTaskCount: Int,
    onReview: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(ForestDeep, Forest, Color(0xFF3A7059)),
                ),
            ),
    ) {
        // 两枚很轻的弧线像纸上的印章压痕，只做空间提示，不抢内容。
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = PureWhite.copy(alpha = 0.065f),
                radius = size.width * 0.38f,
                center = Offset(size.width * 0.96f, size.height * 0.08f),
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(
                color = PureWhite.copy(alpha = 0.045f),
                radius = size.width * 0.26f,
                center = Offset(size.width * 0.98f, size.height * 0.03f),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 21.dp, bottom = 20.dp)) {
            Text(
                "ZHIGENG  /  证据型确认清单",
                style = MaterialTheme.typography.labelSmall,
                color = Paper.copy(alpha = 0.66f),
                letterSpacing = 1.2.sp,
            )
            Spacer(Modifier.height(15.dp))
            Text(
                "先对账，\n再确认。",
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 36.sp, lineHeight = 44.sp),
                color = Paper,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "一条通知，不等于一个事实。\n把原文放在旁边，再决定要不要改。",
                style = MaterialTheme.typography.bodyMedium,
                color = Paper.copy(alpha = 0.82f),
                lineHeight = 22.sp,
            )
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroStat(number = pendingCount.toString(), label = "条变化待确认")
                Spacer(Modifier.width(14.dp))
                Box(
                    Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(PureWhite.copy(alpha = 0.18f)),
                )
                Spacer(Modifier.width(14.dp))
                HeroStat(number = conflictTaskCount.toString(), label = "项任务有冲突")
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onReview,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Paper,
                        contentColor = ForestDeep,
                    ),
                    contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
                ) {
                    Text(
                        if (pendingCount > 0) "去核对 →" else "看收件箱 →",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStat(number: String, label: String) {
    Column {
        Text(
            text = number,
            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp),
            color = Paper,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Paper.copy(alpha = 0.68f),
        )
    }
}
