package com.example.jmreader.ui.detail

import android.widget.Toast
import android.content.Intent
import com.example.jmreader.ui.components.JmDownloadIcons
import androidx.compose.foundation.clickable
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.example.jmreader.ui.LocalShowHints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.compose.runtime.collectAsState
import com.example.jmreader.data.local.Chapter
import com.example.jmreader.ui.CompactTabBar
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.RemoteDecodedImage
import com.example.jmreader.ui.components.BackToTopButton
import com.example.jmreader.ui.components.ErrorState
import com.example.jmreader.ui.theme.JmMotion
import com.example.jmreader.ui.theme.JmShape
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmTween
import com.example.jmreader.util.formatSpeed
import com.example.jmreader.ui.UiState
import kotlinx.coroutines.launch

private const val TAG_LIMIT = 10

/**
 * 详情页。
 *
 * 性能优化要点：
 * - tagList 用 remember 缓存，避免每次重组重新 split/trim/过滤
 * - 收集尽量少的 StateFlow，相关状态派生用 combine 在 VM 层完成，UI 层减少重组
 * - Loading 态用骨架屏而非纯转圈，首屏感知更快
 * - 章节列表用 items(key = { it.id }) 精准定位，滚动更稳
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(nav: NavController, vm: DetailViewModel, albumId: Int, local: Boolean = false) {
    // v1.23.0：DetailViewModel 由 NavHost 作用域持有并传入（原来在这里 viewModel(factory)）。
    // 它内部本来就有「同一本不重拉」的缓存护栏（loadedId），
    // 但页面作用域的 VM 一离开就被销毁 → 缓存白留；从详情页切到书架再回来会重新转圈。
    // 提升到 NavHost 作用域后：**切 Tab 回来直接复用已加载状态，不重新请求**。
    val state by vm.state.collectAsState()
    val downloading by vm.downloading.collectAsState()
    val downloadProgress by vm.downloadProgress.collectAsState()
    val downloadError by vm.downloadError.collectAsState()
    val isLocal by vm.isLocal.collectAsState()
    val isFavorite by vm.isFavorite.collectAsState()
    val finishedChapterIds by vm.finishedChapterIds.collectAsState()
    val finishedChapters by vm.finishedChapters.collectAsState()
    val context = LocalContext.current   // JM-9：分享用（系统 ACTION_SEND）

    var showMenu by remember { mutableStateOf(false) }
    var showJmDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(albumId) { vm.load(albumId, preferLocal = local) }
    Scaffold(
        // v1.23.0：**详情页也挂底部栏**。原来底栏是「每个顶级页面各自调 MainScaffold」才有，
        // 详情页自己画全屏 Scaffold 把底栏整个盖住 → 从详情页进搜索等深层页面后
        // 没法直接切回书架，只能按返回键。阅读器仍保持全屏沉浸（看图不该有栏）。
        bottomBar = { CompactTabBar(Routes.DETAIL, nav) },
        topBar = {
            TopAppBar(
                title = { Text("详情") },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                },
                actions = {
                    // 分享（JM-9）：把当前漫画标题 + JM 链接交给系统分享面板。
                    // 用系统标准 ACTION_SEND/CHOOSER，无自定义 UI，符合"UI 不留辅助小字"。
                    IconButton(onClick = {
                        val b = (state as? UiState.Success)?.data?.book
                        if (b == null) {
                            Toast.makeText(context, "详情加载中，稍后再分享", Toast.LENGTH_SHORT).show()
                        } else {
                            val shareText = "${b.title} · JM${b.id}\nhttps://www.jmcomic.com/album/${b.id}"
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, b.title)
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(send, "分享 ${b.title}"))
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription = "分享")
                    }
                    // 收藏整本漫画（4.4.1）：心形按钮，与下载菜单并列
                    IconButton(onClick = { vm.toggleFavorite() }) {
                        Icon(
                            if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏",
                            tint = if (isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            // 状态化：下载中转圈 / 已下载带勾且染主题色 / 未下载是托盘+箭头
                            if (downloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (isLocal) JmDownloadIcons.Done else JmDownloadIcons.Idle,
                                    contentDescription = "下载",
                                    tint = if (isLocal) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (isLocal) "已下载到书架" else if (downloading) "下载中…" else "下载到书架") },
                                enabled = !isLocal && !downloading,
                                onClick = { showMenu = false; vm.download(albumId) }
                            )
                            DropdownMenuItem(
                                text = { Text("输入 JM 号下载") },
                                onClick = { showMenu = false; showJmDialog = true }
                            )
                            if (isLocal) {
                                DropdownMenuItem(
                                    text = { Text("删除下载") },
                                    onClick = { showMenu = false; showDeleteConfirm = true }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        // 20261019 布局重构规范 §1.4/§1.8：回顶按钮需要监听列表滚动位置 ——
        // listState 提升到 Scaffold content 层（Crossfade 之外），Loading/Success 切换不丢位置
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val showBackTop by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
        // 动效规范 §2.9：骨架→内容 250ms 交叉淡变（STATE 档），消掉硬切闪变
        Box(Modifier.fillMaxSize().padding(padding)) {
        Crossfade(
            targetState = state,
            animationSpec = jmTween(JmMotion.STATE),
            label = "detailState"
        ) { s ->
            when (s) {
                UiState.Loading -> DetailSkeleton(Modifier.fillMaxSize())
                // 视觉规范 §3.2：错误态换 ErrorState + 重试（重调 vm.load）
                is UiState.Error -> Box(
                    Modifier.fillMaxSize()
                ) {
                    ErrorState(
                        message = "错误: ${s.message}",
                        onRetry = { vm.load(albumId, preferLocal = local) }
                    )
                }
                is UiState.Success -> {
                val b = s.data.book
                val chapters = s.data.chapters
                // 标签按 | 或 , 拆分（JM 源有时两种都有），去空白、去空项；remember 缓存避免重组反复算
                val tagList = remember(b.tags) {
                    b.tags.split("|", ",").map { it.trim() }.filter { it.isNotBlank() }
                }
                var tagsExpanded by remember { mutableStateOf(false) }
                val favTags by vm.favTags.collectAsState()

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        // 20261019 布局重构规范 §1.4⑧：页边距 16 → 20（JmSpace.pageLg，全站统一）
                        .padding(horizontal = JmSpace.pageEdge, vertical = JmSpace.pageLg),
                    // §1.4⑥：章节行间距由 spacedBy(8) 承载（替代原章节行内 top=8dp hack）
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Row(Modifier.fillMaxWidth()) {
                            // §1.4①：封面 120dp 正方形裁切 → 120×160 竖封面（3:4）+ 12dp 圆角 + surfaceVariant 占位
                            RemoteDecodedImage(
                                imgUrl = b.coverUrl,
                                modifier = Modifier
                                    .width(120.dp)
                                    .aspectRatio(0.75f)
                                    .clip(JmShape.comicCard)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentScale = ContentScale.Crop,
                                contentDescription = "封面"
                            )
                            // §1.4：封面右间距对齐参考 16dp（原 8dp）
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                // v1.2.2：标题旁加搜索入口（此前只有作者 / 标签能搜，标题没有入口）
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    // §1.4②：标题降档 titleLarge(22sp) → titleMedium(18sp) Bold，maxLines 3
                                    Text(
                                        b.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    IconButton(
                                        onClick = { nav.navigate(Routes.search(b.title, "keyword")) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Search,
                                            contentDescription = "按标题搜索",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                // 作者：点一下直接按作者搜索
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "作者：",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (b.author.isNotBlank()) {
                                        Text(
                                            b.author,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            textDecoration = TextDecoration.Underline,
                                            modifier = Modifier
                                                .clickable { nav.navigate(Routes.search(b.author, "author")) }
                                                .padding(vertical = 4.dp)
                                        )
                                    } else {
                                        Text("未知", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                // §1.4③：JM 号 chip（secondaryContainer 胶囊，点按复制）
                                Spacer(Modifier.height(4.dp))
                                JmIdChip(bookId = b.id)
                                Spacer(Modifier.height(8.dp))
                                if (isLocal) {
                                    Text(
                                        "已下载 · 离线可读",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = JmSpace.xs)
                                    )
                                }
                            }
                        }
                        // v7.0.1：此处原有的「封面下方操作条」（下载 + 收藏）已删除 ——
                        // 它与顶栏的收藏/下载按钮功能完全重复，用户要求只留上面那组。
                    }
                    if (chapters.isNotEmpty()) {
                        item {
                            val startChapter = remember(chapters, finishedChapterIds) {
                                chapters.firstOrNull { it.id !in finishedChapterIds }
                                    ?: chapters.first()
                            }
                            val hasProgress = finishedChapterIds.isNotEmpty()
                            val chapterNo = chapters.indexOfFirst { it.id == startChapter.id } + 1
                            Button(
                                onClick = { nav.navigate(Routes.reader(b.id, startChapter.id, startChapter.id)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Text(
                                    if (hasProgress) "继续阅读 · 第${chapterNo}话" else "开始阅读",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    // 标签：全宽独立 item，从页面左边缘开始铺满整行，避免被封面挤到右侧留白
                    if (tagList.isNotEmpty()) {
                        item {
                            var tagMode by remember { mutableStateOf(true) }   // true=收藏模式 / false=搜索模式
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "标签",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { tagMode = !tagMode }) {
                                    Text(
                                        if (tagMode) "收藏标签" else "搜索标签",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            Spacer(Modifier.height(JmSpace.xs))
                            val shownTags = if (tagsExpanded || tagList.size <= TAG_LIMIT) tagList else tagList.take(TAG_LIMIT)
                            // 标签 Chip 行（v1.17.0：原 SynonymGroupChips 随别名功能下线，
                            // 这里直接铺一排 FilterChip，行为不变：收藏模式点标签切换收藏，搜索模式点标签搜同标签）
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {   // E2：6→8
                                shownTags.forEach { t ->
                                    val selected = tagMode && t in favTags
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            if (tagMode) vm.toggleFavTag(t)
                                            else nav.navigate(Routes.search(t, "tags"))
                                        },
                                        label = {
                                            Text(t, style = MaterialTheme.typography.labelSmall)
                                        }
                                    )
                                }
                            }
                            if (tagList.size > TAG_LIMIT) {
                                Spacer(Modifier.height(4.dp))   // E3：2→4
                                TextButton(onClick = { tagsExpanded = !tagsExpanded }) {
                                    Text(
                                        if (tagsExpanded) "收起 ▲" else "展开全部 ${tagList.size} 个 ▼",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    if (downloading) {
                        item {
                            // 行间距已由 LazyColumn spacedBy(8) 承载（原 top=8dp hack 移除）
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("下载中…", style = MaterialTheme.typography.titleSmall)
                                    val p = downloadProgress
                                    if (p != null && p.total > 0) {
                                        LinearProgressIndicator(
                                            progress = { (p.done.toFloat() / p.total).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        )
                                        Text(
                                            "图片 ${p.done}/${p.total} · ${formatSpeed(p.speed)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        )
                                        Text(
                                            "正在准备…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // §1.4④：简介区（b.description 非空时显示；标题 titleSmall Bold + 正文 bodyMedium，
                    // 收起 4 行，点击/「展开」放全 —— 与标签区 TAG_LIMIT 同交互）
                    if (b.description.isNotBlank()) {
                        item {
                            var descExpanded by remember(b.id) { mutableStateOf(false) }
                            Text(
                                "简介",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                b.description.trim(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .clickable { descExpanded = !descExpanded }
                            )
                            if (b.description.length > 60) {
                                TextButton(onClick = { descExpanded = !descExpanded }) {
                                    Text(
                                        if (descExpanded) "收起 ▲" else "展开全部 ▼",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    // §1.4⑤：主阅读按钮已上移到封面信息下方。
                    item {
                        Text(
                            "章节 (${chapters.size})" +
                                if (finishedChapters > 0) " · 已读 $finishedChapters" else "",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    items(chapters, key = { it.id }, contentType = { "chapter" }) { ch ->
                        ChapterRow(ch, finished = ch.id in finishedChapterIds) {
                            nav.navigate(Routes.reader(b.id, ch.id, ch.id))
                        }
                    }
                    downloadError?.let {
                        item {
                            Text("下载错误: $it", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    // §1.4⑨：整页尾部 32dp 留白（对齐参考）
                    item {
                        Spacer(Modifier.height(32.dp))
                    }
                }
                }
            }
        }
        // §1.8：回顶按钮（右下 16dp，fade+slide 进出，firstVisibleItemIndex > 0 触发）
        BackToTopButton(
            visible = showBackTop,
            onClick = { scope.launch { listState.scrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
        }
    }

    if (showJmDialog) {
        var jm by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJmDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    val n = jm.trim().toIntOrNull()
                    if (n != null && n > 0) {
                        showJmDialog = false
                        // v7.3.1：与下载页「JM 号下载」一致改为**直达整本下载**（此前只是跳到该号详情页，
                        // 名不副实）；失败原因经 vm.download 显示在下方「下载错误」处。
                        vm.download(n)
                    }
                }) { Text("下载") }
            },
            dismissButton = { TextButton(onClick = { showJmDialog = false }) { Text("取消") } },
            title = { Text("JM 号下载") },
            text = {
                OutlinedTextField(
                    value = jm,
                    onValueChange = { jm = it.filter { c -> c.isDigit() } },
                    label = { Text("输入 JM 数字编号") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    vm.removeBook(albumId)
                    nav.popBackStack()
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") } },
            title = { Text("删除下载内容？") },
            text = {
                Text(
                    "将从本机删除该漫画的全部已下载图片与进度，同时移除书架与下载记录。" +
                            "此操作不可恢复。"
                )
            }
        )
    }
}

/**
 * 详情页骨架屏：加载时显示占位轮廓，感知上比纯转圈更快。
 * 封面 + 标题 + 作者 + 章节列表占位条。
 */
