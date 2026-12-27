package com.zhigeng.app.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zhigeng.app.data.platform.CookieJar
import com.zhigeng.app.data.platform.PlatformRules
import com.zhigeng.app.data.platform.SourcePlatform
import com.zhigeng.app.domain.Formats
import com.zhigeng.app.model.AppState
import com.zhigeng.app.model.PlatformLink

private fun platformTone(platform: SourcePlatform): Pair<Color, Color> = when (platform) {
    SourcePlatform.TRONCLASS -> Forest to ForestSoft
    SourcePlatform.YUKETANG -> Ochre to OchreSoft
    SourcePlatform.PIGAI -> Tidal to TidalSoft
    SourcePlatform.CHAOXING -> Brick to BrickSoft
}

private fun platformGlyph(platform: SourcePlatform): String = when (platform) {
    SourcePlatform.TRONCLASS -> "邮"
    SourcePlatform.YUKETANG -> "雨"
    SourcePlatform.PIGAI -> "批"
    SourcePlatform.CHAOXING -> "通"
}

@Composable
fun PlatformsScreen(
    state: AppState,
    onConnect: (SourcePlatform) -> Unit,
    onDisconnect: (SourcePlatform) -> Unit,
    onSync: (SourcePlatform) -> Unit,
    onSyncAll: () -> Unit,
) {
    var pendingDisconnect by remember { mutableStateOf<SourcePlatform?>(null) }
    val connectedCount = state.platforms.values.count { it.connected }
    val anySyncing = state.platforms.values.any { it.syncing }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { AppBrandLine() }
        item {
            SectionHeading(
                title = "平台",
                subtitle = if (connectedCount > 0) "已连接 $connectedCount 个平台" else null,
                trailing = if (connectedCount > 0) {
                    {
                        TextButton(onClick = onSyncAll, enabled = !anySyncing) {
                            Text(
                                text = if (anySyncing) "同步中…" else "全部同步",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (anySyncing) InkFaint else Forest,
                            )
                        }
                    }
                } else {
                    null
                },
            )
        }
        val orderedPlatforms = SourcePlatform.entries.sortedBy { if (it.available) 0 else 1 }
        items(orderedPlatforms.size, key = { orderedPlatforms[it].code }) { index ->
            val platform = orderedPlatforms[index]
            val link = state.platforms[platform.code] ?: PlatformLink()
            PlatformCard(
                platform = platform,
                link = link,
                onConnect = { onConnect(platform) },
                onDisconnect = { pendingDisconnect = platform },
                onSync = { onSync(platform) },
            )
        }
        item {
            Text(
                text = "登录在官方页面完成，登录状态只加密保存在本机。",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }

    pendingDisconnect?.let { platform ->
        AlertDialog(
            onDismissRequest = { pendingDisconnect = null },
            containerColor = SurfaceCream,
            title = { Text("断开${platform.label}？", style = MaterialTheme.typography.titleLarge, color = Ink) },
            text = {
                Text(
                    "本机已同步的作业会保留，断开后不再同步新作业。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkMuted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDisconnect = null
                    onDisconnect(platform)
                }) {
                    Text("断开", color = Brick, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDisconnect = null }) {
                    Text("保留连接", color = InkMuted)
                }
            },
        )
    }
}

