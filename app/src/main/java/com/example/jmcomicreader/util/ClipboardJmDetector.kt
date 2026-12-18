package com.example.jmreader.util

import java.text.Normalizer

/**
 * 剪贴板文本中的 JM 编号识别（JM-12）。
 *
 * 规则与 `docs/前端/页面迭代/下载页/2026-12-17-剪贴板下载/clipboard-rules.mjs`
 * 及 17 条 Node 断言保持一致；改规则时两边同步。
 *
 * 刻意保守：只认 5~10 位数字；日期（yyyyMMdd）和「第 12 话」上下文排除；
 * 显式 JM 号 / 专辑链接优先，一旦出现就不再把正文里的其它裸数字当候选。
 * 本类不接触剪贴板、不保存原文，由调用方决定何时读取与如何去重。
 */
object ClipboardJmDetector {

    data class Result(
        val candidates: List<Int>,
        /** true = 来自 JM 前缀、「JM 号」或 /album/ 链接，不是正文裸数字。 */
        val explicit: Boolean,
        /** 候选超过 5 个时只展示前 5 个，true 表示还有更多。 */
        val truncated: Boolean,
    )

    private const val MAX_INPUT_CHARS = 20_000
    private const val MAX_CANDIDATES = 5

    private val DATE_LIKE = Regex("""^(?:19|20)\d{6}$""")
    private val DIGITS = Regex("""^\d{5,10}$""")
    private val ALBUM_LINK =
        Regex("""(?:https?://)?[^\s]*?/album/(\d{5,10})(?:[/?#\s]|$)""", RegexOption.IGNORE_CASE)
    private val JM_PREFIX =
        Regex("""\bJM[\s\-_:：#]*(\d{5,10})\b""", RegexOption.IGNORE_CASE)
    private val JM_LABEL =
        Regex("""(?:JM|禁漫)\s*号\s*[:：]?\s*(\d{5,10})""", RegexOption.IGNORE_CASE)
    private val BARE_NUMBER = Regex("""(?<!\d)(\d{5,10})(?!\d)""")

    fun extract(input: CharSequence?): Result {
        val text = normalize(input).take(MAX_INPUT_CHARS)
        if (text.isBlank()) return Result(emptyList(), explicit = false, truncated = false)

        // 保持出现顺序并去重；同一个号先以显式形式出现时，显式标记不被后续裸数字覆盖。
        val found = LinkedHashMap<Int, Boolean>()
        fun add(raw: String, explicit: Boolean) {
            val id = validId(raw) ?: return
            found[id] = found[id] == true || explicit
        }

        for (match in ALBUM_LINK.findAll(text)) add(match.groupValues[1], true)
        for (match in JM_PREFIX.findAll(text)) add(match.groupValues[1], true)
        for (match in JM_LABEL.findAll(text)) add(match.groupValues[1], true)

        if (found.isNotEmpty()) {
            return Result(
                candidates = found.keys.take(MAX_CANDIDATES),
                explicit = true,
                truncated = found.size > MAX_CANDIDATES,
            )
        }

        for (match in BARE_NUMBER.findAll(text)) {
            val range = match.groups[1]?.range ?: continue
            if (isEpisodeContext(text, range.first, range.last + 1)) continue
            add(match.groupValues[1], false)
        }
        return Result(
            candidates = found.keys.take(MAX_CANDIDATES),
            explicit = false,
            truncated = found.size > MAX_CANDIDATES,
        )
    }

    /** NFKC 已覆盖全角数字与全角冒号；保留显式二次转换，避免厂商输入法产生兼容字符遗漏。 */
    private fun normalize(input: CharSequence?): String {
        if (input == null) return ""
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val out = StringBuilder(normalized.length)
        for (ch in normalized) {
            out.append(
                if (ch.code in 0xFF10..0xFF19) Char(ch.code - 0xFEE0) else ch
            )
        }
        return out.toString()
    }

    private fun validId(raw: String): Int? {
        if (!DIGITS.matches(raw)) return null
        val id = raw.toLongOrNull() ?: return null
        if (id <= 0L || id > Int.MAX_VALUE) return null
        if (DATE_LIKE.matches(raw)) {
            val year = raw.substring(0, 4).toInt()
            val month = raw.substring(4, 6).toInt()
            val day = raw.substring(6, 8).toInt()
            if (year in 1900..2100 && month in 1..12 && day in 1..31) return null
        }
        return id.toInt()
    }

    private fun isEpisodeContext(text: String, start: Int, end: Int): Boolean {
        val before = text.substring(maxOf(0, start - 3), start)
        val after = text.substring(end, minOf(text.length, end + 3))
        return (Regex("""第\s*$""").containsMatchIn(before) &&
            Regex("""^\s*[话章节回]""").containsMatchIn(after)) ||
            Regex("""(?:第|chapter|ch\.?)\s*$""", RegexOption.IGNORE_CASE).containsMatchIn(before) ||
            Regex("""^\s*(?:话|章节| chapter|ch\.?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(after)
    }
}