@Composable
private fun DetailSkeleton(modifier: Modifier = Modifier) {
    val baseColor = MaterialTheme.colorScheme.surfaceVariant
    LazyColumn(
        modifier = modifier.padding(horizontal = JmSpace.pageEdge, vertical = JmSpace.pageLg),   // 20261019 规范：骨架屏页边距与内容页统一 20dp
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(0.75f)   // 骨架屏封面同步 3:4 竖版
                        .clip(RoundedCornerShape(8.dp)),
                    shape = RoundedCornerShape(8.dp),
                    color = baseColor.copy(alpha = 0.4f)
                ) {}
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(24.dp),
                        shape = RoundedCornerShape(8.dp),   // E5：6→8
                        color = baseColor.copy(alpha = 0.4f)
                    ) {}
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        modifier = Modifier.width(160.dp).height(16.dp),
                        shape = RoundedCornerShape(8.dp),   // E5：6→8
                        color = baseColor.copy(alpha = 0.3f)
                    ) {}
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.width(120.dp).height(16.dp),
                        shape = RoundedCornerShape(8.dp),   // E5：6→8
                        color = baseColor.copy(alpha = 0.3f)
                    ) {}
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                shape = RoundedCornerShape(8.dp),   // E5：10→8
                color = baseColor.copy(alpha = 0.25f)
            ) {}
        }
        item {
            Surface(
                modifier = Modifier.width(120.dp).height(16.dp),
                shape = RoundedCornerShape(8.dp),   // E5：6→8
                color = baseColor.copy(alpha = 0.3f)
            ) {}
        }
        items(6, contentType = { "related" }) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(8.dp),   // E5：10→8
                color = baseColor.copy(alpha = 0.25f)
            ) {}
        }
    }
}

/**
 * 章节行（20261019 布局重构规范 §1.4⑥）：
 * tonal Card → Surface（圆角 8dp、color = surface、零 elevation），点击进阅读器；
 * 行内 padding 12dp，行间距由外层 LazyColumn spacedBy(8) 承载。
 * 参考 EpisodeItem（ComicDetailScreen.kt:727-760）：序号列不适用（JM 单话常见），保留「已读」标记。
 */
@Composable
private fun ChapterRow(ch: Chapter, finished: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                ch.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            if (finished) {
                Text(
                    "已读",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

/**
 * JM 号 chip（20261019 布局重构规范 §1.4③）：
 * secondaryContainer 底 + 6dp 圆角，labelMedium SemiBold + 复制图标 13dp，点按复制并发 Toast。
 */
@Composable
private fun JmIdChip(bookId: Int) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.clickable {
            clipboard.setText(AnnotatedString(bookId.toString()))
            Toast.makeText(context, "已复制 JM 号 $bookId", Toast.LENGTH_SHORT).show()
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "JM$bookId",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = "复制 JM 号",
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
