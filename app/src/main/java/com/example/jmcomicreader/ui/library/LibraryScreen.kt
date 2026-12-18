package com.example.jmreader.ui.library

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import com.example.jmreader.ui.JmViewModelFactory
import com.example.jmreader.ui.LocalBottomBarInset
import com.example.jmreader.ui.MainScaffold
import com.example.jmreader.ui.Routes
import com.example.jmreader.ui.components.BackToTopButton
import com.example.jmreader.ui.components.ComicGrid
import com.example.jmreader.ui.components.EmptyState
import com.example.jmreader.ui.theme.JmSpace
import com.example.jmreader.ui.topLevelRouteOf
import kotlinx.coroutines.launch

/**
 * 轻量版书架页：阅读（点卡片）+ 删除。
 * v1.0.0 保留「看完」分区：未看完在前、看完沉底带「已看完」分隔线。
 *
 * v1.11.0 批量删除：
 *  - 长按卡片 → 进入多选模式（首本选中），点卡片 = 切换选中（不再导航）；
 *  - 顶部工具栏：已选 N 本 + 「全选 / 未读 / 已读」一键勾选 + ✕ 退出；
 *    已读 = read_progress 有记录（打开过阅读器），未读 = 下载了但没打开过；
 *  - 「删除所选」走确认弹窗，语义与单本删除相同 = 彻底删除（本地文件 + 记录，不可恢复）。
 */
