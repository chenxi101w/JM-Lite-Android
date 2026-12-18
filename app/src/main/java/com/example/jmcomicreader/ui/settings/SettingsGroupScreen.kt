@file:OptIn(ExperimentalMaterial3Api::class)
package com.example.jmreader.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import java.util.Locale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import kotlinx.coroutines.delay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.jmreader.BuildConfig
import com.example.jmreader.R
import com.example.jmreader.update.UpdateChecker
import com.example.jmreader.ui.JmViewModelFactory
import com.example.jmreader.ui.Routes
import com.example.jmreader.util.AppIconManager
import com.example.jmreader.util.JmDebug
import com.example.jmreader.util.computeUserDataBytes
import com.example.jmreader.util.formatBytes
import com.example.jmreader.ui.components.AuroraHeroCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设置**二级页**（v1.5.4）：按 [group] 渲染对应分类的具体设置项。
 *
 * 用 Scaffold + TopAppBar（带返回箭头）而不是 MainScaffold —— 二级页不该再有底部导航栏，
 * 否则会与"当前选中设置"的高亮冲突。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsGroupScreen(group: String, nav: NavController, factory: JmViewModelFactory) {
    val vm: SettingsViewModel = viewModel(factory = factory)
    val cfg by vm.config.collectAsState()
    val theme by vm.theme.collectAsState()
    val themeStyle by vm.themeStyle.collectAsState()
    val nightStart by vm.nightStart.collectAsState()
    val nightEnd by vm.nightEnd.collectAsState()
    val showHints by vm.showHints.collectAsState()

    val meta = groupMeta(group)
    var nightPicker by remember { mutableStateOf(false) }
    // v1.10.0 云同步：地址/密钥编辑弹窗开关
    var editSyncUrl by remember { mutableStateOf(false) }
    var editSyncToken by remember { mutableStateOf(false) }

    Scaffold(
        // v1.6.4：二级页**不用** MainScaffold（那个把 contentWindowInsets 置0），
        // 让本 Scaffold 自己处理 insets —— 否则 TopAppBar 顶到状态栏下面，
        // 标题栏上半截被时间/电量遮住（用户反馈"最上面那栏被挡住一部分"）。
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(meta.icon, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,   // G2：meta.tint → onSurfaceVariant
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(meta.title)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            when (group) {
                Routes.SUB_APPEARANCE -> {
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ChipRow("主题",
                                listOf("system" to "跟随系统", "light" to "浅色",
                                    "dark" to "深色", "auto" to "定时"),
                                theme) { vm.setTheme(it) }
                            Divider()
                            ChipRow("主题风格",
                                listOf("clean" to "冷白", "violet" to "暮紫", "ink" to "墨夜", "paper" to "纸感", "neon" to "霓虹"),
                                themeStyle) { vm.setThemeStyle(it) }
                            Divider()
                            ChipRow("导航栏风格",
                                com.example.jmreader.ui.theme.NavStyleState.options,
                                com.example.jmreader.ui.theme.NavStyleState.style) { vm.setNavStyle(it) }
                            if (theme == "auto") {
                                Divider()
                                RowItem("夜间时段", "$nightStart – $nightEnd") { nightPicker = true }
                            }
                            Divider()
                            SwitchRow("显示提示小字", "关闭后界面更简洁", showHints) { vm.setShowHints(it) }
                        }
                    }
                }

                Routes.SUB_LIBRARY -> {
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        ChipRow("每行列数",
                            listOf("0" to "自适应", "2" to "2 列", "3" to "3 列",
                                "4" to "4 列", "5" to "5 列"),
                            cfg["bookshelf_columns"] ?: "0") { vm.set("bookshelf_columns", it) }
                    }
                    Spacer(Modifier.height(12.dp))
                    SyncCard(vm, cfg,
                        onEditUrl = { editSyncUrl = true },
                        onEditToken = { editSyncToken = true })
                }

                Routes.SUB_SEARCH -> {
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            // v1.26.0：自定义「分类」关键词 —— 主页顶部会渲染成一排 chip，
                            // 点哪个就直接搜哪个。分类本质就是关键词，所以不用接
                            // /category、/list 那些要登录态的接口，用户想加什么自己写。
                            CategoryInput(
                                value = cfg["home_categories"] ?: "悬疑,萝莉,御姐,巨乳",
                                onChange = { vm.set("home_categories", it) }
                            )
                            Divider()
                            ChipRow("默认排序",
                                listOf("mr" to "最新", "mv" to "最多点击", "tf" to "评分", "mp" to "有配图"),
                                cfg["default_sort"] ?: "mr") { vm.set("default_sort", it) }
                            Divider()
                            ChipRow("搜索栏",
                                listOf("hide" to "输入时隐藏", "keep" to "保持显示"),
                                cfg["search_bar_behavior"] ?: "hide") { vm.set("search_bar_behavior", it) }
                            Divider()
                            // v1.28.0：分类栏两种模式（用户要求「分两种设置可改」）
                            ChipRow("分类栏",
                                listOf("scroll" to "随搜索栏收放", "stay" to "常驻显示"),
                                cfg["category_bar_behavior"] ?: "scroll") { vm.set("category_bar_behavior", it) }
                            Divider()
                            // v1.28.1：网格密度（默认 2 列，学习知识库的精选流观感）
                            ChipRow("网格密度",
                                listOf("0" to "默认(3列)", "2" to "2 列", "3" to "3 列", "4" to "4 列"),
                                cfg["search_columns"] ?: "0") { vm.set("search_columns", it) }
                            Divider()
                            // v1.28.1：卡片风格（干净优先 / 大图流）
                            ChipRow("卡片样式",
                                listOf("clean" to "干净优先", "immersive" to "大图流"),
                                cfg["card_style"] ?: "clean") { vm.set("card_style", it) }
                            Divider()
                            SwitchRow("屏蔽已下载", "搜索结果里隐藏已下载的",
                                (cfg["hide_downloaded_in_search"] ?: "hide") != "off") {
                                vm.set("hide_downloaded_in_search", if (it) "hide" else "off")
                            }
                            Divider()
                            SwitchRow("屏蔽已看完", "搜索结果里隐藏已看完的",
                                (cfg["hide_finished_in_search"] ?: "hide") != "off") {
                                vm.set("hide_finished_in_search", if (it) "hide" else "off")
                            }
                            Divider()
                            ChipRow("屏蔽已拉黑",
                                listOf("off" to "不处理", "hide" to "隐藏", "gray" to "灰显"),
                                cfg["hide_blocked_in_search"] ?: "hide") {
                                vm.set("hide_blocked_in_search", it)
                            }
                        }
                    }
                }

                Routes.SUB_READER -> {
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ChipRow("览模式每屏页数",
                                (1..6).map { it.toString() to "$it 页" },
                                cfg["reader_pages_per_screen"] ?: "1") {
                                vm.set("reader_pages_per_screen", it)
                            }
                            Divider()
                            SwitchRow("沉浸模式", "阅读时隐藏系统栏",
                                cfg["reader_immersive"] != "0") {
                                vm.set("reader_immersive", if (it) "1" else "0")
                            }
                            Divider()
                            SwitchRow("读完自动标记", "进度超阈值后自动标记已读完",
                                (cfg["reader_auto_finish_scroll"] ?: "0") == "1") {
                                vm.set("reader_auto_finish_scroll", if (it) "1" else "0")
                            }
                            Divider()
                            SwitchRow("看完自动删除", "整本看完后自动删除本地下载内容",
                                (cfg["reader_auto_delete_finished"] ?: "0") == "1") {
                                vm.set("reader_auto_delete_finished", if (it) "1" else "0")
                            }
                            Divider()
                        }
                    }
                }

                Routes.SUB_DOWNLOAD -> {
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            RowItem("下载管理", "查看进度 / 重试 / 清理") {
                                nav.navigate(Routes.DOWNLOADS)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ChipRow("复制 JM 号后切回 App",
                                listOf(
                                    "smart" to "智能识别 · 默认",
                                    "ask" to "全部先确认",
                                    "auto" to "全部直接下载",
                                    "off" to "关闭"
                                ),
                                (cfg["clipboard_download_mode"] ?: "smart")
                                    .let { if (it in listOf("smart", "ask", "auto", "off")) it else "smart" }
                            ) { vm.set("clipboard_download_mode", it) }
                            Text(
                                "智能识别：JM 号或专辑链接直接入队；抖音文案里的裸数字先弹窗确认。" +
                                    "只在 App 回到前台时读取一次，不后台监听、不保存原文；" +
                                    "相同内容只处理一次，多个编号会请你勾选。已完成的漫画不会重复下载。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    // v1.7.9：并发设置（总并发 = 本数 × 图片并发）
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            // v1.8.7：档位整体上调 —— 官方客户端默认 30 并发，
                            // 原来最高只能选到 12，天花板比官方低一半以上。
                            // v1.8.9：语义从「每本多少」改为「**全局一共多少**」
                            // （闸门改为跨书共享，与 jmcomic 的 image_concurrency 一致）。
                            ChipRow("图片并发数",
                                listOf("8" to "8", "16" to "16", "24" to "24 · 默认",
                                    "30" to "30", "32" to "32"),
                                (cfg["max_concurrent_downloads"] ?: "24")
                                    .let { if (it in listOf("8", "16", "24", "30", "32")) it else "24" }
                            ) { vm.set("max_concurrent_downloads", it) }
                            Divider()
                            ChipRow("同时下载本数",
                                listOf("1" to "1", "2" to "2 · 默认", "3" to "3"),
                                (cfg["book_download_concurrency"] ?: "2")
                                    .let { if (it in listOf("1", "2", "3")) it else "2" }
                            ) { vm.set("book_download_concurrency", it) }
                            val bc = (cfg["book_download_concurrency"] ?: "2").toIntOrNull() ?: 2
                            val ic = (cfg["max_concurrent_downloads"] ?: "24").toIntOrNull() ?: 24
                            Text(
                                "图片并发 = **全局** ${ic} 个请求（不限单本，多本共享这 $ic 个名额）。" +
                                    "实测：6→107 KB/s、12→210 KB/s、24→681 KB/s，官方客户端默认 30。" +
                                    "同时下 $bc 本只是把这 $ic 个名额分给 $bc 本，总量不变。" +
                                    "请求会分散到 6 个 CDN 域名上；弱网 / 被限流时调低更稳。改动立即生效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)   // G8：14/8 → 16/12
                            )
                        }
                    }
                }

                else -> {
                    // 关于
                    val context = LocalContext.current
                    var apk by remember { mutableStateOf("…") }
                    var userData by remember { mutableStateOf("…") }
                    var comics by remember { mutableStateOf("…") }
                    LaunchedEffect(Unit) {
                        withContext(Dispatchers.IO) {
                            apk = formatBytes(runCatching {
                                java.io.File(context.packageManager
                                    .getApplicationInfo(context.packageName, 0).sourceDir).length()
                            }.getOrDefault(0L))
                            userData = formatBytes(runCatching { computeUserDataBytes(context) }.getOrDefault(0L))
                            comics = formatBytes(runCatching { vm.downloadedBytes() }.getOrDefault(0L))
                        }
                    }
                    AboutCard(context)
                    Spacer(Modifier.height(12.dp))
                    // v1.7.1：调试日志开关（排查下载/搜索问题时开）
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            var dbg by remember { mutableStateOf(JmDebug.verbose) }
                            SwitchRow("调试日志", "记录全链路日志（排查问题时开启）", dbg) { on ->
                                JmDebug.setVerbose(context, on)
                                dbg = on
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Card(
                        // G11：容器色走 M3 默认 surfaceContainerLow 在灰底上分层不可见 → 白卡 + 1dp 描边
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            InfoRow("版本号", "${BuildConfig.VERSION_NAME}（build ${BuildConfig.VERSION_CODE}）")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            // 手动检查更新（2026-10-25）：以前只能等自动检查，用户想主动确认时无处可点。
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        context.findActivity()?.let { UpdateChecker.check(it, true) }
                                    }
                                    .padding(vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "检查更新",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "点击检查",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            InfoRow("安装包大小", apk)
                            InfoRow("用户数据占用", userData)
                            InfoRow("漫画本体占用", comics)
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (nightPicker) {
        NightTimeDialog(
            start = nightStart, end = nightEnd,
            onDismiss = { nightPicker = false },
            onConfirm = { s, e -> vm.setNightStart(s); vm.setNightEnd(e); nightPicker = false }
        )
    }

    if (editSyncUrl) {
        SyncEditDialog(
            title = "服务器地址",
            initial = cfg["sync_server_url"] ?: "",
            hint = "https://your-server:port",
            onDismiss = { editSyncUrl = false },
            onConfirm = { vm.setSyncServerUrl(it); editSyncUrl = false }
        )
    }
    if (editSyncToken) {
        SyncEditDialog(
            title = "同步密钥",
            initial = cfg["sync_token"] ?: "",
            hint = "服务器 token（鉴权用）",
            onDismiss = { editSyncToken = false },
            onConfirm = { vm.setSyncToken(it); editSyncToken = false }
        )
    }
}

/** 分类的标题/图标（视觉规范 G1：六色 tint 清零，区分度交给图标语义）。 */
private data class GroupMeta(
    val title: String,
    val icon: ImageVector
)

private fun groupMeta(group: String): GroupMeta = when (group) {
    Routes.SUB_APPEARANCE -> GroupMeta("外观", Icons.Filled.Brush)
    Routes.SUB_LIBRARY -> GroupMeta("书架", Icons.Filled.MenuBook)
    Routes.SUB_SEARCH -> GroupMeta("搜索", Icons.Filled.Search)
    Routes.SUB_READER -> GroupMeta("阅读", Icons.Filled.MenuBook)
    Routes.SUB_DOWNLOAD -> GroupMeta("下载", Icons.Filled.CloudDownload)
    else -> GroupMeta("关于", Icons.Filled.Info)
}

// ── 组件 ──────────────────────────────────────────────

/**
 * 云同步卡片（v1.10.0）：启用开关 + 服务器/密钥编辑 + 立即同步。
 * 同步的是「看过的漫画 JM 号」账本（comic_status 全集），本地为权威、服务器为备份账本。
 */
@Composable
private fun SyncCard(
    vm: SettingsViewModel,
    cfg: Map<String, String>,
    onEditUrl: () -> Unit,
    onEditToken: () -> Unit,
) {
    val syncUi by vm.syncUi.collectAsState()
    val enabled = (cfg["sync_enabled"] ?: "0") == "1"
    val lastAt = cfg["sync_last_at"]?.toLongOrNull() ?: 0L
    val lastTime = if (lastAt > 0)
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(lastAt))
    else "从未同步"
    // 本次会话点过同步 → 显示即时结果；否则显示上次持久化结果
    val resultLine = when {
        syncUi.running -> "同步中…"
        syncUi.message.isNotBlank() -> "${syncUi.message} · $lastTime"
        (cfg["sync_last_result"] ?: "").isNotBlank() -> "${cfg["sync_last_result"]} · $lastTime"
        else -> "启用后每次启动自动备份；换机/重装一键找回"
    }
    Card(
        // G11：白卡 + 1dp 描边（与其它设置卡同语言）
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth()) {
            SwitchRow("云同步", "看过的漫画 JM 号备份到自有服务器", enabled) {
                vm.setSyncEnabled(it)
            }
            Divider()
            RowItem("服务器", cfg["sync_server_url"] ?: "", onClick = onEditUrl)
            Divider()
            RowItem("密钥", maskToken(cfg["sync_token"] ?: ""), onClick = onEditToken)
            Divider()
            RowItem(
                label = "立即同步",
                value = resultLine,
                onClick = { if (!syncUi.running) vm.syncNow() }
            )
        }
    }
}

