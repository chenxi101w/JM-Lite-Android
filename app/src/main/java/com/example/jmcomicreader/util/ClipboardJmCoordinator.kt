package com.example.jmreader.util

import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.jmreader.data.repository.JmRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 剪贴板识别与去重（JM-12）。
 *
 * 触发时机由 [com.example.jmreader.MainActivity] 的窗口焦点回调给出：
 * 只有 App 已在前台、窗口重新获得焦点时才读一次；不注册剪贴板监听、不后台读取。
 * 去重只保存原文 SHA-256 前 16 字节的十六进制，不保存剪贴板原文。
 */
class ClipboardJmCoordinator(
    context: Context,
    private val repo: JmRepository,
) {
    private val appContext = context.applicationContext
    private val prefs =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checking = AtomicBoolean(false)

    private val _prompt = MutableStateFlow<Prompt?>(null)
    val prompt: StateFlow<Prompt?> = _prompt.asStateFlow()

    private val _messages = MutableStateFlow<String?>(null)
    val messages: StateFlow<String?> = _messages.asStateFlow()

    /** 一次待用户确认的剪贴板候选；ids 最多 5 个。 */
    data class Prompt(
        val ids: List<Int>,
        val explicit: Boolean,
        val truncated: Boolean,
    )

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) requestCheck()
    }

    /** 用户在设置里切换识别方式后立即按新模式检查一次（仍只在 App 前台时）。 */
    fun onModeChanged() {
        requestCheck()
    }

    private fun requestCheck() {
        if (!checking.compareAndSet(false, true)) return
        scope.launch {
            try {
                runCatching { checkClipboard() }
                    .onFailure { Log.w(TAG, "剪贴板识别失败（已忽略）", it) }
            } finally {
                checking.set(false)
            }
        }
    }

    fun dismissPrompt() {
        _prompt.value = null
    }

    fun consumeMessage() {
        _messages.value = null
    }

    private suspend fun checkClipboard() {
        val mode = repo.getConfig(KEY_MODE)?.takeIf { it in MODES } ?: MODE_SMART
        if (mode == MODE_OFF) return

        // API 26+ 的时间戳在读取正文前就能判断是不是同一份剪贴板，
        // 避免每次窗口获焦都调用 primaryClip、触发系统的「已读取剪贴板」提示。
        val timestamp = clipTimestamp()
        if (timestamp > 0L && timestamp == prefs.getLong(KEY_LAST_TIMESTAMP, 0L)) return

        val text = readPrimaryClipText() ?: return
        if (text.isBlank()) return
        val hash = hash(text) ?: return
        // 同一内容只处理一次；用户复制了新内容才会再次识别。
        if (hash == prefs.getString(KEY_LAST_HASH, null)) {
            saveSeen(hash, timestamp)
            return
        }
        // 无关文本也记 hash/时间戳：同一份快递单号、日期不必在每次切回时重复解析。
        saveSeen(hash, timestamp)

        val result = ClipboardJmDetector.extract(text)
        if (result.candidates.isEmpty()) return

        val pending = result.candidates.filterNot { repo.isDownloadComplete(it) }
        if (pending.isEmpty()) {
            _messages.value = "剪贴板里的漫画已下载完成，无需重复下载"
            return
        }
        if (result.truncated) {
            _messages.value = "识别到多个编号，先展示前 5 个"
        }

        val shouldAsk = mode == MODE_ASK ||
            (mode == MODE_SMART && (!result.explicit || pending.size > 1)) ||
            // 自动模式下多候选仍需用户勾选，避免一次误下多本。
            pending.size > 1
        if (shouldAsk) {
            _prompt.value = Prompt(pending, result.explicit, result.truncated)
        } else {
            enqueue(pending)
        }
    }

    fun confirm(ids: List<Int>) {
        val selected = ids.distinct()
        _prompt.value = null
        if (selected.isEmpty()) return
        scope.launch { enqueue(selected) }
    }

    private suspend fun enqueue(ids: List<Int>) {
        var queued = 0
        var done = 0
        for (id in ids) {
            val r = runCatching { repo.downloadAlbum(id) }.getOrNull() ?: continue
            when (r) {
                com.example.jmreader.data.repository.DownloadStartResult.QUEUED -> queued++
                com.example.jmreader.data.repository.DownloadStartResult.ALREADY_DONE -> done++
            }
        }
        _messages.value = when {
            queued > 0 && done > 0 -> "已加入 $queued 个下载任务；$done 本已完成"
            queued > 0 -> "已加入 $queued 个下载任务"
            done > 0 -> "选中的漫画均已下载完成"
            else -> "加入下载队列失败，请稍后重试"
        }
    }

    private fun readPrimaryClipText(): String? {
        val manager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return null
        // Android 10+ 只有前台应用能读；窗口焦点回调触发时满足该条件。
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        val item = clip.getItemAt(0) ?: return null
        return item.coerceToText(appContext)?.toString()
    }

    private fun clipTimestamp(): Long {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return 0L
        val manager = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return 0L
        return runCatching { manager.primaryClipDescription?.timestamp ?: 0L }.getOrDefault(0L)
    }

    private fun saveSeen(hash: String, timestamp: Long) {
        prefs.edit().apply {
            putString(KEY_LAST_HASH, hash)
            if (timestamp > 0L) putLong(KEY_LAST_TIMESTAMP, timestamp)
        }.apply()
    }

    private fun hash(text: String): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        digest.take(16).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        private const val TAG = "ClipboardJm"
        private const val PREFS_NAME = "jmcomic_prefs"
        private const val KEY_LAST_HASH = "last_clip_jm_hash"
        private const val KEY_LAST_TIMESTAMP = "last_clip_jm_timestamp"

        const val KEY_MODE = "clipboard_download_mode"
        const val MODE_SMART = "smart"
        const val MODE_ASK = "ask"
        const val MODE_AUTO = "auto"
        const val MODE_OFF = "off"
        private val MODES = setOf(MODE_SMART, MODE_ASK, MODE_AUTO, MODE_OFF)
    }
}
