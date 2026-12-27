package com.zhigeng.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zhigeng.app.data.platform.SourcePlatform
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus
import java.util.Calendar

@Composable
fun AppBrandLine(trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZhiGengMark(34.dp)
        Spacer(Modifier.width(10.dp))
        Text("知更", style = MaterialTheme.typography.titleLarge, color = Forest)
        Spacer(Modifier.weight(1f))
        if (trailing != null) trailing()
    }
}

fun sourceName(origin: String): String =
    if (origin == "USER") "备忘" else SourcePlatform.fromCode(origin)?.label ?: "已导入"

fun sourceTone(origin: String): Pair<Color, Color> = when (origin) {
    "TRONCLASS" -> Forest to ForestSoft
    "YUKETANG" -> Ochre to OchreSoft
    "PIGAI" -> Tidal to TidalSoft
    "CHAOXING" -> Brick to BrickSoft
    "USER" -> InkMuted to PaperDeep
    else -> InkMuted to PaperDeep
}

private enum class AssignmentFilter(val label: String) {
    ALL("全部"),
    TODO("待办"),
    DONE("已完成"),
}

private fun Task.isClosed(): Boolean = status == TaskStatus.DONE || status == TaskStatus.CANCELLED

private fun Task.dueText(now: Long): String {
    val due = dueAt
    return when {
        due == null -> "未注明截止时间"
        !isClosed() && due < now -> "已截止 · ${Formats.dueLabel(due)}"
        else -> "截止 · ${Formats.dueLabel(due)}"
    }
}

