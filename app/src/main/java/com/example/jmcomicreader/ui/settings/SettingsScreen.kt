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
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.automirrored.filled.List


@Composable
fun SettingsScreen(
    nav: NavController,
    factory: JmViewModelFactory
) {
    val vm: SettingsViewModel = viewModel(factory = factory)

    MainScaffold(
        currentRoute = topLevelRouteOf(Routes.SETTINGS),
        nav = nav,
        fab = {}
    ) { padding ->
        val context = LocalContext.current
        val cfg by vm.config.collectAsState()
        val theme by vm.theme.collectAsState()

        var apk by remember { mutableStateOf("…") }
        var userData by remember { mutableStateOf("…") }
        var comics by remember { mutableStateOf("…") }

        LaunchedEffect(Unit) {
            val measured = withContext(Dispatchers.IO) {
                val apkBytes = runCatching {
                    java.io.File(
                        context.packageManager
                            .getApplicationInfo(context.packageName, 0)
                            .sourceDir
                    ).length()
                }.getOrDefault(0L)

                val userDataBytes = runCatching {
                    computeUserDataBytes(context)
                }.getOrDefault(0L)

                val comicsBytes = runCatching {
                    vm.downloadedBytes()
                }.getOrDefault(0L)

                Triple(
                    formatBytes(apkBytes),
                    formatBytes(userDataBytes),
                    formatBytes(comicsBytes)
                )
            }

            apk = measured.first
            userData = measured.second
            comics = measured.third
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = JmSpace.lg)
                .padding(bottom = LocalBottomBarInset.current),
            horizontalAlignment = Alignment.Start
        ) {
            AppHeader(context)

            Spacer(Modifier.height(JmSpace.md))

            GroupCard(
                title = "内容与阅读",
                items = listOf(
                    SettingsGroupItem(
                        title = "外观",
                        desc = "主题、风格、夜间时段",
                        icon = Icons.Filled.Brush,
                        summary = when (theme) {
                            "light" -> "浅色"
                            "dark" -> "深色"
                            "auto" -> "定时"
                            else -> "跟随系统"
                        },
                        onClick = {
                            nav.goSettings(Routes.SUB_APPEARANCE)
                        }
                    ),
                    SettingsGroupItem(
                        title = "书架",
                        desc = "每行列数",
                        icon = Icons.AutoMirrored.Filled.List,
                        summary = when (cfg["bookshelf_columns"] ?: "0") {
                            "0" -> "自适应"
                            else -> "${cfg["bookshelf_columns"]} 列"
                        },
                        onClick = {
                            nav.goSettings(Routes.SUB_LIBRARY)
                        }
                    ),
                    SettingsGroupItem(
                        title = "搜索",
                        desc = "排序、列数、屏蔽规则",
                        icon = Icons.Filled.Search,
                        summary = when (cfg["default_sort"] ?: "mr") {
                            "mv" -> "最多点击"
                            "tf" -> "评分"
                            "mp" -> "有配图"
                            else -> "最新"
                        },
                        onClick = {
                            nav.goSettings(Routes.SUB_SEARCH)
                        }
                    ),
                    SettingsGroupItem(
                        title = "阅读",
                        desc = "浏览模式、页数、读完处理",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        summary = (cfg["reader_pages_per_screen"] ?: "1") + " 页/屏",
                        onClick = {
                            nav.goSettings(Routes.SUB_READER)
                        }
                    )
                )
            )

            Spacer(Modifier.height(JmSpace.md))

            GroupCard(
                title = "系统与下载",
                items = listOf(
                    SettingsGroupItem(
                        title = "下载",
                        desc = "下载管理、并发设置",
                        icon = Icons.Filled.CloudDownload,
                        summary = "并发与队列",
                        onClick = {
                            nav.goSettings(Routes.SUB_DOWNLOAD)
                        }
                    ),
                    SettingsGroupItem(
                        title = "关于",
                        desc = "版本、占用、署名",
                        icon = Icons.Filled.Info,
                        summary = "v${BuildConfig.VERSION_NAME}",
                        onClick = {
                            nav.goSettings(Routes.SUB_ABOUT)
                        }
                    )
                )
            )

            Spacer(Modifier.height(JmSpace.xl))

            StorageSummaryCard(
                apk = apk,
                userData = userData,
                comics = comics
            )

            Spacer(Modifier.height(JmSpace.xl))
        }
    }
}

private fun NavController.goSettings(group: String) {
    navigate(Routes.SETTINGS_SUB.replace("{group}", group))
}

private data class SettingsGroupItem(
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val summary: String,
    val onClick: () -> Unit
)

@Composable
private fun GroupCard(
    title: String,
    items: List<SettingsGroupItem>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = JmShape.categoryCard,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = JmSpace.lg,
                    end = JmSpace.lg,
                    top = JmSpace.md,
                    bottom = JmSpace.sm
                )
            )

            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                SettingsGroupRow(item = item)
            }
        }
    }
}

@Composable
private fun SettingsGroupRow(
    item: SettingsGroupItem
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(
                role = Role.Button,
                onClick = item.onClick
            )
            .padding(
                horizontal = JmSpace.lg,
                vertical = JmSpace.md
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )

        Spacer(Modifier.width(JmSpace.md))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = item.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(JmSpace.sm))

        Text(
            text = item.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 112.dp)
        )

        Spacer(Modifier.width(JmSpace.sm))

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun AppHeader(context: Context) {
    val iconRes = when (AppIconManager.getSelectedIcon(context)) {
        AppIconManager.ICON_ALT1 -> R.drawable.ic_launcher_alt1_preview
        AppIconManager.ICON_ALT2 -> R.drawable.ic_launcher_alt2_preview
        AppIconManager.ICON_DOUBAO2 -> R.drawable.ic_launcher_doubao2_preview
        AppIconManager.ICON_DOUBAO3 -> R.drawable.ic_launcher_doubao3_preview
        AppIconManager.ICON_DOUBAO4 -> R.drawable.ic_launcher_doubao4_preview
        else -> R.drawable.ic_launcher_preview
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = JmSpace.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = "应用图标",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(56.dp)
                .clip(JmShape.categoryCard)
        )

        Spacer(Modifier.width(JmSpace.lg))

        Column(
            verticalArrangement = Arrangement.spacedBy(JmSpace.xs)
        ) {
            Text(
                text = context.getString(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StorageSummaryCard(
    apk: String,
    userData: String,
    comics: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = JmShape.categoryCard,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier.padding(JmSpace.lg),
            verticalArrangement = Arrangement.spacedBy(JmSpace.md)
        ) {
            Text(
                text = "存储占用",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(JmSpace.sm)
            ) {
                StorageMetric(
                    label = "安装包",
                    value = apk,
                    modifier = Modifier.weight(1f)
                )

                StorageMetric(
                    label = "数据",
                    value = userData,
                    modifier = Modifier.weight(1f)
                )

                StorageMetric(
                    label = "漫画",
                    value = comics,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StorageMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = JmShape.thumb,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(JmSpace.md),
            verticalArrangement = Arrangement.spacedBy(JmSpace.xs)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )

            Text(
                text = remember(value) {
                    val parts = value.trim().split(Regex("\\s+"), limit = 2)
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)) {
                            append(parts[0])
                        }
                        if (parts.size == 2) {
                            append(" ")
                            withStyle(SpanStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)) {
                                append(parts[1])
                            }
                        }
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun InfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                vertical = JmSpace.xs,
                horizontal = JmSpace.xs
            ),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
