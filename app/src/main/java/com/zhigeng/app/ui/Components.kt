package com.zhigeng.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhigeng.app.R
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AuditEvent
import com.zhigeng.app.model.ChangeKind
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.model.Task
import com.zhigeng.app.model.TaskStatus

/** 一枚栖在枝头的知更鸟：与启动图标共用同一套矢量，页内与桌面一眼认得。 */
@Composable
fun ZhiGengMark(size: Dp = 42.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(ForestDeep),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "知更鸟标识",
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    scaleX = 1.16f
                    scaleY = 1.16f
                },
        )
    }
}

@Composable
fun BrandHeader(demoMode: Boolean, onAbout: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZhiGengMark(40.dp)
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("知更", style = MaterialTheme.typography.titleLarge, color = Ink)
            Text(
                "变化有据，状态有数",
                style = MaterialTheme.typography.labelMedium,
                color = InkMuted,
            )
        }
        if (demoMode) {
            TonePill("演示数据", Ochre, OchreSoft)
            Spacer(Modifier.width(2.dp))
        }
        IconButton(onClick = onAbout) {
            Icon(Icons.Default.Info, contentDescription = "关于知更和演示数据", tint = InkMuted)
        }
    }
}

@Composable
fun ZGTopBar(title: String, onBack: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "返回", tint = Ink)
            }
            Spacer(Modifier.width(2.dp))
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TonePill(text: String, foreground: Color, background: Color, modifier: Modifier = Modifier) {
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(50)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun StatusBadge(status: TaskStatus) {
    val (fg, bg) = when (status) {
        TaskStatus.NOT_STARTED -> InkMuted to PaperDeep
        TaskStatus.IN_PROGRESS -> Forest to ForestSoft
        TaskStatus.SUBMITTED_PENDING -> Ochre to OchreSoft
        TaskStatus.DONE -> Tidal to TidalSoft
        TaskStatus.CANCELLED -> Brick to BrickSoft
    }
    TonePill(status.label, fg, bg)
}

@Composable
fun ProposalStatusBadge(status: ProposalStatus) {
    val (label, fg, bg) = when (status) {
        ProposalStatus.PENDING -> Triple("待确认", Ochre, OchreSoft)
        ProposalStatus.CONFIRMED -> Triple("已采用", Forest, ForestSoft)
        ProposalStatus.REJECTED -> Triple("未采用", InkMuted, PaperDeep)
        ProposalStatus.SUPERSEDED -> Triple("被另一说法覆盖", InkMuted, PaperDeep)
    }
    TonePill(label, fg, bg)
}

@Composable
fun SectionHeading(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Ink)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun <T> SelectablePillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    wrap: Boolean = false,
) {
    if (wrap) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (value, label) ->
                        SelectablePill(value, label, value == selected, onSelect)
                    }
                }
            }
        }
    } else {
        Row(
            modifier = modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                SelectablePill(value, label, value == selected, onSelect)
            }
        }
    }
}

@Composable
private fun <T> SelectablePill(value: T, label: String, selected: Boolean, onSelect: (T) -> Unit) {
    Surface(
        selected = selected,
        onClick = { onSelect(value) },
        shape = RoundedCornerShape(50),
        color = if (selected) Forest else SurfaceCream,
        contentColor = if (selected) PureWhite else InkMuted,
        border = if (selected) null else BorderStroke(1.dp, Hairline),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun PrimaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Forest,
            contentColor = PureWhite,
            disabledContainerColor = PaperDeep,
            disabledContentColor = InkFaint,
        ),
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (enabled) Hairline else Hairline.copy(alpha = 0.55f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
        contentPadding = ButtonDefaults.ContentPadding,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun TaskCard(
    task: Task,
    pendingCount: Int,
    conflictCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = task.course,
                    style = MaterialTheme.typography.labelMedium,
                    color = Forest,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusBadge(task.status)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = Ink,
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.DateRange,
                    contentDescription = null,
                    tint = if (task.dueAt == null) Ochre else InkMuted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (task.status == TaskStatus.CANCELLED) "原截止：${Formats.dueLabel(task.dueAt)}"
                    else "截止：${Formats.dueLabel(task.dueAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (task.dueAt == null) Ochre else InkMuted,
                )
            }
            if (pendingCount > 0) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (conflictCount > 0) {
                        TonePill("$conflictCount 条说法冲突", Brick, BrickSoft)
                    } else {
                        TonePill("$pendingCount 条变化待确认", Ochre, OchreSoft)
                    }
                    Text(
                        "先看原文 →",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (conflictCount > 0) Brick else Ochre,
                    )
                }
            }
        }
    }
}