@Composable
fun LibraryScreen(nav: NavController, factory: JmViewModelFactory, vm: LibraryViewModel = viewModel(factory = factory)) {
    val books by vm.displayBooks.collectAsState()
    val cols by vm.bookshelfColumns.collectAsState()
    // v1.11.0 多选状态
    val selectionMode by vm.selectionMode.collectAsState()
    val selectedIds by vm.selectedIds.collectAsState()

    val scope = rememberCoroutineScope()
    var navigating by remember { mutableStateOf(false) }
    // 单本删除目标（多选模式外：点卡片上的删除按钮）
    var deleteTarget by remember { mutableStateOf<com.example.jmreader.data.local.Book?>(null) }
    // v1.11.0 批量删除确认
    var showBatchConfirm by remember { mutableStateOf(false) }

    MainScaffold(
        currentRoute = topLevelRouteOf(Routes.LIBRARY),
        nav = nav,
        showTopBar = false,

    ) { padding ->
        // 20261019 规范 §1.3：页边距/标题头**归网格**（ComicGrid contentPadding + header 槽位），
        // 外层 Column 不再加 padding —— 滚动到边缘时卡片不被裁（参考模式）。
        // 回顶按钮需要监听网格滚动。
        val gridState = rememberLazyGridState()
        val showBackTop by remember { derivedStateOf { gridState.firstVisibleItemIndex > 0 } }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (selectionMode) {
                SelectionToolbar(
                    selectedCount = selectedIds.size,
                    onAll = { vm.selectByRead(null) },
                    onExit = { vm.clearSelection() },
                    modifier = Modifier.padding(horizontal = JmSpace.pageEdge)
                )
                if (selectedIds.isNotEmpty()) {
                    Spacer(Modifier.height(JmSpace.sm))
                    Button(
                        onClick = { showBatchConfirm = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = JmSpace.pageEdge)
                    ) {
                        Text("删除所选（${selectedIds.size} 本）")
                    }
                }
                Spacer(Modifier.height(JmSpace.sm))
            }
            if (books.isEmpty()) {
                // 视觉规范 L3：空态换 EmptyState 组件 + 「去首页」入口
                // 空态时标题头保持可见（对齐参考：头部永远在）
                LibraryHeader(
                    bookCount = 0,
                    onOpenDownloads = { nav.navigate(Routes.DOWNLOADS) },
                    modifier = Modifier.padding(horizontal = JmSpace.pageEdge)
                )
                EmptyState(
                    icon = Icons.Filled.MenuBook,
                    title = "书架还是空的",
                    hint = "去首页找找想看的吧",
                    actionLabel = "去首页",
                    action = {
                        nav.navigate(Routes.SEARCH) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            } else {
                val finishedIds = remember(books) { books.filter { it.finished == 1 }.map { it.id }.toSet() }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    ComicGrid(
                        books = books,
                        onBookClick = { book ->
                            if (selectionMode) {
                                vm.toggleSelect(book)   // v1.11.0：多选中点击 = 切换选中
                            } else if (!navigating) {
                                navigating = true
                                scope.launch {
                                    try {
                                        val r = vm.openRouteFor(book)
                                        if (r != null) nav.navigate(r) { launchSingleTop = true }
                                        else Toast.makeText(nav.context, "获取章节失败，请稍后重试", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        navigating = false
                                    }
                                }
                            }
                        },
                        // v1.11.0：长按 = 进入多选模式（此前长按是弹单本删除确认）
                        onBookLongClick = { book -> if (!selectionMode) vm.enterSelection(book) },
                        columns = cols,
                        modifier = Modifier.fillMaxSize(),
                        state = gridState,
                        // 20261019 规范 §1.3②：「书架」标题头作为网格第一项，随内容滚走
                        header = {
                            LibraryHeader(
                                bookCount = books.size,
                                onOpenDownloads = { nav.navigate(Routes.DOWNLOADS) },
                                modifier = Modifier
                            )
                        },
                        contentPadding = PaddingValues(
                            start = JmSpace.pageEdge,
                            end = JmSpace.pageEdge,
                            // v2.0.8：底栏玻璃要透出内容，网格底部留出栏高。
                            bottom = LocalBottomBarInset.current
                        ),
                        finishedIds = finishedIds,
                        // v1.11.0：多选模式下隐藏卡片上的删除小按钮，避免干扰勾选
                        onDelete = if (selectionMode) null else { book -> deleteTarget = book },
                        // v1.11.0：多选态透传（卡片主色描边高亮）
                        selectionMode = selectionMode,
                        selectedIds = selectedIds,
                        // 动效规范 §2.7③：书架网格打开条目进场
                        entrance = true
                    )
                    // 20261019 规范 §1.8：书架网格挂回顶按钮（右下 16dp）
                    BackToTopButton(
                        visible = showBackTop,
                        onClick = { scope.launch { gridState.scrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                    )
                }
            }
        }
    }

    // ── 单本删除确认（v1.2.3）─────────────────────────────────────
    // 删除 = 彻底删除（本地文件 + 记录，不可恢复），因此必须二次确认并写明范围。
    deleteTarget?.let { b ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除《${b.title}》？") },
            text = {
                Text(
                    if (b.savedDir.isNotBlank())
                        "将删除已下载的本地文件，以及下载记录与阅读进度。**此操作不可恢复**。"
                    else
                        "将从书架移除这本漫画，并清除其阅读进度记录。**此操作不可恢复**。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.removeBook(b.id)
                    deleteTarget = null
                    Toast.makeText(nav.context, "已删除", Toast.LENGTH_SHORT).show()
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            }
        )
    }

    // ── 批量删除确认（v1.11.0）────────────────────────────────────
    if (showBatchConfirm) {
        AlertDialog(
            onDismissRequest = { showBatchConfirm = false },
            title = { Text("删除所选 ${selectedIds.size} 本？") },
            text = {
                Text("将删除这些漫画的本地文件，并清除书架记录与阅读进度。此操作无法恢复。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showBatchConfirm = false
                    vm.removeSelected { ok, total ->
                        Toast.makeText(
                            nav.context,
                            if (ok == total) "已删除 $ok 本" else "已删除 $ok/$total 本",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchConfirm = false }) { Text("取消") }
            }
        )
    }
}

/** 多选模式工具栏：已选计数 + 全选/未读/已读 + 退出（v1.11.0）。 */
@Composable
private fun SelectionToolbar(
    selectedCount: Int,
    onAll: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "已选 $selectedCount 本",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAll) { Text("全选") }
        Spacer(Modifier.width(4.dp))   // L4：2→4（栅格）
        IconButton(onClick = onExit) {
            Icon(Icons.Filled.Close, contentDescription = "退出多选")
        }
    }
}

/**
 * 书架标题头（20261019 布局重构规范 §1.3②）：
 * titleLarge Bold「书架」+ 右侧 bodySmall「共 N 本」计数（对齐参考 FavoritesScreen 头部）。
 * 在网格里作为第一项随内容滚走；空态时由页面单独铺一份保持可见。
 */
@Composable
private fun LibraryHeader(
    bookCount: Int,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "书架",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onOpenDownloads) {
            Icon(
                Icons.Filled.CloudDownload,
                contentDescription = "下载管理"
            )
        }
        Text(
            "共 $bookCount 本",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
