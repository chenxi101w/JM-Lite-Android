package com.example.jmreader.data.repository

import android.util.Log
import java.util.concurrent.ConcurrentHashMap

/**
 * 智能下载调速器（v2.1.0；v2.2 增加源站限流反馈）。
 *
 * 目标：**不用人去猜并发该设几**。下载中每 2 秒采一次全局吞吐，用 AIMD（加性增/乘性减）
 * 自动调两个维度：
 *   ① 全局图片并发（跨书共享名额）：吞吐还在涨就 +2，吞吐掉 >15% 或名额空闲就 -2；
 *   ② 同时下载本数：队列还有书且吞吐没掉，连续两个窗口 +1；吞吐明显下降就 -1。
 *
 * 上限来自设置页（max_concurrent_downloads / book_download_concurrency），智能模式只在
 * [FLOOR_IMAGES, 设置值] 之间找最舒服的点，**不会越过用户设的天花板**。
 * 所有决策打 [SmartDL] 日志，可直接当实测记录看。
 *
 * v2.2 的两处修正：
 *  - 压测档位改为**由天花板推导**（原来固定 30/60/100，默认天花板 24 时等于越权）；
 *  - 新增 [onThrottle]：429/403 是背压不是内容错误，降速重试才对。
 */
object AdaptiveDownloadTuner {

    private const val TAG = "SmartDL"

    /** 图片并发下限：再低就退化成串行，弱网也留一点并行度。 */
    private const val FLOOR_IMAGES = 8

    /** v2.5.8：天花板允许到的绝对值下限 —— 用户就是要设 1/2/4 时不能把他抬到 8。 */
    private const val MIN_CEILING_IMAGES = 1

    /**
     * 相对某个天花板的实际下界：常规是 [FLOOR_IMAGES]，但**天花板本身比它还低**时
     * 必须退让到天花板（否则 coerceIn(8, 4) 会抛 IllegalArgumentException / 强行抬到 8）。
     */
    private fun floorFor(ceil: Int): Int =
        minOf(FLOOR_IMAGES, ceil.coerceAtLeast(MIN_CEILING_IMAGES))

    private const val WINDOW_MS = 2_000L

    /** v2.1.9：低于这个张数算「小体量」，不值得压测/爬坡（爬坡 12s 比下载本身还久）。 */
    private const val SMALL_WORK_IMAGES = 220

    // ── v2.2：源站限流（429/403）反馈 ──────────────────────────────
    // 限流时必须**真的降到很低**：8 路并发在限流状态下仍然会被一起拒绝，
    // 所以这里允许跌破常规下限 FLOOR_IMAGES —— 降到 4 才有意义。
    private const val MIN_IMAGES_UNDER_THROTTLE = 4

    /** 限流冷却的基准时长（乘以连续命中次数，有上限）。 */
    private const val THROTTLE_HOLD_MS = 30_000L
    private const val THROTTLE_HOLD_CAP_MS = 120_000L

    // ── 工作量感知（v2.1.9）──
    // 漫画体量差得远：单章几十页 vs 几十章上千页。调速必须知道「还剩多少活」：
    // 余量不足时爬坡是纯浪费（升上去就下完了），小体量更该直接按剩余张数起跑。
    private val bookTotals = ConcurrentHashMap<Int, Int>()
    private val bookDone = ConcurrentHashMap<Int, Int>()

    @Volatile var enabled: Boolean = true
    @Volatile var ceilingImages: Int = 24
    @Volatile var ceilingBooks: Int = 3

    private var lastTs = 0L
    private var lastMbps = 0.0
    @Volatile private var curImages = 16
    private var curBooks = 2
    private var goodWindows = 0
    private var upStreak = 0
    private var downStreak = 0

    // ── 限流状态（v2.2）──
    @Volatile private var throttleUntilMs = 0L
    private var throttleHits = 0

