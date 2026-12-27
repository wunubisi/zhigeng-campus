package com.zhigeng.app.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.zhigeng.app.data.platform.PlatformBrowserProfiles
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
    var webError by remember(platform) { mutableStateOf<String?>(null) }
    var chaoxingQrMode by remember(platform) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Paper),
    ) {
        ZGTopBar(title = "连接${platform.label}", onBack = onBack)
        if (platform == SourcePlatform.CHAOXING) {
            // 学习通手机页默认只露出账号登录，扫码视图藏在页面自己的 loginType(0) 里。
            // 给用户一个看得见的入口；切换只调用官方页面自带的切换函数，不伪造或改写登录逻辑。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "学习通登录",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        chaoxingQrMode = true
                        webViewHolder[0]?.let { switchChaoxingLoginMode(it, qr = true) }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = "扫码登录",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (chaoxingQrMode) Forest else InkMuted,
                        fontWeight = if (chaoxingQrMode) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                TextButton(
                    onClick = {
                        chaoxingQrMode = false
                        webViewHolder[0]?.let { switchChaoxingLoginMode(it, qr = false) }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Text(
                        text = "账号登录",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (!chaoxingQrMode) Forest else InkMuted,
                        fontWeight = if (!chaoxingQrMode) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        // 登录页单独占满剩余空间：不嵌在滚动容器或 Surface 里，让 WebView 自己处理拖动与双指缩放。
        // 容器只负责裁切圆角和边框，底部操作区保持独立，账号、二维码输入区不会被遮住。
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(PureWhite)
                .border(1.dp, Hairline, RoundedCornerShape(18.dp)),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(AndroidColor.WHITE)
                        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                        isClickable = true
                        isFocusable = true
                        isFocusableInTouchMode = true
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        // 官方移动版页面把二维码、输入框和提交按钮放在可滚动的单栏里；
                        // 同步客户端仍按 PlatformBrowserProfiles.userAgent 发请求。
                        settings.userAgentString = PlatformBrowserProfiles.loginUserAgent(platform)
                        // 按移动版 viewport 铺满，页面比窗口高时由 WebView 滚动；仍保留双指缩放。
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.textZoom = 100
                        // 页面内容比窗口高时由 WebView 自己滚动；手势直接交给 WebView，父容器不拦截。
                        setOnTouchListener { view, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                                    view.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                    view.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                if (platform == SourcePlatform.TRONCLASS) webError = null
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                super.onReceivedError(view, request, error)
                                if (platform == SourcePlatform.TRONCLASS && request?.isForMainFrame == true) {
                                    val detail = listOfNotNull(
                                        error?.description?.takeIf { it.isNotBlank() },
                                        error?.errorCode?.let { "错误码 $it" },
                                    ).joinToString(" · ")
                                    webError = buildString {
                                        append("暂时无法打开学在重邮")
                                        if (detail.isNotBlank()) append("（$detail）")
                                        append("。请确认已连接校园网或学校 VPN；如果已经连接仍失败，请检查学校 VPN 是否只代理了部分应用，然后点“重新加载”。")
                                    }
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?,
                            ) {
                                super.onReceivedHttpError(view, request, errorResponse)
                                if (platform == SourcePlatform.TRONCLASS && request?.isForMainFrame == true &&
                                    (errorResponse?.statusCode ?: 0) >= 400
                                ) {
                                    webError = if (errorResponse?.statusCode == 403) {
                                        "学校页面拒绝了访问，请确认已连接校园网或学校 VPN 后重试。"
                                    } else {
                                        "学在重邮暂时无法访问（${errorResponse?.statusCode ?: "网络错误"}），请稍后重新加载。"
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (platform == SourcePlatform.YUKETANG && !url.isNullOrBlank() && url.contains("yuketang.cn")) {
                                    view?.let { injectYuketangMobileFit(it) }
                                    view?.postDelayed({ injectYuketangMobileFit(view) }, 900)
                                }
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                if (platform == SourcePlatform.YUKETANG && !url.isNullOrBlank() && url.contains("yuketang.cn")) {
                                    view?.let { injectYuketangMobileFit(it) }
                                }
                            }
                        }
                        webChromeClient = WebChromeClient()
                        loadUrl(platform.loginUrl)
                        webViewHolder[0] = this
                    }
                },
                update = { webViewHolder[0] = it },
            )
            if (platform == SourcePlatform.TRONCLASS) {
                webError?.let { message ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PureWhite)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink,
                        )
                        Spacer(Modifier.height(16.dp))
                        PrimaryAction(
                            text = "重新加载",
                            onClick = {
                                webError = null
                                webViewHolder[0]?.loadUrl(platform.loginUrl)
                            },
                        )
                    }
                }
            }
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
                            manager.flush()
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
                                // 批改网等平台除主 Cookie 外还会使用同站会话 Cookie；只保存单个值
                                // 会在重启后或平台轮换其它 Cookie 时丢登录态。按平台相关域名合并完整请求头。
                                val current = webView.url.orEmpty()
                                val candidates = buildList {
                                    add(platform.cookieProbeUrl)
                                    add(platform.loginUrl)
                                    if (samePlatformLoginHost(platform, current)) add(current)
                                }.filter { it.isNotBlank() }.distinct()
                                val merged = PlatformRules.mergeCookieHeaders(
                                    candidates.map { manager.getCookie(it).orEmpty() },
                                )
                                if (CookieJar(merged).value(platform.cookieName).isNullOrBlank()) {
                                    error = "还没有检测到${platform.label}的登录状态，请先在页面上完成登录。"
                                } else {
                                    error = null
                                    onCaptured(merged)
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

private fun samePlatformLoginHost(platform: SourcePlatform, url: String): Boolean = when (platform) {
    SourcePlatform.TRONCLASS ->
        url.startsWith("http://lms.tc.cqupt.edu.cn/") || url.startsWith("https://lms.tc.cqupt.edu.cn/")
    SourcePlatform.PIGAI -> url.startsWith("http://") && url.contains("pigai.org/") ||
        url.startsWith("https://") && url.contains("pigai.org/")
    SourcePlatform.YUKETANG -> url.startsWith("http://") && url.contains("yuketang.cn/") ||
        url.startsWith("https://") && url.contains("yuketang.cn/")
    SourcePlatform.CHAOXING -> true
}

private fun switchChaoxingLoginMode(webView: WebView, qr: Boolean) {
    val mode = if (qr) 0 else 1
    val call = "(function(){try{if(typeof loginType==='function')loginType($mode)}catch(e){}})()"
    val current = webView.url.orEmpty()
    val onDefaultMobileLogin = current.contains("passport2.chaoxing.com/mlogin") &&
        !current.contains("loginType=")
    if (onDefaultMobileLogin) {
        webView.evaluateJavascript(call, null)
    } else {
        // 用户已经进入验证码或机构账号页时，先回默认手机登录页，再切到目标视图。
        webView.loadUrl(SourcePlatform.CHAOXING.loginUrl)
        webView.postDelayed({ webView.evaluateJavascript(call, null) }, 1200)
    }
}

private val YUKETANG_MOBILE_FIT_CSS = """
    html,body{height:auto !important;min-height:100% !important;width:100% !important;min-width:0 !important;overflow-x:hidden !important}
    .wrapper.J_wrapper{min-height:100vh !important;height:auto !important}
    .wrapper-inner{width:100% !important;max-width:100vw !important;min-width:0 !important;height:auto !important;min-height:100vh !important;margin:0 !important;display:flex !important;align-items:center !important;justify-content:center !important;box-sizing:border-box !important;padding:16px 0 !important}
    .login-box{margin:0 auto !important;flex:0 0 auto !important;width:min(416px,calc(100vw - 16px)) !important;max-width:calc(100vw - 16px) !important}
""".trimIndent()

private fun injectYuketangMobileFit(webView: WebView) {
    // 雨课堂登录页把外层容器固定成 950px、内层高度算成 0，结果登录卡片在手机里偏到右上方。
    // 只在雨课堂域内补一段布局兼容样式；不碰二维码、表单、登录请求或校验逻辑。
    val css = YUKETANG_MOBILE_FIT_CSS.replace("\n", " ").replace("'", "\\'")
    val js = "(function(){function apply(){if(!document.head)return;" +
        "var old=document.getElementById('zg-mobile-fit');if(old)old.remove();" +
        "var s=document.createElement('style');s.id='zg-mobile-fit';" +
        "s.textContent='$css';document.head.appendChild(s);}" +
        "if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',apply,{once:true});}" +
        "else{apply();}})()"
    webView.evaluateJavascript(js, null)
}
