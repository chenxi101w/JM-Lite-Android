package com.example.jmreader.ui.downloads

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.jmreader.data.local.Download
import com.example.jmreader.ui.JmViewModelFactory
import com.example.jmreader.ui.MainScaffold
import com.example.jmreader.ui.RemoteDecodedImage
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.components.BackToTopButton
import com.example.jmreader.ui.components.EmptyState
import com.example.jmreader.ui.components.JmChip
import com.example.jmreader.ui.components.JmDownloadIcons
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.theme.jmEnter
import com.example.jmreader.ui.topLevelRouteOf
import com.example.jmreader.util.formatBytes
import com.example.jmreader.util.formatSpeed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.semantics.Role
import com.example.jmreader.ui.theme.JmShape


@Composable
fun DownloadsScreen(nav: NavController, factory: JmViewModelFactory) {
    val vm: DownloadsViewModel = viewModel(factory = factory)
    val rows by vm.rows.collectAsState()
    val ctx = LocalContext.current

    val queueOrder = remember(rows) {
        rows.filter {
            it.download.status == "DOWNLOADING" ||
                it.download.status == "QUEUED"
        }
            .sortedBy { it.download.createdAt }
            .mapIndexed { index, row ->
                row.download.bookId to (index + 1)
            }
            .toMap()
    }

    val downloadError by vm.downloadError.collectAsState()
    LaunchedEffect(downloadError) {
        downloadError?.let { message ->
            Toast.makeText(
                ctx,
                "下载失败：" + message,
                Toast.LENGTH_LONG
            ).show()
            vm.consumeDownloadError()
        }
    }

    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }

    val countAll = rows.size
    val countActive = rows.count { it.download.isActiveState() }
    val countDone = rows.count { it.download.status == "DONE" }
    val countFailed = rows.count { it.download.status == "FAILED" }

    val shown = remember(rows, filter) {
        rows.filter { row ->
            when (filter) {
                DownloadFilter.ALL -> true
                DownloadFilter.ACTIVE -> row.download.isActiveState()
                DownloadFilter.DONE -> row.download.status == "DONE"
                DownloadFilter.FAILED -> row.download.status == "FAILED"
            }
        }
    }

    val anyDownloading = rows.any { it.download.status == "DOWNLOADING" }
    val anyResumable = rows.any {
        it.download.status == "FAILED" ||
            it.download.status == DownloadsViewModel.STATUS_PAUSED
    }

    var pendingDelete by remember { mutableStateOf<Int?>(null) }
    var pendingDeleteRecord by remember { mutableStateOf<Int?>(null) }
    var pendingClearDone by remember { mutableStateOf(false) }
    var pendingClearAll by remember { mutableStateOf(false) }
    var showJmDialog by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }

    MainScaffold(
        currentRoute = topLevelRouteOf(Routes.DOWNLOADS),
        nav = nav,
        showTopBar = true,
        topBarTitle = { Text("下载") },
        fab = {},
        topBarActions = {
            IconButton(onClick = { showJmDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = "JM 号下载")
            }
            if (rows.isNotEmpty()) {
                Box {
                    IconButton(onClick = { showTopMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "批量操作")
                    }
                    DropdownMenu(
                        expanded = showTopMenu,
                        onDismissRequest = { showTopMenu = false }
                    ) {
                        if (anyDownloading) {
                            DropdownMenuItem(
                                text = { Text("全部暂停") },
                                onClick = { showTopMenu = false; vm.pauseAll() }
                            )
                        }
                        if (anyResumable) {
                            DropdownMenuItem(
                                text = { Text("全部继续") },
                                onClick = { showTopMenu = false; vm.resumeAll() }
                            )
                        }
                        if (countDone > 0) {
                            DropdownMenuItem(
                                text = { Text("清理已完成记录") },
                                onClick = { showTopMenu = false; pendingClearDone = true }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("清空下载历史", color = MaterialTheme.colorScheme.error) },
                            onClick = { showTopMenu = false; pendingClearAll = true }
                        )
                    }
                }
            }
        }
    ) { padding ->
        val listState = rememberLazyListState()
        val scope = rememberCoroutineScope()
        val showBackTop by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 0 }
        }

        var entranceOn by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(600)
            entranceOn = false
        }

        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (rows.isNotEmpty()) {
                FilterRow(
                    filter = filter,
                    counts = listOf(countAll, countActive, countDone, countFailed),
                    onSelect = { filter = it }
                )
                ActiveSummaryBar(vm = vm)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when {
                    rows.isEmpty() -> EmptyState(
                        icon = JmDownloadIcons.Done,
                        title = "还没有下载任务",
                        hint = "在发现页找到喜欢的漫画，或直接用 JM 号下载",
                        actionLabel = "用 JM 号下载",
                        action = { showJmDialog = true }
                    )

                    shown.isEmpty() -> EmptyState(
                        icon = JmDownloadIcons.Done,
                        title = emptyTitleOf(filter),
                        hint = "换个分段看看，任务并没有被删除",
                        actionLabel = "查看全部",
                        action = { filter = DownloadFilter.ALL }
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = JmSpace.lg,
                            vertical = JmSpace.md
                        )
                    ) {
                        itemsIndexed(
                            items = shown,
                            key = { _, row -> row.download.bookId },
                            contentType = { _, _ -> "download-row" }
                        ) { index, row ->
                            Box(Modifier.jmEnter(index, entranceOn)) {
                                DownloadRow(
                                    row = row,
                                    vm = vm,
                                    queuePos = queueOrder[row.download.bookId],
                                    onPause = { vm.pause(row.download.bookId) },
                                    onResume = { vm.resume(row.download.bookId) },
                                    onDeleteContent = {
                                        pendingDelete = row.download.bookId
                                    },
                                    onDeleteRecord = {
                                        pendingDeleteRecord = row.download.bookId
                                    },
                                    onOpenDetail = {
                                        nav.navigate(Routes.detail(row.download.bookId, row.local))
                                    }
                                )
                            }
                        }
                    }
                }

                if (shown.isNotEmpty()) {
                    BackToTopButton(
                        visible = showBackTop,
                        onClick = {
                            scope.launch { listState.scrollToItem(0) }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(JmSpace.lg)
                    )
                }
            }
        }
    }

    pendingDelete?.let { bookId ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = JmShape.categoryCard,
            confirmButton = {
                JmDialogButton(
                    text = "取消并删除",
                    onClick = {
                        vm.cancelAndDelete(bookId)
                        pendingDelete = null
                    }
                )
            },
            dismissButton = {
                JmDialogButton(
                    text = "保留",
                    onClick = { pendingDelete = null }
                )
            },
            title = { Text("取消并删除内容？") },
            text = {
                Text(
                    "将停止该漫画的下载（若仍在进行）并从本机删除已下载的内容，" +
                        "同时移除下载记录。此操作不可恢复。"
                )
            }
        )
    }

    pendingDeleteRecord?.let { bookId ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRecord = null },
            shape = JmShape.categoryCard,
            confirmButton = {
                JmDialogButton(
                    text = "删除记录",
                    onClick = {
                        vm.deleteRecord(bookId)
                        pendingDeleteRecord = null
                    }
                )
            },
            dismissButton = {
                JmDialogButton(
                    text = "取消",
                    onClick = { pendingDeleteRecord = null }
                )
            },
            title = { Text("删除这条下载记录？") },
            text = {
                Text("只从「下载管理」列表移除，已下载到本机的漫画仍可在书架离线阅读。")
            }
        )
    }

    if (pendingClearDone) {
        AlertDialog(
            onDismissRequest = { pendingClearDone = false },
            shape = JmShape.categoryCard,
            confirmButton = {
                JmDialogButton(
                    text = "清理",
                    onClick = {
                        vm.clearFinished()
                        pendingClearDone = false
                    }
                )
            },
            dismissButton = {
                JmDialogButton(
                    text = "取消",
                    onClick = { pendingClearDone = false }
                )
            },
            title = { Text("清理已完成？") },
            text = {
                Text(
                    "将移除 " + countDone +
                        " 条已完成记录，已下载的内容与书架不受影响。"
                )
            }
        )
    }

    if (pendingClearAll) {
        AlertDialog(
            onDismissRequest = { pendingClearAll = false },
            shape = JmShape.categoryCard,
            confirmButton = {
                JmDialogButton(
                    text = "清空",
                    onClick = {
                        vm.clearAllRecords()
                        pendingClearAll = false
                    }
                )
            },
            dismissButton = {
                JmDialogButton(
                    text = "取消",
                    onClick = { pendingClearAll = false }
                )
            },
            title = { Text("清空下载历史？") },
            text = {
                Text("将清空「下载管理」里的全部记录，本地书架与已下载内容不受影响。")
            }
        )
    }

    if (showJmDialog) {
        var jm by remember { mutableStateOf("") }
        var invalid by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showJmDialog = false },
            shape = JmShape.categoryCard,
            confirmButton = {
                JmDialogButton(
                    text = "下载",
                    onClick = {
                        val number = jm.trim().toIntOrNull()
                        if (number != null && number > 0) {
                            showJmDialog = false
                            vm.startDownload(number) {
                                Toast.makeText(ctx, "JM$number 已下载完成，已跳过", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            invalid = true
                        }
                    }
                )
            },
            dismissButton = {
                JmDialogButton(
                    text = "取消",
                    onClick = { showJmDialog = false }
                )
            },
            title = { Text("JM 号下载") },
            text = {
                Column {
                    OutlinedTextField(
                        value = jm,
                        onValueChange = {
                            jm = it.filter { character -> character.isDigit() }
                            invalid = false
                        },
                        label = { Text("输入 JM 数字编号") },
                        singleLine = true,
                        isError = invalid,
                        shape = JmShape.categoryCard,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (invalid) {
                        Text(
                            text = "请输入有效的 JM 数字编号",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = JmSpace.xs)
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun JmDialogButton(
    text: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        shape = JmShape.categoryCard,
        contentPadding = PaddingValues(
            horizontal = JmSpace.md,
            vertical = JmSpace.xs
        )
    ) {
        Text(text)
    }
}

@Composable
private fun FilterRow(
    filter: DownloadFilter,
    counts: List<Int>,
    onSelect: (DownloadFilter) -> Unit
) {
    val filters = listOf(
        DownloadFilter.ALL to "全部",
        DownloadFilter.ACTIVE to "下载",
        DownloadFilter.DONE to "完成",
        DownloadFilter.FAILED to "失败"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = JmSpace.xl),
        horizontalArrangement = Arrangement.spacedBy(JmSpace.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        filters.forEachIndexed { index, (value, label) ->
            val selected = filter == value
            Column(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(value) }
                    )
                    .padding(top = JmSpace.md),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.width(JmSpace.xs))
                    Text(
                        text = counts[index].toString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Spacer(Modifier.height(JmSpace.sm))
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(3.dp)
                        .clip(JmShape.pill)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                )
            }
        }
    }
}

@Composable
private fun ActiveSummaryBar(vm: DownloadsViewModel) {
    val summary by remember { vm.summary() }
        .collectAsState(initial = DownloadsViewModel.Summary())

    if (
        summary.activeCount == 0 &&
        summary.queuedCount == 0 &&
        summary.pausedCount == 0
    ) {
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = JmSpace.lg, vertical = JmSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = buildString {
                append(summary.activeCount)
                append(" 本下载中")
                if (summary.queuedCount > 0) {
                    append(" · 排队 ")
                    append(summary.queuedCount)
                }
                if (summary.pausedCount > 0) {
                    append(" · 暂停 ")
                    append(summary.pausedCount)
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = listOfNotNull(
                summary.speedBps.takeIf { it > 0f }?.let { formatSpeed(it) },
                summary.etaSeconds?.takeIf { it > 0L }?.let { "约 " + formatEta(it) }
            ).joinToString(" · ").ifEmpty { "连接中…" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DownloadRow(
    row: DownloadsViewModel.Row,
    vm: DownloadsViewModel,
    queuePos: Int?,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDeleteContent: () -> Unit,
    onDeleteRecord: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val download = row.download

    val progress = remember(download.bookId) {
        vm.progressFor(download.bookId)
    }
        .collectAsState(initial = null)
        .value

    val targetFraction = when {
        download.status == "DONE" -> 1f
        progress != null && progress.total > 0 -> {
            (progress.done.toFloat() / progress.total).coerceIn(0f, 1f)
        }
        else -> 0f
    }

    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(
            durationMillis = 180,
            easing = LinearEasing
        ),
        label = "download-progress"
    )

    // v2 视觉：统一中性卡片底，状态改用小面积 accent 表达，消除四种大色块的花屏感
    val contentColor = MaterialTheme.colorScheme.onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant

    val titleColor = if (!row.local) {
        MaterialTheme.colorScheme.error
    } else {
        contentColor
    }

    val progressTone = when (download.status) {
        "DONE" -> DownloadProgressTone.Done
        "FAILED" -> DownloadProgressTone.Failed
        "QUEUED" -> DownloadProgressTone.Queued
        DownloadsViewModel.STATUS_PAUSED -> DownloadProgressTone.Paused
        else -> DownloadProgressTone.Active
    }

    var menuOpen by remember(download.bookId) {
        mutableStateOf(false)
    }
    var showFailure by remember(download.bookId) {
        mutableStateOf(false)
    }

    val metaLine = remember(row.author) {
        row.author.trim()
    }

    val infoLine = when (download.status) {
        "DOWNLOADING" -> buildString {
            if (progress != null && progress.total > 0) {
                if (progress.chaptersTotal > 0) {
                    append("章节 ")
                    append(progress.chapters)
                    append("/")
                    append(progress.chaptersTotal)
                    append(" · ")
                }

                append("图片 ")
                append(progress.done)
                append("/")
                append(progress.total)

                if (progress.speed > 0f) {
                    append(" · ")
                    append(formatSpeed(progress.speed))
                }
            } else {
                append("准备中…")
            }

            if (
                (progress?.chaptersTotal ?: 0) <= 0 &&
                download.progress > 0 &&
                download.total > 0
            ) {
                append(" · 章节 ")
                append(download.progress)
                append("/")
                append(download.total)
            }
        }

        DownloadsViewModel.STATUS_PAUSED -> {
            if (progress != null && progress.total > 0) {
                "已暂停 · " + progress.done + "/" + progress.total + " 张"
            } else {
                "已暂停"
            }
        }

        "QUEUED" -> {
            if (queuePos != null) {
                "排队中（队列第 " + queuePos + " 位）"
            } else {
                "排队中…"
            }
        }

        "DONE" -> "已下载到本地"

        "FAILED" -> "下载失败 · 原因可在更多菜单查看"

        else -> download.status
    }

    val showProgress = download.status != "QUEUED" &&
        download.status != "DONE" &&
        (fraction > 0.001f || download.status == "FAILED")

    Box {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = JmShape.categoryCard,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(JmSpace.lg)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .width(64.dp)
                            .height(86.dp)
                            .clip(JmShape.thumb)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        if (row.coverUrl.isNotBlank()) {
                            RemoteDecodedImage(
                                imgUrl = row.coverUrl,
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = null
                            )
                        } else {
                            Text(
                                text = "JM",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.width(JmSpace.md))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = titleColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "更多操作",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (metaLine.isNotEmpty()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = JmSpace.xs)
                            )
                        }

                        Text(
                            text = infoLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (download.status == "FAILED") {
                                MaterialTheme.colorScheme.error
                            } else {
                                secondaryColor
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = JmSpace.xs)
                        )

                        if (showProgress) {
                            Spacer(Modifier.height(JmSpace.sm))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DownloadProgressBar(
                                    fraction = fraction,
                                    tone = progressTone,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(JmSpace.sm))
                                Text(
                                    text = "${(fraction * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryColor,
                                    modifier = Modifier.widthIn(min = 40.dp),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                                )
                            }
                        }

                        if (download.status == "DONE" && !row.local) {
                            Text(
                                text = "已不在本地，可重新下载",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = JmSpace.xs)
                            )
                        }
                    }
                }

                when (download.status) {
                    "DOWNLOADING" -> DownloadPrimaryAction("暂停", onPause)
                    "QUEUED" -> DownloadPrimaryAction("移出队列", onPause)
                    DownloadsViewModel.STATUS_PAUSED -> DownloadPrimaryAction("继续", onResume)
                    "DONE" -> if (row.local) {
                        DownloadPrimaryAction("阅读", onOpenDetail)
                    } else {
                        DownloadPrimaryAction("重新下载", onResume)
                    }
                    "FAILED" -> DownloadPrimaryAction("重试", onResume)
                }
            }
        }

        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            shape = JmShape.categoryCard
        ) {
            if (download.status == "FAILED") {
                DropdownMenuItem(
                    text = { Text("查看失败原因") },
                    onClick = {
                        menuOpen = false
                        showFailure = true
                    }
                )
            }

            if (download.status == "DONE") {
                DropdownMenuItem(
                    text = { Text("重新下载") },
                    onClick = {
                        menuOpen = false
                        onResume()
                    }
                )
            }

            DropdownMenuItem(
                text = { Text("删除记录（保留本地内容）") },
                onClick = {
                    menuOpen = false
                    onDeleteRecord()
                }
            )

            DropdownMenuItem(
                text = { Text("取消并删除内容") },
                onClick = {
                    menuOpen = false
                    onDeleteContent()
                }
            )
        }

        if (showFailure) {
            val realReason = progress?.error.orEmpty()
            val errorKind = progress?.errorKind.orEmpty()

            AlertDialog(
                onDismissRequest = { showFailure = false },
                shape = JmShape.categoryCard,
                confirmButton = {
                    JmDialogButton(
                        text = if (errorKind == "fatal") "仍然重试" else "重试",
                        onClick = {
                            showFailure = false
                            onResume()
                        }
                    )
                },
                dismissButton = {
                    JmDialogButton(
                        text = "关闭",
                        onClick = { showFailure = false }
                    )
                },
                title = { Text("为什么失败？") },
                text = {
                    Text(
                        if (realReason.isNotBlank()) {
                            buildString {
                                append("真实原因：")
                                append(realReason)
                                append("\n\n")
                                append(
                                    when (errorKind) {
                                        "fatal" ->
                                            "这类是源站已删除或鉴权失败（404/410/401/403），" +
                                                "换线路也没用——重试大概率还是同样结果，" +
                                                "建议换个源、或删掉这一条。"

                                        "retryable" ->
                                            "这类是网络或服务端的临时错误。点「重试」会断点续传：" +
                                                "已经下好的图会跳过，不会从头再下。"

                                        else ->
                                            "点「重试」会断点续传：" +
                                                "已经下好的图会跳过，不会从头再下。"
                                    }
                                )
                            }
                        } else {
                            "这一条没有留下错误文本（进度文件可能已被下一次下载覆盖）。" +
                                "按经验通常是三类：\n" +
                                "① 线路不可用或正在切换；\n" +
                                "② 网络中断、代理/加速器失效；\n" +
                                "③ 源站限流或该章节图片已被删除。\n\n" +
                                "点「重试」会断点续传：已经下好的图会跳过，不会从头再下。"
                        }
                    )
                }
            )
        }
    }
}

