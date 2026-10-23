package com.example.jmreader.data.repository

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 下载速度统计（v2.1.7）—— **全项目唯一口径**。
 *
 * 重构前速度有 4 份实现、能给出 4 个不同数字：
 *   ① 下载器内部 1s 采样（只为算峰值）；
 *   ② DownloadsViewModel 用「两次 300ms 轮询的字节差」估；
 *   ③ DetailViewModel 同样再写一遍；
 *   ④ 调速器又按 2s 窗口自己算。
 * 三者节奏不同、口径不同，界面上跳、日志里对不上，压测还被假峰值骗过（曾打出 48MB/s）。
 *
 * 现在只留这一个计量器：字节进来就 [addBytes]，谁要速度就问 [currentBps]，
 * 内部用「时间戳 + 累计字节」环形样本，**按真实经过时间**算，与轮询节奏无关。
 */
class SpeedMeter(private val windowMs: Long = 3_000L) {

    private val total = AtomicLong(0L)
    private val startedAt = AtomicLong(SystemClock.elapsedRealtime())
    private val peak = AtomicLong(0L)

    private val stamps = LongArray(CAPACITY)
    private val totals = LongArray(CAPACITY)
    private var count = 0
    private var head = 0
    private var lastPushAt = 0L
    private val lock = Any()

    @Volatile private var smooth = 0.0

    /** 每取回一张图调一次（热路径：只在跨过 250ms 时才写样本）。 */
    fun addBytes(n: Long) {
        if (n <= 0L) return
        total.addAndGet(n)
        val now = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (count == 0 || now - lastPushAt >= PUSH_INTERVAL_MS) {
                stamps[head] = now
                totals[head] = total.get()
                head = (head + 1) % CAPACITY
                if (count < CAPACITY) count++
                lastPushAt = now
            }
        }
    }

    fun totalBytes(): Long = total.get()

    fun elapsedMs(): Long = (SystemClock.elapsedRealtime() - startedAt.get()).coerceAtLeast(1L)

    /** 最近一个窗口的速率（字节/秒）。同时更新峰值。 */
    fun currentBps(): Float {
        val now = SystemClock.elapsedRealtime()
        val bps = synchronized(lock) {
            if (count < 2) {
                total.get().toDouble() * 1000.0 / (now - startedAt.get()).coerceAtLeast(1L)
            } else {
                // 从最新样本往回找，取窗口内最老的那个
                var idx = (head - 1 + CAPACITY) % CAPACITY
                var i = 1
                while (i < count) {
                    val cand = (head - 1 - i + CAPACITY * 2) % CAPACITY
                    if (now - stamps[cand] <= windowMs) idx = cand else break
                    i++
                }
                val dtMs = (now - stamps[idx]).coerceAtLeast(1L)
                (total.get() - totals[idx]).coerceAtLeast(0L).toDouble() * 1000.0 / dtMs
            }
        }
        if (bps > peak.get()) peak.set(bps.toLong())
        return bps.toFloat()
    }

    /** 给界面用：指数平滑，避免数字每帧乱跳。 */
    fun smoothedBps(): Float {
        val v = currentBps().toDouble()
        smooth = if (smooth <= 0.0) v else smooth * 0.7 + v * 0.3
        return smooth.toFloat()
    }

    fun averageBps(): Float = total.get().toFloat() * 1000f / elapsedMs()

    fun peakBps(): Float = peak.get().toFloat()

    fun reset() {
        synchronized(lock) {
            total.set(0L)
            startedAt.set(SystemClock.elapsedRealtime())
            peak.set(0L)
            count = 0
            head = 0
            lastPushAt = 0L
            smooth = 0.0
        }
    }

    private companion object {
        /** 12 个样本 × 250ms = 3s 覆盖窗口 */
        const val CAPACITY = 16
        const val PUSH_INTERVAL_MS = 250L
    }
}

/** 全局 + 每本书的计量器注册表：下载器只管往这里报字节，界面/调速器只管来取。 */
object DownloadSpeed {

    private val globalMeter = SpeedMeter()
    private val bookMeters = ConcurrentHashMap<Int, SpeedMeter>()

    fun global(): SpeedMeter = globalMeter

    fun forBook(albumId: Int): SpeedMeter =
        bookMeters.getOrPut(albumId) { SpeedMeter() }

    fun add(albumId: Int, bytes: Long) {
        globalMeter.addBytes(bytes)
        forBook(albumId).addBytes(bytes)
    }

    fun remove(albumId: Int) {
        bookMeters.remove(albumId)?.let { }
    }

    fun resetAll() {
        globalMeter.reset()
        bookMeters.clear()
    }

    /** 全局瞬时速度（MB/s），调速器与压测都从这里取。 */
    fun currentMbps(): Double = globalMeter.currentBps() / 1048576.0

    fun totalBytes(): Long = globalMeter.totalBytes()
}