package com.zhigeng.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zhigeng.app.ui.AddMemoScreen
import com.zhigeng.app.ui.AssignmentDetailScreen
import com.zhigeng.app.ui.AssignmentsScreen
import com.zhigeng.app.ui.Forest
import com.zhigeng.app.ui.ForestSoft
import com.zhigeng.app.ui.Ink
import com.zhigeng.app.ui.InkMuted
import com.zhigeng.app.ui.MemoScreen
import com.zhigeng.app.ui.OchreSoft
import com.zhigeng.app.ui.Paper
import com.zhigeng.app.ui.PlatformLoginScreen
import com.zhigeng.app.ui.PlatformsScreen
import com.zhigeng.app.ui.PureWhite
import com.zhigeng.app.ui.SurfaceCream
import com.zhigeng.app.ui.ZhiGengTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ZhiGengTheme {
                ZhiGengApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZhiGengApp(viewModel: ZhiGengViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val screen = viewModel.screen
    val showTabs = screen == Screen.Home || screen == Screen.Platforms || screen == Screen.Memo
    val showMemoFab = screen == Screen.Memo

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = message.actionLabel,
                duration = if (message.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                message.undoTaskId?.let(viewModel::undoLastConfirm)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshOnLaunch()
    }

    // 只有作业首页把系统返回交给桌面；平台/备忘根标签先回作业首页，
    // 登录、详情和新建页则逐级退回进入它的页面。
    BackHandler(enabled = viewModel.canGoBack) {
        viewModel.back()
    }

    Scaffold(
        containerColor = Paper,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Ink,
                    contentColor = SurfaceCream,
                    actionColor = OchreSoft,
                )
            }
        },
        floatingActionButton = {
            if (showMemoFab) {
                ExtendedFloatingActionButton(
                    onClick = { viewModel.openAddTask() },
                    containerColor = Forest,
                    contentColor = PureWhite,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("新建备忘", style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
        bottomBar = {
            if (showTabs) {
                NavigationBar(
                    containerColor = SurfaceCream,
                    tonalElevation = 0.dp,
                ) {
                    NavigationBarItem(
                        selected = screen == Screen.Home,
                        onClick = { viewModel.selectTab(Screen.Home) },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text("作业") },
                        colors = navigationItemColors(),
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Platforms,
                        onClick = { viewModel.selectTab(Screen.Platforms) },
                        icon = { Icon(Icons.Default.List, contentDescription = null) },
                        label = { Text("平台") },
                        colors = navigationItemColors(),
                    )
                    NavigationBarItem(
                        selected = screen == Screen.Memo,
                        onClick = { viewModel.selectTab(Screen.Memo) },
                        icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        label = { Text("备忘") },
                        colors = navigationItemColors(),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Paper)
                .padding(innerPadding),
        ) {
            when (val current = screen) {
                Screen.Home -> AssignmentsScreen(
                    state = state,
                    onOpenTask = viewModel::openTask,
                    onDeleteTask = viewModel::deleteTask,
                    onOpenPlatforms = { viewModel.selectTab(Screen.Platforms) },
                    onOpenMemo = { viewModel.selectTab(Screen.Memo) },
                    onRefresh = { viewModel.syncAllConnected(announce = true) },
                )
                Screen.Platforms -> PlatformsScreen(
                    state = state,
                    onConnect = viewModel::openPlatformLogin,
                    onDisconnect = viewModel::disconnectPlatform,
                    onSync = viewModel::syncPlatform,
                    onSyncAll = { viewModel.syncAllConnected(announce = true) },
                )
                Screen.Memo -> MemoScreen(
                    state = state,
                    onOpenTask = viewModel::openTask,
                    onDeleteTask = viewModel::deleteTask,
                )
                is Screen.PlatformLogin -> PlatformLoginScreen(
                    platform = current.platform,
                    onBack = { viewModel.back() },
                    onCaptured = { cookie -> viewModel.connectPlatform(current.platform, cookie) },
                )
                is Screen.AddTask -> AddMemoScreen(
                    onBack = { viewModel.back() },
                    onSave = { title, course, dueAt, notes ->
                        viewModel.createTask(title, course, dueAt, notes)
                    },
                )
                is Screen.TaskDetail -> AssignmentDetailScreen(
                    state = state,
                    taskId = current.taskId,
                    onBack = { viewModel.back() },
                    onChangeStatus = { status -> viewModel.changeStatus(current.taskId, status) },
                    onDelete = { viewModel.deleteTask(current.taskId) },
                )
                else -> AssignmentsScreen(
                    state = state,
                    onOpenTask = viewModel::openTask,
                    onDeleteTask = viewModel::deleteTask,
                    onOpenPlatforms = { viewModel.selectTab(Screen.Platforms) },
                    onOpenMemo = { viewModel.selectTab(Screen.Memo) },
                    onRefresh = { viewModel.syncAllConnected(announce = true) },
                )
            }
        }
    }
}

@Composable
private fun navigationItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = Forest,
    selectedTextColor = Forest,
    indicatorColor = ForestSoft,
    unselectedIconColor = InkMuted,
    unselectedTextColor = InkMuted,
)