    // ── 探测式压测（v2.1.2，v2.2 改为按天花板推导档位）─────────────
    // 下载开头依次把全局图片并发设成三档（天花板的一半 / 3/4 / 天花板），
    // 每档跑 PROBE_WINDOWS 个窗口（2s/窗），记录该档的吞吐，最后选最快的继续用。
    // 只在「本次下载的第一本」触发；跑完自动回到 AIMD 微调。
    private const val PROBE_STEPS = 3
    private const val PROBE_WINDOWS = 2
    private var probeIndex = -1
    private var probeWindow = 0
    private var probeBytes = 0L
    private var probeStartTotal = 0L
    private var probeDtMs = 0L
    private var probeBest = 24
    private var probeBestMbps = 0.0

    /** 是否启用压测（默认开，配置项 download_probe_on_start 置 0 可关）。 */
    @Volatile var probeEnabled: Boolean = true

    /** 当前是否处于限流冷却期（诊断用）。 */
    val throttled: Boolean get() = System.currentTimeMillis() < throttleUntilMs

    /** 下载器拿到章节清单后回报总张数。 */
    fun onBookPlan(albumId: Int, totalImages: Int) {
        if (totalImages <= 0) return
        bookTotals[albumId] = totalImages
        bookDone.putIfAbsent(albumId, 0)
    }

    /** 每张图完成回报一次（只记整数，无锁竞争压力）。 */
    fun onBookProgress(albumId: Int, done: Int) {
        if (bookTotals.containsKey(albumId)) bookDone[albumId] = done
    }

    fun onBookFinished(albumId: Int) {
        bookTotals.remove(albumId)
        bookDone.remove(albumId)
    }

    private fun remainingImages(): Int =
        bookTotals.entries.sumOf { (id, total) -> (total - (bookDone[id] ?: 0)).coerceAtLeast(0) }

    private fun activeBookCount(): Int = bookTotals.size

    /**
     * 压测档位：**从设置页天花板上推导**（v2.2）。
     *
     * 原来是固定 30/60/100，而默认天花板是 24 —— 压测会把并发顶到 100，
     * 等于绕过了用户在设置里选的上限，也是 429/403 的主要来源之一。
     * 现在三档 = 天花板 × (1/2, 3/4, 1)，永远不会越界。
     */
    private fun probeLevel(i: Int): Int {
        // v2.5.8：天花板低于 FLOOR_IMAGES 时（用户设 1/2/4）不能抬到 8，否则压测等于越权。
        val ceil = ceilingImages.coerceAtLeast(MIN_CEILING_IMAGES)
        val raw = when (i) {
            0 -> ceil / 2
            1 -> ceil * 3 / 4
            else -> ceil
        }
        return raw.coerceIn(floorFor(ceil), ceil)
    }

    /** 新一轮下载开始时复位到保守值，避免沿用上一轮的高并发。 */
    @Synchronized
    fun reset() {
        val now = System.currentTimeMillis()
        lastTs = now
        lastMbps = 0.0
        curBooks = 1
        goodWindows = 0
        upStreak = 0
        downStreak = 0
        bookTotals.clear()
        bookDone.clear()
        // 冷却已过则清掉陈旧限流状态：否则连续命中计数跨轮累积，hold 恒顶 120s
        if (now >= throttleUntilMs) {
            throttleHits = 0
            throttleUntilMs = 0L
        }
        // 还在限流冷却里就别爬坡了：直接按最低档起跑，否则第一波请求又会被一起拒。
        if (now < throttleUntilMs) {
            curImages = MIN_IMAGES_UNDER_THROTTLE
            probeIndex = PROBE_STEPS
            Log.i(
                TAG,
                "调速器复位（限流冷却剩 ${(throttleUntilMs - now) / 1000}s）：图片并发 $curImages、本数 $curBooks"
            )
            return
        }
        curImages = (ceilingImages / 2).coerceAtLeast(floorFor(ceilingImages))
        if (probeEnabled) {
            // 天花板太低时三档会塌成同一个数（例如用户设 8）——那时压测纯属浪费 12 秒。
            val levels = (0 until PROBE_STEPS).map { probeLevel(it) }.distinct()
            if (levels.size <= 1) {
                probeIndex = PROBE_STEPS
                curImages = levels.maxOrNull() ?: curImages
                Log.i(TAG, "天花板 $ceilingImages 下压测档位无区分度，跳过压测，直接并发 $curImages")
            } else {
                probeIndex = 0
                probeWindow = 0
                probeBytes = 0L
                probeDtMs = 0L
                probeStartTotal = DownloadSpeed.totalBytes()
                probeBest = probeLevel(0)
                probeBestMbps = 0.0
                curImages = probeLevel(0)
                Log.i(
                    TAG,
                    "开始并发压测：依次 ${levels.joinToString("/")}，每档 $PROBE_WINDOWS 个窗口"
                )
            }
        }
        Log.i(TAG, "调速器复位：起始图片并发 $curImages / 本数 $curBooks，天花板 $ceilingImages / $ceilingBooks")
    }

