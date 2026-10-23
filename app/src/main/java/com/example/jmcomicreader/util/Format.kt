package com.example.jmreader.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 用户数据占用（字节）：App 私有目录中**排除缓存目录与漫画本体目录**的部分。
 *
 * v2.0.2：两个设置页原来各自 `dataDir.walkTopDown()` 全量遍历 ——
 * 会把 256MB Coil 缓存 / 图片缓存算进「用户数据」（与「漫画本体占用」重复统计），
 * 而且每次进设置页都要遍历上万个文件。这里统一收口并剪掉两个大目录。
 */
suspend fun computeUserDataBytes(context: Context): Long = withContext(Dispatchers.IO) {
    val cachePath = context.cacheDir.absolutePath
    val comicPath = (context.getExternalFilesDir("DownloadedComics")
        ?: File(context.filesDir, "DownloadedComics")).absolutePath
    runCatching {
        context.dataDir.walkTopDown()
            .onEnter { dir ->
                val p = dir.absolutePath
                p != cachePath && p != comicPath
            }
            .filter { it.isFile }
            .sumOf { it.length() }
    }.getOrDefault(0L)
}

/** 把字节数格式化为可读字符串（B / KB / MB / GB）。 */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return if (i == 0) "$bytes ${units[i]}" else "%.1f %s".format(value, units[i])
}

/** 把字节/秒 格式化为下载速度字符串（如 "1.2 MB/s"）。 */
fun formatSpeed(bytesPerSec: Float): String {
    if (bytesPerSec <= 0f) return "0 B/s"
    return "${formatBytes(bytesPerSec.toLong())}/s"
}