@Composable
private fun PlatformCard(
    platform: SourcePlatform,
    link: PlatformLink,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSync: () -> Unit,
) {
    val (foreground, background) = platformTone(platform)
    val connected = link.connected
    val hasError = link.lastError != null && connected
    val statusText = when {
        !platform.available -> "适配中"
        link.syncing -> "同步中"
        hasError -> "需重连"
        connected -> "已连接"
        else -> "未连接"
    }
    val statusForeground = when {
        hasError -> Brick
        link.syncing -> Ochre
        connected && platform.available -> Forest
        else -> InkMuted
    }
    val statusBackground = when {
        hasError -> BrickSoft
        link.syncing -> OchreSoft
        connected && platform.available -> ForestSoft
        else -> PaperDeep
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceCream),
        border = BorderStroke(1.dp, Hairline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(background),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = platformGlyph(platform),
                        style = MaterialTheme.typography.titleLarge,
                        color = foreground,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = platform.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = Ink,
                    )
                }
                Spacer(Modifier.width(8.dp))
                TonePill(text = statusText, foreground = statusForeground, background = statusBackground)
            }
            if (hasError) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = link.lastError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brick,
                )
            } else if (connected && platform.available && link.lastSyncAt != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "上次同步 ${Formats.compactLabel(link.lastSyncAt)} · ${link.lastCount} 项",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (!platform.available) {
                PrimaryAction(text = "适配中", onClick = {}, modifier = Modifier.fillMaxWidth(), enabled = false)
            } else if (connected) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryAction(
                        text = if (link.syncing) "同步中…" else "同步",
                        onClick = onSync,
                        modifier = Modifier.weight(1f),
                        enabled = !link.syncing,
                    )
                    SecondaryAction(
                        text = "断开",
                        onClick = onDisconnect,
                        modifier = Modifier.weight(1f),
                        enabled = !link.syncing,
                    )
                }
            } else {
                PrimaryAction(text = "连接", onClick = onConnect, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlatformLoginScreen(
    platform: SourcePlatform,
    onBack: () -> Unit,
    onCaptured: (String) -> Unit,
) {
    val webViewHolder = remember { arrayOfNulls<WebView>(1) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        ZGTopBar(title = "连接${platform.label}", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = "在下面的官方页面完成登录，再回到这里确认。",
                style = MaterialTheme.typography.bodyMedium,
                color = InkMuted,
            )
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, Hairline),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        if (platform == SourcePlatform.CHAOXING) {
                            settings.userAgentString = CHAOXING_WEB_UA
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl(platform.loginUrl)
                        webViewHolder[0] = this
                    }
                },
                update = { webViewHolder[0] = it },
            )
        }
        Surface(
            color = SurfaceCream,
            border = BorderStroke(1.dp, Hairline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp),
            ) {
                error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Brick,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                PrimaryAction(
                    text = "我已登录，连接",
                    onClick = {
                        val webView = webViewHolder[0]
                        if (webView == null) {
                            error = "登录页还没有准备好，请稍等。"
                        } else {
                            val manager = CookieManager.getInstance()
                            if (platform == SourcePlatform.CHAOXING) {
                                // 学习通跨登录域、数据域和 H5 域，不能只取一个 route。
                                // 后查询到的同名 Cookie 覆盖前面的；完整整串交给同步时的课程接口验真。
                                val candidates = listOf(
                                    platform.cookieProbeUrl,
                                    platform.loginUrl,
                                    webView.url.orEmpty(),
                                ).filter { it.isNotBlank() }.distinct()
                                val merged = PlatformRules.mergeCookieHeaders(
                                    candidates.map { manager.getCookie(it).orEmpty() },
                                )
                                if (merged.isBlank()) {
                                    error = "还没有检测到学习通的登录状态，请先在页面上完成登录。"
                                } else {
                                    error = null
                                    onCaptured(merged)
                                }
                            } else {
                                val candidates = listOf(platform.cookieProbeUrl, webView.url.orEmpty())
                                    .filter { it.isNotBlank() }
                                var token: String? = null
                                for (url in candidates) {
                                    val raw = manager.getCookie(url).orEmpty()
                                    token = CookieJar(raw).value(platform.cookieName)
                                    if (!token.isNullOrBlank()) break
                                }
                                if (token.isNullOrBlank()) {
                                    error = "还没有检测到${platform.label}的登录状态，请先在页面上完成登录。"
                                } else {
                                    error = null
                                    onCaptured("${platform.cookieName}=$token")
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private const val CHAOXING_WEB_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