    /**
     * 源站限流反馈（429 / 403），由下载器收到这两个状态码时调用。
     *
     * 为什么不当成失败：429/403 是**背压**，不是内容错误 —— 降速之后同一张图
     * 通常就能下下来。这里做三件事：
     *   ① 乘性减半并发，允许跌破常规下限（4）；
     *   ② 收回到单本，把名额集中给一本书，减少"多本同时撞限流"的概率；
     *   ③ 进入冷却窗口，期间 [onSample] 一律不升档，时长随连续命中次数递增。
     *
     * @param kind "429" / "403"（诊断日志用）
     * @param retryAfterSec 响应头 `Retry-After`（秒），有就按它对齐冷却
     */
    @Synchronized
    fun onThrottle(kind: String, retryAfterSec: Long = 0L) {
        val now = System.currentTimeMillis()
        // 距上次冷却已恢复 → 重新计连续命中次数，避免 hold 一直顶在 cap
        if (now >= throttleUntilMs) throttleHits = 0
        throttleHits++
        val prev = curImages
        curImages = (curImages / 2).coerceAtLeast(MIN_IMAGES_UNDER_THROTTLE)
        curBooks = 1
        upStreak = 0
        downStreak = 0
        goodWindows = 0
        lastTs = now
        lastMbps = 0.0
        // 压测立即中止：限流状态下测出来的吞吐没有比较意义
        if (probeIndex in 0 until PROBE_STEPS) probeIndex = PROBE_STEPS
        val hold = (THROTTLE_HOLD_MS * throttleHits).coerceAtMost(THROTTLE_HOLD_CAP_MS)
        val until = now + maxOf(hold, retryAfterSec.coerceAtLeast(0L) * 1000L)
        throttleUntilMs = maxOf(throttleUntilMs, until)
        Log.w(
            TAG,
            "源站限流（$kind）：图片并发 $prev→$curImages，本数→1，" +
                "冷却 ${(throttleUntilMs - now) / 1000}s（连续命中 $throttleHits 次）"
        )
    }

    /** 采一个窗口，返回 (建议图片并发, 建议本数)。 */
    @Synchronized
    fun onSample(inFlight: Int, queueDepth: Int): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        if (lastTs == 0L) {
            lastTs = now
            return curImages to curBooks
        }
        val dt = now - lastTs
        if (dt < WINDOW_MS) return curImages to curBooks

        // v2.1.7：速度统一从 SpeedMeter 取（3s 滑动窗口、按真实时间算），不再自己算一遍
        val mbps = DownloadSpeed.currentMbps()

        // ── v2.2：限流冷却期内只记录、绝不升档 ──
        // 刚被 429 打回来就立刻加并发，只会再被拒一次，白白多浪费一批请求。
        if (now < throttleUntilMs) {
            lastTs = now
            lastMbps = mbps
            Log.i(
                TAG,
                "限流冷却中（剩 ${(throttleUntilMs - now) / 1000}s）：保持并发 $curImages、本数 $curBooks"
            )
            return curImages to curBooks
        }

        // ── 压测热身（v2.1.3）──
        // 真机日志暴露过：下载刚开始的前 10~18 秒在拉章节清单，一张图都没下，
        // 那时压测量到的必然是 0.00MB/s（三档全 0，结论毫无意义）。
        // 因此**先等窗口里真有字节**，再开始计时。
        if (probeIndex == 0 && probeWindow == 0 && probeBytes == 0L && mbps <= 0.0) {
            Log.i(TAG, "压测热身中（尚无字节流动），跳过本窗口")
            lastTs = now
            return curImages to curBooks
        }