/**
 * 一张提案卡就是一次完整的小型对账：原记录是什么、通知说什么、原句在哪、最后由谁决定。
 * 按钮只在 PENDING 时出现。冲突的提示只提示，不替用户挑选“更可信”的来源。
 */
@Composable
fun ProposalCard(
    proposal: ChangeProposal,
    task: Task,
    isConflicting: Boolean,
    conflictCount: Int,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
    emphasizeTask: Boolean = true,
) {
    val pending = proposal.status == ProposalStatus.PENDING
    val borderColor = when {
        pending && isConflicting -> Brick.copy(alpha = 0.5f)
        else -> Hairline
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (pending && isConflicting) Color(0xFFFCF5E7) else SurfaceCream,
        ),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TonePill(proposal.kind.label, kindColor(proposal.kind).first, kindColor(proposal.kind).second)
                Spacer(Modifier.weight(1f))
                if (pending) {
                    TonePill("待你确认", Ochre, OchreSoft)
                } else {
                    ProposalStatusBadge(proposal.status)
                }
            }
            if (emphasizeTask) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = task.course,
                    style = MaterialTheme.typography.labelMedium,
                    color = Forest,
                )
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink,
                )
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                color = Paper,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("当前记录", style = MaterialTheme.typography.labelSmall, color = InkFaint)
                        Spacer(Modifier.height(3.dp))
                        Text(proposal.oldLabel, style = MaterialTheme.typography.bodyMedium, color = InkMuted)
                    }
                    Text(
                        "→",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (proposal.kind == ChangeKind.CANCELLED) Brick else Ochre,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text("通知提议", style = MaterialTheme.typography.labelSmall, color = InkFaint)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            proposal.newLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (proposal.kind == ChangeKind.CANCELLED) Brick else ForestDeep,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(11.dp))
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(
                        "依据原文 · ${proposal.sourceLabel} · ${Formats.historyLabel(proposal.receivedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkMuted,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "“${proposal.evidenceQuote}”",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                    )
                }
            }
            if (pending && isConflicting) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = null,
                        tint = Brick,
                        modifier = Modifier.size(17.dp).padding(top = 1.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        "同一字段还有 ${(conflictCount - 1).coerceAtLeast(1)} 条不同说法也在待确认。先看两边原文；采用一条后，其它说法会标为被覆盖并留档，不会被悄悄删除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Brick,
                    )
                }
            }
            if (pending) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryAction("不采用", onReject, Modifier.weight(1f))
                    PrimaryAction("确认采用", onConfirm, Modifier.weight(1f))
                }
            }
        }
    }
}

private fun kindColor(kind: ChangeKind): Pair<Color, Color> = when (kind) {
    ChangeKind.DEADLINE_CHANGED -> Ochre to OchreSoft
    ChangeKind.DEADLINE_TBD -> Ochre to OchreSoft
    ChangeKind.CANCELLED -> Brick to BrickSoft
    ChangeKind.REQUIREMENT_CHANGED -> Tidal to TidalSoft
}

@Composable
fun EventCard(event: AuditEvent, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(22.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            event.undone -> InkFaint
                            event.title.startsWith("确认变更") || event.title.startsWith("撤回确认") -> Forest
                            event.title.startsWith("不采用") -> Ochre
                            else -> InkFaint
                        },
                    ),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Formats.compactLabel(event.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = InkFaint,
                )
                if (event.undone) {
                    Spacer(Modifier.width(8.dp))
                    TonePill("已撤回", InkMuted, PaperDeep)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(event.title, style = MaterialTheme.typography.titleSmall, color = Ink)
            if (event.detail.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(event.detail, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
    }
}

@Composable
fun EmptyNote(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceCream)
            .padding(horizontal = 22.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(ForestSoft),
            contentAlignment = Alignment.Center,
        ) {
            Text("✓", style = MaterialTheme.typography.titleLarge, color = Forest)
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
        Spacer(Modifier.height(5.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            action()
        }
    }
}

@Composable
fun EvidenceMini(quote: String, sourceLabel: String) {
    Surface(
        color = Paper,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("原文依据 · $sourceLabel", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Spacer(Modifier.height(4.dp))
            Text(
                "“$quote”",
                style = MaterialTheme.typography.bodyMedium,
                color = Ink,
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
            )
        }
    }
}

@Composable
fun InlineNotice(text: String, modifier: Modifier = Modifier, warn: Boolean = false) {
    val fg = if (warn) Brick else InkMuted
    val bg = if (warn) BrickSoft.copy(alpha = 0.65f) else PaperDeep.copy(alpha = 0.65f)
    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(13.dp), modifier = modifier.fillMaxWidth()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
        )
    }
}

/** 给正文文字以舒适的最大行宽，窄屏上也不产生过长的单行。 */
@Composable
fun ReadableLine(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = modifier.widthIn(max = 310.dp),
    )
}
