package com.zhigeng.app

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zhigeng.app.model.ProposalStatus
import com.zhigeng.app.ui.AddNoticeScreen
import com.zhigeng.app.ui.AddTaskScreen
import com.zhigeng.app.ui.HistoryScreen
import com.zhigeng.app.ui.HomeScreen
import com.zhigeng.app.ui.InboxScreen
import com.zhigeng.app.ui.Paper
import com.zhigeng.app.ui.TaskDetailScreen
import com.zhigeng.app.ui.ZhiGengTheme
import java.util.Locale
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val vm: ZhiGengViewModel by viewModels { ZhiGengViewModel.factory(application) }

    override fun attachBaseContext(newBase: Context) {
        // 全手写中文界面，系统日期选择器也统一用简体中文，避免出现英文月份和按钮。
        Locale.setDefault(Locale.SIMPLIFIED_CHINESE)
        val configuration = Configuration(newBase.resources.configuration)
        configuration.setLocale(Locale.SIMPLIFIED_CHINESE)
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            ZhiGengTheme {
                ZhiGengApp(vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZhiGengApp(vm: ZhiGengViewModel) {
    val state by vm.state.collectAsState()
    val screen = vm.screen
    val snackbarHostState = remember { SnackbarHostState() }
    var showAbout by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val pendingCount = state.proposals.count { it.status == ProposalStatus.PENDING }

    LaunchedEffect(vm) {
        // 新操作立即顶掉上一条提示，不让“刚才那一步”的提示挡住现在这一步。
        vm.messages.collectLatest { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = message.actionLabel,
                withDismissAction = message.actionLabel == null,
                duration = if (message.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && message.undoTaskId != null) {
                vm.undoLastConfirm(message.undoTaskId)
            }
        }
    }

    BackHandler(enabled = vm.canGoBack) { vm.back() }

    val rootTab = screen is Screen.Home || screen is Screen.Inbox || screen is Screen.History

    Scaffold(
        containerColor = Paper,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (rootTab) {
                ZhiGengBottomBar(
                    screen = screen,
                    pendingCount = pendingCount,
                    onSelectTab = vm::selectTab,
                )
            }
        },
        floatingActionButton = {
            if (screen is Screen.Home) {
                ExtendedFloatingActionButton(
                    onClick = vm::openAddTask,
                    containerColor = com.zhigeng.app.ui.Forest,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(18.dp),
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("新建任务", style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Paper),
        ) {
            when (screen) {
                is Screen.Home -> HomeScreen(
                    state = state,
                    onAbout = { showAbout = true },
                    onOpenInbox = vm::openInbox,
                    onOpenTask = vm::openTask,
                )
                is Screen.Inbox -> InboxScreen(
                    state = state,
                    onConfirm = vm::confirmProposal,
                    onReject = vm::rejectProposal,
                    onOpenHistory = { vm.selectTab(Screen.History) },
                )
                is Screen.History -> HistoryScreen(state = state)
                is Screen.TaskDetail -> TaskDetailScreen(
                    state = state,
                    taskId = screen.taskId,
                    onBack = { vm.back() },
                    onConfirm = vm::confirmProposal,
                    onReject = vm::rejectProposal,
                    onChangeStatus = { status -> vm.changeStatus(screen.taskId, status) },
                    onAddNotice = { vm.openAddNotice(screen.taskId) },
                )
                is Screen.AddTask -> AddTaskScreen(
                    onBack = { vm.back() },
                    onSave = { title, course, dueAt, requirement ->
                        vm.createTask(title, course, dueAt, requirement)
                    },
                )
                is Screen.AddNotice -> AddNoticeScreen(
                    state = state,
                    taskId = screen.taskId,
                    onBack = { vm.back() },
                    onPreview = vm::previewNotice,
                    onSubmit = { source, body -> vm.submitNotice(screen.taskId, source, body) },
                )
            }
        }
    }

    if (showAbout) {
        AboutDialog(
            onDismiss = { showAbout = false },
            onAskReset = {
                showAbout = false
                confirmReset = true
            },
            onAskClear = {
                showAbout = false
                confirmClear = true
            },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "恢复演示数据？",
            body = "会覆盖当前所有任务、通知原文、提案和记录，换回 6 项演示任务和 4 条待确认说法。此操作不可撤销。",
            confirmText = "恢复演示",
            onConfirm = {
                confirmReset = false
                vm.resetDemo()
            },
            onDismiss = { confirmReset = false },
            danger = true,
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "清空本地数据？",
            body = "会删除这台设备上的全部任务、通知原文、提案和记录，且无法恢复。知更 0.1 没有云备份。",
            confirmText = "清空数据",
            onConfirm = {
                confirmClear = false
                vm.clearAll()
            },
            onDismiss = { confirmClear = false },
            danger = true,
        )
    }
}

@Composable
private fun ZhiGengBottomBar(screen: Screen, pendingCount: Int, onSelectTab: (Screen) -> Unit) {
    Column {
        HorizontalDivider(color = com.zhigeng.app.ui.Hairline, thickness = 0.7.dp)
        NavigationBar(
            containerColor = com.zhigeng.app.ui.SurfaceCream,
            tonalElevation = 0.dp,
        ) {
            val itemColors = NavigationBarItemDefaults.colors(
                selectedIconColor = com.zhigeng.app.ui.Forest,
                selectedTextColor = com.zhigeng.app.ui.Forest,
                indicatorColor = com.zhigeng.app.ui.ForestSoft,
                unselectedIconColor = com.zhigeng.app.ui.InkMuted,
                unselectedTextColor = com.zhigeng.app.ui.InkMuted,
            )
            NavigationBarItem(
                selected = screen is Screen.Home,
                onClick = { onSelectTab(Screen.Home) },
                icon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(24.dp)) },
                label = { Text("任务", style = MaterialTheme.typography.labelMedium) },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = screen is Screen.Inbox,
                onClick = { onSelectTab(Screen.Inbox) },
                icon = {
                    TabIconWithCount(
                        icon = Icons.Default.Notifications,
                        count = pendingCount,
                        contentDescription = if (pendingCount > 0) "待确认，$pendingCount 条" else "待确认",
                    )
                },
                label = { Text("待确认", style = MaterialTheme.typography.labelMedium) },
                colors = itemColors,
            )
            NavigationBarItem(
                selected = screen is Screen.History,
                onClick = { onSelectTab(Screen.History) },
                icon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(24.dp)) },
                label = { Text("记录", style = MaterialTheme.typography.labelMedium) },
                colors = itemColors,
            )
        }
    }
}