        // ── v2.1.8：批量下载（排队 ≥2 本）不压测 ──
        // 用户常一次下好几本。此时全局名额被多本共享，「单本三档压测」既测不准
        // （在飞数被书数限制）、又白等 12 秒不让排队书开工。直接按上限跑，交给 AIMD。
        if (probeIndex in 0 until PROBE_STEPS && queueDepth >= 2) {
            Log.i(TAG, "批量下载（排队 $queueDepth 本）：跳过并发压测，直接并发 $ceilingImages 起跑")
            probeIndex = PROBE_STEPS
            curImages = ceilingImages.coerceAtLeast(floorFor(ceilingImages))
            curBooks = 2.coerceAtMost(ceilingBooks)
            lastMbps = 0.0
            lastTs = now
            return curImages to curBooks
        }

        // ── v2.1.9：小体量直接起跑 ──
        // 单本、剩余不足 SMALL_WORK_IMAGES 张：爬坡/压测的固定成本（12s+）比下载本身还长，
        // 直接按「剩余张数」设并发（够用就好），省掉的等待比多开的连接值钱。
        val remaining = remainingImages()
        if (probeIndex in 0 until PROBE_STEPS && activeBookCount() <= 1 &&
            remaining in 1..SMALL_WORK_IMAGES
        ) {
            probeIndex = PROBE_STEPS
            val ceilNow = ceilingImages.coerceAtLeast(MIN_CEILING_IMAGES)
            curImages = remaining.coerceIn(floorFor(ceilNow), ceilNow)
            curBooks = 1
            Log.i(TAG, "小体量（剩 $remaining 张）：跳过压测，图片并发直接设为 $curImages")
            lastTs = now
            return curImages to curBooks
        }

        // ── 压测进行中：只记录、不调整 ──
        if (probeIndex in 0 until PROBE_STEPS) {
            probeBytes = (DownloadSpeed.totalBytes() - probeStartTotal).coerceAtLeast(0L)
            probeDtMs += dt
            probeWindow++
            lastTs = now
            if (probeWindow >= PROBE_WINDOWS) {
                val level = probeLevel(probeIndex)
                // v2.1.6：**必须用真实经过的时间**算均值。之前按「窗口数 × 2s」硬算，
                // 真机上出现过 53 秒的空档（拉章节/等待网络），字节累计了却没计时间，
                // 结果虚报出 48.07MB/s 的假峰值。
                val realSec = (probeDtMs / 1000.0).coerceAtLeast(0.5)
                val avg = probeBytes / 1048576.0 / realSec
                val saturatedEnough = inFlight >= (level * 0.8).toInt()
                if (!saturatedEnough) {
                    Log.i(TAG, "压测：并发 $level 未打满（在飞 $inFlight），本档作废")
                } else {
                    Log.i(TAG, "压测：并发 $level → ${"%.2f".format(avg)}MB/s（${realSec.toInt()}s，在飞 $inFlight）")
                }
                if (saturatedEnough && avg > probeBestMbps) {
                    probeBestMbps = avg
                    probeBest = level
                }
                probeIndex++
                probeWindow = 0
                probeBytes = 0L
                probeDtMs = 0L
                probeStartTotal = DownloadSpeed.totalBytes()
                if (probeIndex < PROBE_STEPS) {
                    curImages = probeLevel(probeIndex)
                    Log.i(TAG, "压测：切到并发 $curImages")
                } else {
                    Log.i(TAG, "压测结论：最快是 $probeBest（${"%.2f".format(probeBestMbps)}MB/s），后续按这个值微调")
                    curImages = probeBest
                    lastMbps = probeBestMbps
                }
            }
            return curImages to curBooks
        }
        val grewNow = lastMbps > 0 && mbps > lastMbps * 1.05
        val droppedNow = lastMbps > 0 && mbps < lastMbps * 0.85
        // v2.1.3：真机日志里出现过 16→18→16→14 每 2 秒来回跳（窗口噪声被当成趋势）。
        // 现在要求**连续两个窗口同向**才调整，单窗口波动只记录。
        upStreak = if (grewNow) upStreak + 1 else 0
        downStreak = if (droppedNow) downStreak + 1 else 0
        val grew = upStreak >= 2
        val dropped = downStreak >= 2
        val saturated = inFlight >= curImages - 1

