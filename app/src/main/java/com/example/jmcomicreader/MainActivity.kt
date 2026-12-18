package com.example.jmreader

import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.widget.Toast
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Display
import java.util.Calendar
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowInsetsControllerCompat
import com.example.jmreader.ui.AppNavHost
import com.example.jmreader.ui.JmViewModelFactory
import com.example.jmreader.ui.LocalShowHints
import com.example.jmreader.ui.ShowHintsState
import com.example.jmreader.ui.theme.JMComicTheme
import com.example.jmreader.ui.theme.NavStyleState
import com.example.jmreader.ui.theme.ThemeState
import com.example.jmreader.ui.theme.themeBackground
import com.example.jmreader.ui.splash.JmSplash
import com.example.jmreader.util.AppIconManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.jmreader.ui.theme.JmShape

class MainActivity : ComponentActivity() {
    /** 通知点击起始路由（""=落地默认页，v6.1.0 起为书架；"library"=书架）。字段级状态，onNewIntent 可更新。 */
    private var navRoute by mutableStateOf("")

    /** JM-12：窗口重新获得焦点时读一次剪贴板；不注册后台监听。 */
    private var clipboardCoordinator: com.example.jmreader.util.ClipboardJmCoordinator? = null

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        clipboardCoordinator?.onWindowFocusChanged(hasFocus)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v2.0.8：先把窗口刷新率拉到设备支持的最高档。
        // 国产 ROM（vivo/iQOO 等）默认把第三方 App 限在 60Hz，Compose 的滚动与
        // Animatable 动画都会按 60Hz 出帧 —— 表现就是「动画只有 60Hz、发涩」。
        // 窗口声明 preferredRefreshRate 后，系统会切到同分辨率的最高刷模式。
        enableHighRefreshRate()
        // ── v6.0.0 MD3：开启 edge-to-edge，让内容延伸到状态栏/导航栏下方 ──
        enableEdgeToEdge()