@Composable
private fun TabIconWithCount(icon: ImageVector, count: Int, contentDescription: String) {
    Box {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(24.dp))
        if (count > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 10.dp, y = (-6).dp)
                    .clip(CircleShape)
                    .background(com.zhigeng.app.ui.Ochre)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (count > 99) "99+" else count.toString(),
                    color = Color.White,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun AboutDialog(
    onDismiss: () -> Unit,
    onAskReset: () -> Unit,
    onAskClear: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = com.zhigeng.app.ui.SurfaceCream,
        title = { Text("关于知更 0.1", style = MaterialTheme.typography.headlineSmall, color = com.zhigeng.app.ui.Ink) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.zhigeng.app.ui.ZhiGengMark(34.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "变化有据，状态有数。",
                        style = MaterialTheme.typography.titleMedium,
                        color = com.zhigeng.app.ui.Forest,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "知更先接住“收到一条新说法”的瞬间：保留原文，和你的当前记录对照，再由你确认改不改。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = com.zhigeng.app.ui.InkMuted,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "· 通知只提出变化，确认才写入当前值。\n· 同一字段有冲突时，不替你排来源可信度。\n· 已交待确认只是自述，核对回执后再算完成。\n· 这是离线演示版：不联网、不读系统通知；数据只在本机，卸载或清空即丢失。",
                    style = MaterialTheme.typography.bodySmall,
                    color = com.zhigeng.app.ui.Ink,
                )
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(onClick = onAskReset) {
                        Text("恢复演示数据", color = com.zhigeng.app.ui.Forest, style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = onAskClear) {
                        Text("清空本地数据", color = com.zhigeng.app.ui.Brick, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("知道了", color = com.zhigeng.app.ui.Forest, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = com.zhigeng.app.ui.SurfaceCream,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = com.zhigeng.app.ui.Ink) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = com.zhigeng.app.ui.InkMuted) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmText,
                    color = if (danger) com.zhigeng.app.ui.Brick else com.zhigeng.app.ui.Forest,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = com.zhigeng.app.ui.InkMuted)
            }
        },
    )
}