        // v2.1.1：**尾段保护** —— 一本书快下完时在飞数会自然掉到个位数，
        // 那不是「名额给多了」，是「没活了」。此时降并发纯属自残（真机日志里出现过
        // 16→18→16→14→12 连降）。判据：在飞不足且**没有待办本数**就只保持、不降。
        val hasBacklog = queueDepth > 0
        val idleButNoWork = !saturated && !hasBacklog
        // v2.1.8：名额空闲且有排队时，**加本数**而不是降图片并发。
        // 多本并行（每本几十条连接）通常比同一本堆更多连接更容易吃满带宽；
        // 原来这里一律「在飞不足 → 降图片并发」，多本场景下等于持续自我阉割。
        val slotsIdleWithBacklog = !saturated && hasBacklog && !dropped
        var booksRaised = false
        // 余量不足以摊薄爬坡成本时，不升（升上去马上就下完了）
        val worthRamping = remaining == 0 || remaining > curImages * 3
        if (saturated && grew && worthRamping && curImages < ceilingImages) {
            val next = (curImages + 2).coerceAtMost(ceilingImages)
            Log.i(TAG, "吞吐↑ ${"%.2f".format(mbps)}MB/s → 图片并发 $curImages→$next")
            curImages = next
        } else if (dropped && curImages > floorFor(ceilingImages)) {
            val next = (curImages - 2).coerceAtLeast(floorFor(ceilingImages))
            Log.i(TAG, "吞吐↓ ${"%.2f".format(mbps)}MB/s（在飞 $inFlight）→ 图片并发 $curImages→$next")
            curImages = next
        } else if (slotsIdleWithBacklog && curBooks < ceilingBooks) {
            Log.i(
                TAG,
                "名额空闲（在飞 $inFlight / 上限 $curImages）且还有 $queueDepth 本排队" +
                    " → 同时下载本数 $curBooks→${curBooks + 1}"
            )
            curBooks++
            booksRaised = true
            goodWindows = 0
        }

        if (!booksRaised && queueDepth >= 2 && !dropped && !saturated && curBooks < ceilingBooks) {
            Log.i(TAG, "还有 $queueDepth 本排队、名额没打满 → 同时下载本数 $curBooks→${curBooks + 1}")
            curBooks++
            goodWindows = 0
        } else if (queueDepth > 0 && !dropped && curBooks < ceilingBooks) {
            goodWindows++
            if (goodWindows >= 2) {
                goodWindows = 0
                Log.i(TAG, "还有 $queueDepth 本排队、吞吐稳 → 同时下载本数 $curBooks→${curBooks + 1}")
                curBooks++
            }
        } else if (dropped && curBooks > 1) {
            Log.i(TAG, "吞吐↓ → 同时下载本数 $curBooks→${curBooks - 1}")
            curBooks--
            goodWindows = 0
        } else {
            goodWindows = 0
        }

        lastTs = now
        lastMbps = mbps
        if (idleButNoWork) {
            Log.i(TAG, "尾段：在飞 $inFlight、无排队，保持并发 $curImages（不降）")
        }
        return curImages to curBooks
    }

    /** 设置页改了上限时同步（智能模式不越权）。 */
    @Synchronized
    fun updateCeilings(images: Int, books: Int) {
        ceilingImages = images.coerceIn(MIN_CEILING_IMAGES, 128)
        ceilingBooks = books.coerceIn(1, 6)
        if (curImages > ceilingImages) curImages = ceilingImages
        if (curBooks > ceilingBooks) curBooks = ceilingBooks
        // 压测档位是现算的，但正在进行中的压测可能停在越界的档上 —— 收回来
        if (probeIndex in 0 until PROBE_STEPS) curImages = probeLevel(probeIndex)
    }

    val currentImages: Int get() = curImages
    val currentBooks: Int get() = curBooks
}
