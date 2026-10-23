@file:OptIn(ExperimentalMaterial3Api::class)
package com.example.jmreader.ui.settings

import android.content.Context
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.jmreader.BuildConfig
import com.example.jmreader.R
import com.example.jmreader.ui.JmViewModelFactory
import com.example.jmreader.ui.LocalBottomBarInset
import com.example.jmreader.ui.MainScaffold
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.theme.JmShape
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.topLevelRouteOf
import com.example.jmreader.util.AppIconManager
import com.example.jmreader.util.computeUserDataBytes
import com.example.jmreader.util.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 设置**首页**（v1.5.4 重做）：只放 6 个分类入口，取代 v1.5.0 那种"一长条全展开"的排版。
 *
 * 设计要点：
 *  - 每个分类一张**渐变卡**，图标放在圆角底块上，卡片右侧显示当前取值摘要；
 *  - 分类用**不同色系**区分（外观=紫、书架=蓝、搜索=青、阅读=琥珀、下载=绿、关于=灰）；
 *  - 顶部保留 App 图标 + 名称 + 版本，一眼看清"这是设置"；
 *  - 具体设置项在二级页 [SettingsGroupScreen]。
 */
@Composable
fun SettingsScreen(nav: NavController, factory: JmViewModelFactory) {
    val vm: SettingsViewModel = viewModel(factory = factory)
    MainScaffold(
        currentRoute = topLevelRouteOf(Routes.SETTINGS),
        nav = nav,
        // v1.5.1：关掉默认「下载」悬浮按钮 —— 它会压住下方的开关行。
        // 设置首页已有「下载」分类入口，不需要 FAB。
        fab = {},
    ) { padding ->
        val context = LocalContext.current
        val cfg by vm.config.collectAsState()
        val theme by vm.theme.collectAsState()

        // 占用摘要（页面底部一行小字）
        var apk by remember { mutableStateOf("…") }
        var userData by remember { mutableStateOf("…") }
        var comics by remember { mutableStateOf("…") }
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) {
                apk = formatBytes(runCatching {
                    java.io.File(
                        context.packageManager.getApplicationInfo(context.packageName, 0).sourceDir
                    ).length()
                }.getOrDefault(0L))
                userData = formatBytes(runCatching { computeUserDataBytes(context) }.getOrDefault(0L))
                comics = formatBytes(runCatching { vm.downloadedBytes() }.getOrDefault(0L))
            }
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // 20261019 规范 §1.6①：页面边距 16 → 20（与头部 h20 一致）
                .padding(horizontal = JmSpace.pageEdge)
                // v2.0.8：底栏玻璃透出内容，滚动内容底部留出栏高。
                .padding(bottom = LocalBottomBarInset.current),
            horizontalAlignment = Alignment.Start
        ) {
            AppHeader(context)

            GroupCard(
                title = "外观", desc = "主题、风格、夜间时段",
                icon = Icons.Filled.Brush,   // T1：六色 tint 清零，区分度交给图标语义
                summary = when (theme) {
                    "light" -> "浅色"; "dark" -> "深色"; "auto" -> "定时"; else -> "跟随系统"
                },
                onClick = { nav.goSettings(Routes.SUB_APPEARANCE) }
            )
            Spacer(Modifier.height(12.dp))   // T10：10→12
            GroupCard(
                title = "书架", desc = "每行列数",
                icon = Icons.Filled.MenuBook,
                summary = when (cfg["bookshelf_columns"] ?: "0") {
                    "0" -> "自适应"; else -> "${cfg["bookshelf_columns"]} 列"
                },
                onClick = { nav.goSettings(Routes.SUB_LIBRARY) }
            )
            Spacer(Modifier.height(12.dp))   // T10
            GroupCard(
                title = "搜索", desc = "排序、列数、屏蔽规则",
                icon = Icons.Filled.Search,
                summary = when (cfg["default_sort"] ?: "mr") {
                    "mv" -> "最多点击"; "tf" -> "评分"; "mp" -> "有配图"; else -> "最新"
                },
                onClick = { nav.goSettings(Routes.SUB_SEARCH) }
            )
            Spacer(Modifier.height(12.dp))   // T10
            GroupCard(
                title = "阅读", desc = "览模式页数、读完处理",
                icon = Icons.Filled.MenuBook,
                summary = (cfg["reader_pages_per_screen"] ?: "1") + " 页/屏",
                onClick = { nav.goSettings(Routes.SUB_READER) }
            )
            Spacer(Modifier.height(12.dp))   // T10
            GroupCard(
                title = "下载", desc = "下载管理、并发设置",
                icon = Icons.Filled.CloudDownload,
                summary = "并发与队列",
                onClick = { nav.goSettings(Routes.SUB_DOWNLOAD) }
            )
            Spacer(Modifier.height(12.dp))   // T10
            GroupCard(
                title = "关于", desc = "版本、占用、署名",
                icon = Icons.Filled.Info,
                summary = "v${BuildConfig.VERSION_NAME}",
                onClick = { nav.goSettings(Routes.SUB_ABOUT) }
            )

            Spacer(Modifier.height(20.dp))
            Text(
                "安装包 $apk · 数据 $userData · 漫画 $comics",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 跳到某个设置二级页。 */
private fun NavController.goSettings(group: String) {
    navigate(Routes.SETTINGS_SUB.replace("{group}", group))
}

// ── 组件 ──────────────────────────────────────────────

/**
 * App 头部（20261019 布局重构规范 §1.6①）：
 * 居中 76dp 图标 + 居中文本 → 参考头行式：Row h20 v20，左 App 图标 56dp（12dp 圆角），
 * 16dp 间距，右侧列：App 名 titleMedium Bold + 版本行 bodySmall onSurfaceVariant。
 */
@Composable
private fun AppHeader(context: Context) {
    val iconRes = when (AppIconManager.getSelectedIcon(context)) {
        AppIconManager.ICON_ALT1 -> R.drawable.ic_launcher_alt1_preview
        AppIconManager.ICON_ALT2 -> R.drawable.ic_launcher_alt2_preview
        AppIconManager.ICON_DOUBAO2 -> R.drawable.ic_launcher_doubao2_preview
        AppIconManager.ICON_DOUBAO3 -> R.drawable.ic_launcher_doubao3_preview
        AppIconManager.ICON_DOUBAO4 -> R.drawable.ic_launcher_doubao4_preview
        // v1.27.3：默认图标改用**白角已抠成透明**的版本（ic_launcher_preview_cutout.png）。
        // 原来这张是「粉色圆角方框浮在白底上」，四个角带白边，看起来像贴了张白纸。
        else -> R.drawable.ic_launcher_preview_cutout
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(56.dp)
                .clip(JmShape.comicCard)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                context.getString(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 分类入口卡：**白底 + 1dp 描边 + 圆角图标块 + 标题/描述 + 右侧摘要胶囊 + 箭头**。
 *
 * 20261018 视觉规范 T1–T9（同一处代码只碰这一次）：去六色 tint、去渐变底，
 * 容器 = surface 底 + 1dp outlineVariant 描边（与底栏同语言，铁律 4）。
 * 摘要（"3 列" / "最新" / "v1.5.4"）让用户不进二级页也知道当前设置是什么。
 */
@Composable
private fun GroupCard(
    title: String,
    desc: String,
    icon: ImageVector,
    summary: String,
    onClick: () -> Unit,
) {
    // v1.6.1 修：改用 Modifier.clickable —— `Card(onClick=)` 内部包了一层点击层，
    // 与 Row 上自己画的 background 叠在一起时，点击会被 Row 的绘制层吃掉（实测点卡片无反应）。
    Card(
        shape = RoundedCornerShape(16.dp),   // T3：20→16（大容器档）
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)   // T2：渐变底 → 纯色 surface
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))   // T2：+1dp 描边
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 16.dp),   // T5：14/14 → 16/16
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)                                          // T4：42→40
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),   // T4：tint20%/14dp → surfaceVariant/8dp
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,    // T1：去彩 tint
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)   // T7：tint → onSurface
                Text(
                    desc,
                    // 20261019 规范 §1.6②：desc 11sp → bodySmall(12sp)，与参考副文本档一致
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(50))   // T6：tint 24% → surfaceVariant
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    summary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,   // T6：tint → onSurfaceVariant
                    maxLines = 1
                )
            }
            Spacer(Modifier.size(8.dp))   // T9：6→8
            // 20261019 规范 §1.6③：Text("›") 字形 → 图标化（与参考及各页箭头语言统一）
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** 信息行（左标签右数值），二级页复用。 */
@Composable
internal fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp),   // T11：3→4
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}