@Composable
private fun DownloadPrimaryAction(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = JmSpace.xs),
        horizontalArrangement = Arrangement.End
    ) {
        TextButton(
            onClick = onClick,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 84.dp),
            shape = JmShape.categoryCard,
            contentPadding = PaddingValues(
                horizontal = JmSpace.md,
                vertical = JmSpace.xs
            )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

private enum class DownloadProgressTone {
    Active,
    Done,
    Failed,
    Queued,
    Paused
}

@Composable
private fun DownloadProgressBar(
    fraction: Float,
    tone: DownloadProgressTone,
    modifier: Modifier = Modifier
) {
    val safeFraction = fraction.coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.outlineVariant

    val progressColor = when (tone) {
        DownloadProgressTone.Active -> MaterialTheme.colorScheme.primary
        DownloadProgressTone.Done -> MaterialTheme.colorScheme.tertiary
        DownloadProgressTone.Failed -> MaterialTheme.colorScheme.error
        DownloadProgressTone.Queued -> MaterialTheme.colorScheme.outline
        DownloadProgressTone.Paused -> MaterialTheme.colorScheme.secondary
    }
    // v2：进度条改同色系渐变（浅→深），取代死板纯色条
    val progressBrush = Brush.linearGradient(
        colors = listOf(progressColor.copy(alpha = 0.68f), progressColor)
    )

    Box(
        modifier = modifier
            .height(4.dp)
            .clip(JmShape.pill)
            .background(trackColor)
    ) {
        if (safeFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(safeFraction)
                    .background(progressBrush)
            )
        }
    }
}

private fun Download.isActiveState(): Boolean =
    status == "DOWNLOADING" || status == "QUEUED" || status == DownloadsViewModel.STATUS_PAUSED

private fun emptyTitleOf(filter: DownloadFilter): String = when (filter) {
    DownloadFilter.ACTIVE -> "没有进行中的下载"
    DownloadFilter.DONE -> "还没有已完成的下载"
    DownloadFilter.FAILED -> "没有失败的下载"
    DownloadFilter.ALL -> "暂无下载任务"
}

// ═══════════════════════════════════════════════════════════════
// 分段 + 总览 + 批量
// ═══════════════════════════════════════════════════════════════

private fun formatEta(seconds: Long): String = when {
    seconds <= 0L -> "0 秒"
    seconds < 60L -> seconds.toString() + " 秒"
    seconds < 3600L -> (seconds / 60L).toString() + " 分 " + (seconds % 60L).toString() + " 秒"
    else -> (seconds / 3600L).toString() + " 小时 " + ((seconds % 3600L) / 60L).toString() + " 分"
}