        navRoute = intent?.getStringExtra("nav_route") ?: ""
        val prefs = getSharedPreferences("jmcomic_prefs", Context.MODE_PRIVATE)
        // ── 从持久化配置初始化全局主题状态 ──
        ThemeState.theme = prefs.getString("theme", "system") ?: "system"
        ThemeState.themeStyle = prefs.getString("theme_style", "clean") ?: "clean"
        ThemeState.nightStart = prefs.getString("night_mode_start", "22:00") ?: "22:00"
        ThemeState.nightEnd = prefs.getString("night_mode_end", "06:00") ?: "06:00"
        // 底栏玻璃风格（v2.0.8）
        NavStyleState.style = prefs.getString("nav_style", "aurora") ?: "aurora"
        // 动态取色：Android 12+ 默认开启，低版本强制关
        ThemeState.useDynamicColor = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            prefs.getBoolean("dynamic_color", false)
        } else {
            false
        }
        // 全局「显示提示说明」开关
        ShowHintsState.enabled = prefs.getBoolean("show_hints", true)

        runCatching { AppIconManager.applyStoredIcon(this) }

        val window = window
        fun syncWindow(dark: Boolean) {
            val bg = themeBackground(
                style = ThemeState.themeStyle,
                useDynamicColor = ThemeState.useDynamicColor,
                dark = dark,
                ctx = this@MainActivity
            )
            val argb = bg.toArgb()
            window.setBackgroundDrawable(ColorDrawable(argb))
            // edge-to-edge：状态栏与导航栏透明，由 Compose Scaffold 的 insets padding 处理内容避让
            window.statusBarColor = Color.Transparent.toArgb()
            window.navigationBarColor = Color.Transparent.toArgb()
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }

        setContent {
            val dark = computeDarkNow()
            val style = ThemeState.themeStyle
            val dynColor = ThemeState.useDynamicColor
            syncWindow(dark)
            JMComicTheme(darkTheme = dark, style = style, useDynamicColor = dynColor) {
                DisposableEffect(dark, dynColor, style) { syncWindow(dark); onDispose { } }
                val repo = (application as JmComicApplication).repository
                val factory = remember { JmViewModelFactory(repo, applicationContext) }
                val clipboard = (application as JmComicApplication).clipboardCoordinator
                DisposableEffect(clipboard) {
                    clipboardCoordinator = clipboard
                    // 冷启动时首次 onWindowFocusChanged 可能早于 Compose 装配，补一次；
                    // coordinator 内部有并发闸与时间戳/哈希去重，不会重复弹窗。
                    if (hasWindowFocus()) clipboard.onWindowFocusChanged(true)
                    onDispose {
                        if (clipboardCoordinator === clipboard) clipboardCoordinator = null
                    }
                }
                // v1.2.7：移除了启动时的通知权限请求。
                // 本 App 没有任何通知实现（全工程搜不到 NotificationManager/NotificationCompat），
                // 之前却在每次冷启动都弹一次「是否允许通知」——纯粹骚扰，且用户会疑惑为什么要这权限。
                LaunchedEffect(Unit) {
                    runCatching {
                        if (repo.getConfig("library_unfinished_first") == "1" &&
                            repo.getConfig("mig_v441_unfinished_first") == null
                        ) {
                            repo.setConfig("library_unfinished_first", "0")
                            repo.setConfig("mig_v441_unfinished_first", "1")
                        }
                    }
                }
                // 开屏动画：盖在导航之上，2.4s 后淡出（不动导航状态，避免首帧被抢）
                var splashDone by remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalShowHints provides ShowHintsState.enabled) {
                        key(navRoute) {
                            AppNavHost(factory = factory, startRoute = navRoute)
                        }
                    }
                    AnimatedVisibility(
                        visible = !splashDone,
                        exit = fadeOut(tween(260))
                    ) {
                        JmSplash(onFinished = { splashDone = true })
                    }
                    // 等开屏动画结束再显示剪贴板确认，避免弹窗被开屏层盖住或一闪而过。
                    if (splashDone) ClipboardDownloadHost(coordinator = clipboard)
                }
            }
        }
    }

    /**
     * v2.0.8：请求设备支持的最高刷新率（同分辨率内）。
     *
     * 为什么需要：vivo / iQOO 等国产 ROM 默认把未适配的第三方 App 锁在 60Hz。
     * Compose 的滚动、Animatable、animateFloatAsState 全部走 Choreographer，
     * 显示 60Hz 时动画就只出 60 帧 —— 主观感受就是「动画不流畅 / 发涩」，
     * 与动画时长、easing 无关。
     *
     * 做法：只在**当前分辨率**内挑最高刷模式，避免为了高刷把 1.5K 降到 1080P；
     * 既设置 preferredDisplayModeId（部分 ROM 只认这个），也设置 preferredRefreshRate
     * （另一些 ROM 只认这个）。若当前分辨率没有更高刷模式，则不动，避免降分辨率。
     */
    private fun enableHighRefreshRate() {
        val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return
        val current = display.mode
        val best = display.supportedModes
            .filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            .maxByOrNull { it.refreshRate } ?: return
        if (best.refreshRate <= 60.5f) return
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = best.modeId
            preferredRefreshRate = best.refreshRate
        }
        Log.i(
            "JmPerf",
            "高刷请求：${current.refreshRate}Hz → ${best.refreshRate}Hz（mode ${best.modeId}）"
        )
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("nav_route")?.let { route ->
            if (route != navRoute) navRoute = route
        }
    }

    private fun computeDarkNow(): Boolean {
        return when (ThemeState.theme) {
            "light" -> false
            "dark" -> true
            "auto" -> isInNightWindow(ThemeState.nightStart, ThemeState.nightEnd)
            else -> isSystemDark()
        }
    }

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun isInNightWindow(start: String, end: String): Boolean {
        val (sh, sm) = parseHHMM(start)
        val (eh, em) = parseHHMM(end)
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = sh * 60 + sm
        val endMin = eh * 60 + em
        return if (startMin <= endMin) nowMin in startMin..endMin
        else nowMin >= startMin || nowMin <= endMin
    }

    private fun parseHHMM(s: String): Pair<Int, Int> {
        val parts = s.split(":").mapNotNull { it.toIntOrNull() }
        val h = (parts.getOrNull(0) ?: 0).coerceIn(0, 23)
        val m = (parts.getOrNull(1) ?: 0).coerceIn(0, 59)
        return h to m
    }
}

/** 全局剪贴板确认与结果提示：覆盖在当前页面之上，不依赖某个 ViewModel 的生命周期。 */
@androidx.compose.runtime.Composable
private fun ClipboardDownloadHost(coordinator: com.example.jmreader.util.ClipboardJmCoordinator) {
    val context = LocalContext.current
    val prompt by coordinator.prompt.collectAsState()
    val message by coordinator.messages.collectAsState()

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            coordinator.consumeMessage()
        }
    }

    prompt?.let { request ->
        var selected by androidx.compose.runtime.remember(request) {
            mutableStateOf(request.ids.toSet())
        }
        AlertDialog(
            onDismissRequest = coordinator::dismissPrompt,
            shape = JmShape.categoryCard,
            confirmButton = {
                TextButton(
                    onClick = { coordinator.confirm(selected.toList()) },
                    enabled = selected.isNotEmpty()
                ) { Text("下载") }
            },
            dismissButton = {
                TextButton(onClick = coordinator::dismissPrompt) { Text("取消") }
            },
            title = {
                Text(if (request.ids.size > 1) "选择要下载的编号" else "下载这个 JM 号？")
            },
            text = {
                Column {
                    Text(
                        if (request.explicit) "从剪贴板识别到 JM 编号"
                        else "从剪贴板中的数字识别，请确认后再下载"
                    )
                    if (request.truncated) {
                        Text(
                            "候选较多，仅展示前 5 个",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall
                        )
                    }
                    request.ids.forEach { id ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (id in selected) selected - id else selected + id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = id in selected,
                                onCheckedChange = {
                                    selected = if (it) selected + id else selected - id
                                }
                            )
                            Text("JM$id", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        )
    }
}