/** token 遮罩展示：前4 + … + 后4，过短整体打码。 */
private fun maskToken(t: String): String =
    if (t.length <= 8) "••••••" else "${t.take(4)}••••${t.takeLast(4)}"

/** 云同步配置编辑弹窗（服务器地址 / 密钥共用）。 */
@Composable
private fun SyncEditDialog(
    title: String,
    initial: String,
    hint: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(hint, style = MaterialTheme.typography.labelSmall) }
                )
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun Divider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.outlineVariant   // G12：去 0.4f 魔法透明度
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(
    label: String,
    options: List<Pair<String, String>>,
    current: String,
    onSelect: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {   // G3：14/10 → 16/12
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))   // G4：6→8
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),   // G5：6→8
            verticalArrangement = Arrangement.spacedBy(8.dp)      // G5：4→8
        ) {
            options.forEach { (value, text) ->
                FilterChip(
                    selected = current == value,
                    onClick = { onSelect(value) },
                    label = { Text(text, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    hint: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),   // G6：14/10 → 16/12
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (hint.isNotBlank()) {
                Text(
                    hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.size(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RowItem(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),   // G7：14/14 → 16/12
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (value.isNotBlank()) {
                Text(
                    value,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutCard(context: Context) {
    val iconRes = when (AppIconManager.getSelectedIcon(context)) {
        AppIconManager.ICON_ALT1 -> R.drawable.ic_launcher_alt1_preview
        AppIconManager.ICON_ALT2 -> R.drawable.ic_launcher_alt2_preview
        AppIconManager.ICON_DOUBAO2 -> R.drawable.ic_launcher_doubao2_preview
        AppIconManager.ICON_DOUBAO3 -> R.drawable.ic_launcher_doubao3_preview
        AppIconManager.ICON_DOUBAO4 -> R.drawable.ic_launcher_doubao4_preview
        else -> R.drawable.ic_launcher_preview
    }
    // v1.19.0：头部换成 3D 极光展示卡（流动渐变 + 陀螺光环 + 图标真 3D 翻转 + 镜面扫光）。
    // 原有「图标 + 名称 + 一句话」的信息全部收进卡内，版本号做成药丸；下方信息卡不再重复版本。
    AuroraHeroCard(
        icon = painterResource(iconRes),
        title = context.getString(R.string.app_name),
        subtitle = "本地漫画阅读器 · 数据全部存储在本机",
        version = "v${BuildConfig.VERSION_NAME}",
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun NightTimeDialog(
    start: String,
    end: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var s by remember { mutableStateOf(start) }
    var e by remember { mutableStateOf(end) }
    // v2.5.8：非法输入不再「点了保存毫无反应」—— 明确报错，并把 9:05 / 21：05 这类写法归一化成 HH:mm。
    var error by remember { mutableStateOf<String?>(null) }

    /** 归一化 HH:mm：去空格、全角冒号转半角、时分各补零；非法返回 null。 */
    fun normalize(raw: String): String? {
        val t = raw.trim().replace('：', ':').replace(" ", "")
        val p = t.split(":")
        if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("夜间时段") },
        text = {
            Column {
                Text("开始（HH:mm）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = s, onValueChange = { s = it; error = null },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = error != null,
                    shape = RoundedCornerShape(8.dp)   // G10：M3 默认 4dp → 8dp 档
                )
                Spacer(Modifier.height(10.dp))
                Text("结束（HH:mm）", style = MaterialTheme.typography.labelMedium)
                OutlinedTextField(
                    value = e, onValueChange = { e = it; error = null },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = error != null,
                    shape = RoundedCornerShape(8.dp)   // G10
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ns = normalize(s)
                val ne = normalize(e)
                when {
                    ns == null -> error = "开始时间格式不对，请按 HH:mm 填，例如 22:30"
                    ne == null -> error = "结束时间格式不对，请按 HH:mm 填，例如 07:00"
                    ns == ne -> error = "开始和结束不能相同"
                    else -> onConfirm(ns, ne)
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}


/**
 * 「分类关键词」多行输入（v1.26.0）。
 *
 * 为什么是"自己写关键词"而不是接 JM 的分类树接口：
 * 分类在结果层面**就是关键词**（搜"悬疑"出来的就是悬疑分类），
 * 而 `/category`、`/list` 通常需要登录态 —— 轻量版没有账号体系。
 * 好处不只是绕过门槛：用户能按自己的偏好加词删词，比固定分类表更灵活。
 *
 * 输入做 **600ms 防抖**再落库：`vm.set` 每次都是一次 DB 写，
 * 逐字写会把手势打得一顿。
 */
@Composable
private fun CategoryInput(value: String, onChange: (String) -> Unit) {
    var text by remember(value) { mutableStateOf(value) }
    LaunchedEffect(text) {
        if (text == value) return@LaunchedEffect
        delay(600)                       // 防抖
        if (text != value) onChange(text)
    }
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("分类关键词", style = MaterialTheme.typography.labelMedium) },
            placeholder = { Text("悬疑，萝莉，御姐，巨乳", style = MaterialTheme.typography.bodySmall) },
            supportingText = {
                Text(
                    "用逗号分隔；主页顶部会变成一排快捷入口，点一下直接搜这个词",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            minLines = 2,
            maxLines = 4,
            shape = RoundedCornerShape(8.dp),   // G9：10→8（输入框=小方档）
            textStyle = MaterialTheme.typography.bodyMedium
        )
    }
}

/**
 * 从 Compose 的 LocalContext 往上找 Activity。
 *
 * 「关于 → 检查更新」要用 [UpdateChecker.check]，它需要 Activity 来弹对话框和 Toast，
 * 而 LocalContext 拿到的经常是 ContextThemeWrapper，不能直接强转。
 */
private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
