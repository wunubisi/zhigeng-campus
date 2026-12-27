package com.zhigeng.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.domain.ParsedChange
import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus
import java.util.Calendar

@Composable
private fun zhiGengFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedContainerColor = SurfaceCream,
    unfocusedContainerColor = SurfaceCream,
    disabledContainerColor = SurfaceCream,
    cursorColor = Forest,
    focusedBorderColor = Forest,
    unfocusedBorderColor = Hairline,
    errorBorderColor = Brick,
    focusedLabelColor = Forest,
    unfocusedLabelColor = InkMuted,
    focusedPlaceholderColor = InkFaint,
    unfocusedPlaceholderColor = InkFaint,
    focusedSupportingTextColor = InkMuted,
    unfocusedSupportingTextColor = InkMuted,
    errorSupportingTextColor = Brick,
)

@Composable
fun AddTaskScreen(
    onBack: () -> Unit,
    onSave: (title: String, course: String, dueAt: Long?, requirement: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var course by rememberSaveable { mutableStateOf("") }
    var dueAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var requirement by rememberSaveable { mutableStateOf("") }
    var attemptedSave by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().imePadding()) {
        ZGTopBar("新建任务", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            Text(
                "先记下你此刻知道的状态。",
                style = MaterialTheme.typography.headlineMedium,
                color = Ink,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "不知道截止时间就让它是“待定”。以后收到通知，先核对原文，再决定要不要改。",
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("任务名称 *") },
                placeholder = { Text("例如：实验四 · 数据分析报告") },
                singleLine = true,
                isError = attemptedSave && title.isBlank(),
                supportingText = if (attemptedSave && title.isBlank()) {
                    { Text("给任务起个名字，收件箱里才认得出它。") }
                } else null,
                shape = RoundedCornerShape(16.dp),
                colors = zhiGengFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = course,
                onValueChange = { course = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("课程（可选）") },
                placeholder = { Text("例如：数据结构") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = zhiGengFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(16.dp))
            Text("当前截止时间", style = MaterialTheme.typography.titleSmall, color = Ink)
            Spacer(Modifier.height(7.dp))
            Surface(
                onClick = {
                    pickDateTime(context, initialMillis = dueAt) { dueAt = it }
                },
                shape = RoundedCornerShape(16.dp),
                color = SurfaceCream,
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.DateRange,
                        contentDescription = null,
                        tint = if (dueAt == null) Ochre else Forest,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = dueAt?.let { Formats.dueLabel(it) } ?: "截止时间待定",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (dueAt == null) Ochre else Ink,
                        )
                        Text(
                            text = if (dueAt == null) "不确定也没关系，先如实记为待定" else "点这里可以更改日期或时间",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted,
                        )
                    }
                    Text(
                        if (dueAt == null) "设置" else "更改",
                        style = MaterialTheme.typography.labelLarge,
                        color = Forest,
                    )
                }
            }
            if (dueAt != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        onClick = { dueAt = null },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            "改为待定",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = requirement,
                onValueChange = { requirement = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("提交要求（可选）") },
                placeholder = { Text("例如：提交 PDF，包含数据来源和小组分工") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                colors = zhiGengFieldColors(),
            )
            Spacer(Modifier.height(20.dp))
            PrimaryAction(
                text = "记下当前状态",
                onClick = {
                    attemptedSave = true
                    if (title.isNotBlank()) {
                        onSave(title.trim(), course.trim(), dueAt, requirement.trim())
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "这里只创建任务，不会伪造平台提交记录。之后收到改期、取消或要求变化，都能从任务详情里贴原文。",
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

private fun pickDateTime(context: Context, initialMillis: Long?, onPicked: (Long) -> Unit) {
    val calendar = Calendar.getInstance().apply {
        if (initialMillis != null) timeInMillis = initialMillis
    }
    val dateDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val minute = calendar.get(Calendar.MINUTE)
            TimePickerDialog(
                context,
                { _, pickedHour, pickedMinute ->
                    val chosen = Calendar.getInstance().apply {
                        set(Calendar.YEAR, year)
                        set(Calendar.MONTH, month)
                        set(Calendar.DAY_OF_MONTH, dayOfMonth)
                        set(Calendar.HOUR_OF_DAY, pickedHour)
                        set(Calendar.MINUTE, pickedMinute)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onPicked(chosen.timeInMillis)
                },
                hour,
                minute,
                true,
            ).show()
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH),
    )
    dateDialog.show()
}

@Composable
fun AddNoticeScreen(
    state: com.zhigeng.app.model.AppState,
    taskId: String,
    onBack: () -> Unit,
    onPreview: (String) -> ParsedChange?,
    onSubmit: (sourceLabel: String, body: String) -> Unit,
) {
    val task = state.tasks.firstOrNull { it.id == taskId }
    var sourceLabel by rememberSaveable { mutableStateOf("班级群") }
    var body by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<ParsedChange?>(null) }
    var previewedBody by remember { mutableStateOf<String?>(null) }
    var blankHint by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        ZGTopBar("贴一条新通知", onBack)
        if (task == null) {
            EmptyNote(
                title = "找不到要对照的任务",
                body = "返回首页重新进入任务详情后再试。",
                modifier = Modifier.padding(20.dp),
            )
            return@Column
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 28.dp),
        ) {
            Text(
                "请贴原文，不贴总结。",
                style = MaterialTheme.typography.headlineMedium,
                color = Ink,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "知更会标出它读到的那句话。先把说法放进待确认收件箱，改不改任务仍由你决定。",
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
            Spacer(Modifier.height(18.dp))

            Surface(
                color = SurfaceCream,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 13.dp)) {
                    Text("要对照的任务", style = MaterialTheme.typography.labelSmall, color = InkFaint)
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Ink,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(task.status)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${task.course} · 当前截止 ${Formats.dueLabel(task.dueAt)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("这条消息从哪里来？", style = MaterialTheme.typography.titleSmall, color = Ink)
            Spacer(Modifier.height(8.dp))
            SelectablePillRow(
                options = listOf("班级群", "学习通", "雨课堂", "课程邮箱", "手动粘贴").map { it to it },
                selected = sourceLabel,
                onSelect = { sourceLabel = it },
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = body,
                onValueChange = {
                    body = it
                    blankHint = false
                    // 原文改了，旧预览就不再可信，必须重新解析。
                    if (previewedBody != null && previewedBody != body) {
                        preview = null
                        previewedBody = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("通知原文") },
                placeholder = {
                    Text("粘贴完整句子。例如：\n各位同学，因实验安排调整，原定12月30日23:59截止的实验四报告，顺延至12月31日18:00前提交。")
                },
                minLines = 7,
                maxLines = 12,
                shape = RoundedCornerShape(16.dp),
                colors = zhiGengFieldColors(),
                isError = blankHint,
                supportingText = if (blankHint) {
                    { Text("请先把通知原文粘贴进来。") }
                } else {
                    { Text("请保留“原定…改为…”“取消”等关键说法，上下文越完整，依据越清楚。") }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryAction(
                    text = "先解析原文",
                    onClick = {
                        val clean = body.trim()
                        if (clean.isEmpty()) {
                            blankHint = true
                            preview = null
                            previewedBody = null
                        } else {
                            preview = onPreview(clean)
                            previewedBody = clean
                            blankHint = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryAction(
                    text = "放进待确认",
                    onClick = { onSubmit(sourceLabel, body) },
                    enabled = body.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(15.dp))
            when {
                previewedBody == null -> {
                    InlineNotice("还没解析也没关系：直接放进收件箱时也会先判断。若没有明确变化，知更不会硬凑一条提案。")
                }
                preview != null -> {
                    NoticePreviewCard(preview = preview!!, sourceLabel = sourceLabel)
                }
                else -> {
                    InlineNotice(
                        "这段原文里暂时没读到明确的改期、取消或提交要求变化。可以补全上下文再试；0.1 不会靠猜测替你生成变化。",
                        warn = true,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "当前识别范围：明确改期、截止时间待定、整项取消、提交要求变化。系统邮件措辞、图片和语音暂不支持。",
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun NoticePreviewCard(preview: ParsedChange, sourceLabel: String) {
    Surface(
        color = ForestSoft.copy(alpha = 0.68f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, Forest.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonePill("识别到 · ${preview.kind.label}", Forest, Color.White.copy(alpha = 0.72f), Modifier)
                Spacer(Modifier.weight(1f))
                Text("仅预览", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
            Spacer(Modifier.height(10.dp))
            Text(preview.newLabel, style = MaterialTheme.typography.titleMedium, color = Ink)
            Spacer(Modifier.height(10.dp))
            Surface(color = SurfaceCream.copy(alpha = 0.88f), shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        "它读到的原句 · $sourceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "“${preview.evidenceQuote}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "这只是解析预览，还没有修改任务。放进收件箱后仍需你点“确认采用”。",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted,
            )
        }
    }
}
