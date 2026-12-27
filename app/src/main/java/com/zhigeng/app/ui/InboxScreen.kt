package com.zhigeng.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zhigeng.app.domain.ChangeRules
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.ChangeProposal
import com.zhigeng.app.model.ProposalStatus

@Composable
fun InboxScreen(
    state: AppState,
    onConfirm: (String) -> Unit,
    onReject: (String) -> Unit,
    onOpenHistory: () -> Unit,
) {
    val pending = state.proposals.filter { it.status == ProposalStatus.PENDING }
    val conflictIds = ChangeRules.conflictIds(state.proposals)
    val tasksById = state.tasks.associateBy { it.id }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible: List<ChangeProposal> = (if (showAll) state.proposals else pending)
        .filter { it.taskId in tasksById }
        .sortedWith(
            compareBy<ChangeProposal> { it.status != ProposalStatus.PENDING }
                .thenBy { it.id !in conflictIds }
                .thenByDescending { it.createdAt },
        )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(top = 12.dp, bottom = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("确认收件箱", style = MaterialTheme.typography.headlineLarge, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "通知只是提议，不是命令。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkMuted,
                        )
                    }
                    TonePill("${pending.size} 条待确认", Ochre, OchreSoft)
                }
                Spacer(Modifier.height(14.dp))
                InlineNotice("只有你点“确认采用”，当前任务才会变化。不采用、被另一说法覆盖的提案也会留痕，原文不会丢。")
            }
        }
        item(key = "filters") {
            SelectablePillRow(
                options = listOf(
                    false to "只看待确认 ${pending.size}",
                    true to "全部 ${state.proposals.size}",
                ),
                selected = showAll,
                onSelect = { showAll = it },
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (visible.isEmpty()) {
            item(key = "empty") {
                EmptyNote(
                    title = if (pending.isEmpty()) "收件箱清空了" else "这个筛选下没有提案",
                    body = if (pending.isEmpty()) {
                        "没有等你决定的变化。已采用、不采用或被覆盖的说法都在“记录”里留档。"
                    } else {
                        "切到“只看待确认”查看还悬着的说法。"
                    },
                    action = if (pending.isEmpty()) {
                        { SecondaryAction("查看变更记录", onOpenHistory) }
                    } else null,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        } else {
            items(visible, key = { it.id }) { proposal ->
                val task = tasksById[proposal.taskId] ?: return@items
                val sameFieldPending = pending.filter {
                    it.taskId == proposal.taskId && it.kind.field == proposal.kind.field
                }
                val isConflict = sameFieldPending.size > 1
                ProposalCard(
                    proposal = proposal,
                    task = task,
                    isConflicting = isConflict,
                    conflictCount = sameFieldPending.size,
                    onConfirm = { onConfirm(proposal.id) },
                    onReject = { onReject(proposal.id) },
                )
            }
        }
        item(key = "footnote") {
            Text(
                "同一字段出现多种说法时，知更不会替来源排“可信度”，也不会自动合并。先看原文，再选择。",
                style = MaterialTheme.typography.labelSmall,
                color = InkFaint,
                modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
            )
        }
    }
}
