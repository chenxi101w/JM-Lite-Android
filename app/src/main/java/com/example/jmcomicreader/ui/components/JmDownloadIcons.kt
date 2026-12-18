package com.example.jmreader.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 下载相关图标的**唯一来源**。
 *
 * 之前同一个「下载」在三个地方三种画法：
 * 卡片角标用 `Outlined.Download`（光秃秃的向下箭头）、
 * 详情页顶栏用 `Filled.Download`（实心，跟「已下载」撞脸）、
 * 下载页空态用 `CloudDownload`；「已下载」又复用实心 Download，
 * 完全看不出「已经在本地了」。
 *
 * 现在统一成一套语义：
 *  · 未下载 → 托盘 + 下箭头（明确「存到本地」）
 *  · 已下载 → 托盘 + 勾（DownloadDone，一眼区分）
 *  · 下载中 → 不画图标，画进度环（见调用处）
 *  · 续下/重下 → Refresh
 */
object JmDownloadIcons {
    /** 未下载：箭头落入托盘。 */
    val Idle: ImageVector = Icons.Outlined.FileDownload

    /** 已下载：托盘 + 勾。 */
    val Done: ImageVector = Icons.Filled.DownloadDone

    /** 重新下载 / 继续下载。 */
    val Retry: ImageVector = Icons.Filled.Refresh

    /** 下载页空态（比 Idle 更"大场景"的云+箭头，线框风格与 Idle 一致）。 */
    val Empty: ImageVector = Icons.Outlined.CloudDownload
}