@Composable
fun AssignmentsScreen(
    state: AppState,
    onOpenTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onOpenPlatforms: () -> Unit,
    onOpenMemo: () -> Unit,
    onRefresh: () -> Unit,
) {
    var filter by remember { mutableStateOf(AssignmentFilter.ALL) }
    val now = System.currentTimeMillis()
    val connectedCount = state.platforms.values.count { it.connected }
    // 备忘只在自己的入口出现，不混进作业清单，也不占作业数量。
    val homework = state.tasks.filter { it.origin != "USER" }
    val sortedTasks = remember(homework) {
        homework.sortedWith(
            compareBy<Task> { it.isClosed() }
                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                .thenBy { it.title },
        )
    }
    val visibleTasks = sortedTasks.filter { task ->
        when (filter) {
            AssignmentFilter.ALL -> true
            AssignmentFilter.TODO -> !task.isClosed()
            AssignmentFilter.DONE -> task.isClosed()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AppBrandLine(
                    trailing = {
                        IconButton(onClick = onRefresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "同步全部平台",
                                tint = Forest,
                            )
                        }
                    },
                )
            }
            item {
                val summary = when {
                    homework.isEmpty() -> null
                    connectedCount > 0 -> "共 ${homework.size} 项 · 已连接 $connectedCount 个平台"
                    else -> "共 ${homework.size} 项"
                }
                SectionHeading(title = "作业", subtitle = summary)
            }
            if (sortedTasks.isEmpty()) {
                item {
                    EmptyAssignments(
                        hasConnected = connectedCount > 0,
                        onOpenPlatforms = onOpenPlatforms,
                        onOpenMemo = onOpenMemo,
                        onRefresh = onRefresh,
                    )
                }
            } else {
                item {
                    SelectablePillRow(
                        options = AssignmentFilter.entries.map { it to it.label },
                        selected = filter,
                        onSelect = { filter = it },
                    )
                }
                if (visibleTasks.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceCream),
                            border = BorderStroke(1.dp, Hairline),
                        ) {
                            Text(
                                text = if (filter == AssignmentFilter.TODO) "没有待办的作业。" else "还没有标记为已完成的作业。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkMuted,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                } else {
                    items(visibleTasks, key = { it.id }) { task ->
                        AssignmentCard(
                            task = task,
                            now = now,
                            onOpen = { onOpenTask(task.id) },
                            onDelete = { onDeleteTask(task.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAssignments(
    hasConnected: Boolean,
    onOpenPlatforms: () -> Unit,
    onOpenMemo: () -> Unit,
    onRefresh: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ZhiGengMark(64.dp)
            Spacer(Modifier.height(16.dp))
            Text("还没有作业", style = MaterialTheme.typography.titleLarge, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (hasConnected) {
                    "平台已连接，但暂时没有读到作业，可以再同步一次。"
                } else {
                    "连接雨课堂、学在重邮或批改网，作业会自动汇总。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryAction(
                text = if (hasConnected) "重新同步" else "连接平台",
                onClick = if (hasConnected) onRefresh else onOpenPlatforms,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            SecondaryAction(
                text = "记一条备忘",
                onClick = onOpenMemo,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AssignmentCard(
    task: Task,
    now: Long,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val (sourceForeground, sourceBackground) = sourceTone(task.origin)
    val dueColor = if (!task.isClosed() && task.dueAt != null && task.dueAt < now) Brick else InkMuted
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 8.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TonePill(text = sourceName(task.origin), foreground = sourceForeground, background = sourceBackground)
                Spacer(Modifier.weight(1f))
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    StatusBadge(task.status)
                }
            }
            if (task.course.isNotBlank() && task.course != "未分类") {
                Spacer(Modifier.height(9.dp))
                Text(
                    text = task.course,
                    style = MaterialTheme.typography.labelLarge,
                    color = Forest,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp),
            )
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = task.dueText(now),
                    style = MaterialTheme.typography.bodySmall,
                    color = dueColor,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("移除", style = MaterialTheme.typography.labelLarge, color = InkMuted)
                }
            }
        }
    }
}

@Composable
fun AssignmentDetailScreen(
    state: AppState,
    taskId: String,
    onBack: () -> Unit,
    onChangeStatus: (TaskStatus) -> Unit,
    onDelete: () -> Unit,
) {
    val task = state.tasks.firstOrNull { it.id == taskId }
    var showDelete by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        ZGTopBar(title = if (task?.origin == "USER") "备忘详情" else "作业详情", onBack = onBack)
        if (task == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("这项内容已移除。", style = MaterialTheme.typography.bodyLarge, color = InkMuted)
            }
            return@Column
        }
        val now = System.currentTimeMillis()
        val (sourceForeground, sourceBackground) = sourceTone(task.origin)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TonePill(
                        text = sourceName(task.origin),
                        foreground = sourceForeground,
                        background = sourceBackground,
                    )
                    Spacer(Modifier.weight(1f))
                    StatusBadge(task.status)
                }
            }
            item {
                Column {
                    if (task.course.isNotBlank() && task.course != "未分类") {
                        Text(task.course, style = MaterialTheme.typography.titleMedium, color = Forest)
                        Spacer(Modifier.height(6.dp))
                    }
                    Text(task.title, style = MaterialTheme.typography.headlineMedium, color = Ink)
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCream),
                    border = BorderStroke(1.dp, Hairline),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = task.dueText(now),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (!task.isClosed() && task.dueAt != null && task.dueAt < now) Brick else Ink,
                        )
                        if (task.platformSubmitted != null) {
                            Text(
                                text = "平台记录：${if (task.platformSubmitted) "已提交" else "未提交"}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (task.platformSubmitted) Forest else Ochre,
                            )
                        }
                    }
                }
            }
            if (task.requirement.isNotBlank()) {
                item {
                    Column {
                        Text(
                            text = if (task.origin == "USER") "备注" else "作业要求",
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(task.requirement, style = MaterialTheme.typography.bodyLarge, color = Ink)
                    }
                }
            }
            item {
                Column {
                    Text("我的状态（可选）", style = MaterialTheme.typography.titleMedium, color = Ink)
                    Spacer(Modifier.height(10.dp))
                    SelectablePillRow(
                        options = TaskStatus.entries.map { it to it.label },
                        selected = task.status,
                        onSelect = onChangeStatus,
                        wrap = true,
                    )
                }
            }
            item {
                Spacer(Modifier.height(2.dp))
                SecondaryAction(
                    text = if (task.origin == "USER") "删除这条备忘" else "移除这项作业",
                    onClick = { showDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (showDelete && task != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            containerColor = SurfaceCream,
            title = { Text(if (task.origin == "USER") "删除这条备忘？" else "移除这项作业？", style = MaterialTheme.typography.titleLarge, color = Ink) },
            text = {
                Text(
                    if (task.origin == "USER") {
                        "删除后无法恢复。"
                    } else {
                        "它不会再出现在列表里。之后平台仍返回这一项时，也不会再自动加回来。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    onDelete()
                }) {
                    Text("确认删除", color = Brick, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDelete = false }) {
                    Text("保留", color = InkMuted)
                }
            },
        )
    }
}

@Composable
fun MemoScreen(
    state: AppState,
    onOpenTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onAddMemo: () -> Unit,
) {
    val memos = state.tasks
        .filter { it.origin == "USER" }
        .sortedWith(
            compareBy<Task> { it.isClosed() }
                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                .thenBy { it.title },
        )
    val now = System.currentTimeMillis()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { AppBrandLine() }
        item {
            SectionHeading(
                title = "备忘",
                subtitle = if (memos.isEmpty()) null else "共 ${memos.size} 条",
            )
        }
        if (memos.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceCream),
                    border = BorderStroke(1.dp, Hairline),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(ForestSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("记", style = MaterialTheme.typography.titleLarge, color = Forest)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("还没有备忘", style = MaterialTheme.typography.titleLarge, color = Ink)
                        Spacer(Modifier.height(16.dp))
                        PrimaryAction(text = "记一条备忘", onClick = onAddMemo, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } else {
            items(memos, key = { it.id }) { memo ->
                AssignmentCard(
                    task = memo,
                    now = now,
                    onOpen = { onOpenTask(memo.id) },
                    onDelete = { onDeleteTask(memo.id) },
                )
            }
        }
    }
}

@Composable
private fun memoFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedContainerColor = SurfaceCream,
    unfocusedContainerColor = SurfaceCream,
    cursorColor = Forest,
    focusedBorderColor = Forest,
    unfocusedBorderColor = Hairline,
    focusedLabelColor = Forest,
    unfocusedLabelColor = InkMuted,
)

@Composable
fun AddMemoScreen(
    onBack: () -> Unit,
    onSave: (title: String, course: String, dueAt: Long?, notes: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var dueAt by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current

    fun openTimePicker(year: Int, month: Int, day: Int) {
        val base = Calendar.getInstance().apply { dueAt?.let { timeInMillis = it } }
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val chosen = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                dueAt = chosen.timeInMillis
            },
            base.get(Calendar.HOUR_OF_DAY),
            base.get(Calendar.MINUTE),
            true,
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        ZGTopBar(title = "新建备忘", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("要做的事") },
                placeholder = { Text("例如：取快递、准备小组汇报") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = memoFieldColors(),
            )
            OutlinedTextField(
                value = course,
                onValueChange = { course = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("分类") },
                placeholder = { Text("课程、生活、社团……") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = memoFieldColors(),
            )
            OutlinedButton(
                onClick = {
                    val base = Calendar.getInstance().apply { dueAt?.let { timeInMillis = it } }
                    DatePickerDialog(
                        context,
                        { _, year, month, day -> openTimePicker(year, month, day) },
                        base.get(Calendar.YEAR),
                        base.get(Calendar.MONTH),
                        base.get(Calendar.DAY_OF_MONTH),
                    ).show()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Hairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (dueAt == null) InkMuted else Ink),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    text = dueAt?.let { "提醒时间 · ${Formats.dueLabel(it)}" } ?: "提醒时间",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (dueAt != null) {
                    Text(
                        text = "清除",
                        style = MaterialTheme.typography.labelLarge,
                        color = Forest,
                        modifier = Modifier
                            .clickable { dueAt = null }
                            .padding(6.dp),
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注") },
                minLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = memoFieldColors(),
            )
            Spacer(Modifier.height(2.dp))
            PrimaryAction(
                text = "保存备忘",
                onClick = { onSave(title.trim(), course.trim(), dueAt, notes.trim()) },
                modifier = Modifier.fillMaxWidth(),
                enabled = title.isNotBlank(),
            )
        }
    }
}
