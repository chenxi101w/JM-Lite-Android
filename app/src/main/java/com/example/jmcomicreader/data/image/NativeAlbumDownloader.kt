package com.example.jmreader.data.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.StatFs
import android.util.Log
import com.example.jmreader.data.api.JmApiClient
import com.example.jmreader.data.local.Book
import com.example.jmreader.data.local.Chapter
import com.example.jmreader.data.log.DownloadEventLog
import com.example.jmreader.util.JmDebug
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 原生整本下载器（v1.2.8 起，v1.3.1 真机验证通过）—— 「去掉 Python」路线的核心。
 *
 * 此前整本下载完全依赖 Python（`PythonBridge.downloadAlbum` → jmcomic 的 `download_by_image_detail`），
 * 是 Chaquopy 身上最大的一块依赖。本类用**纯 Kotlin + OkHttp + ImageScrambler** 把整条链路重写：
 *
 * ```
 * /album?id=<aid>      → series[]        章节列表（id / sort / name）
 * /chapter?id=<photo>  → images[]         该章所有图片的**文件名**
 *                       → scramble_id      加扰参数（要另调 /chapter_view_template 取）
 *                       → CDN 域名         不返回，用内置列表轮换
 * GET https://{domain}/media/photos/{photoId}/{name}?v={v}
 *     → ImageScrambler.decode() 还原 → 写入 {saveDir}/{sort}/{name}
 * ```
 *
 * 特性：
 *  - **断点续传**：目标文件已存在且非空则跳过（与 Python 侧 `_save_image_decoded` 行为一致）；
 *  - **域名轮换**：逐个 CDN 域名重试（API 不返回域名，jmcomic 是随机挑，我们更稳）；
 *  - **进度文件同格式**：`{saveDir}/.jm_progress/{albumId}.json`，与 Python 侧一致，
 *    使 DownloadManager 的进度轮询 / 卡死检测 / 恢复下载全部复用现有逻辑；
 *  - **失败如实上报**：任一张失败都会记入并最终返回 [Outcome.Failed]，不静默产出残缺文件。
 */
internal class NativeAlbumDownloader(
    private val api: JmApiClient,
    private val http: OkHttpClient,
    private val saveDir: File,
    /** 图片级并发上限的来源（设置页「图片并发数」）。
     *  v1.8.9 起**只用于首次构造闸门的初始值**；运行中改设置请调 [updateImageConcurrency]，
     *  它会立即生效，不必等下一本。 */
    private val imgConcurrency: () -> Int = { DEFAULT_IMAGE_CONCURRENCY },
) {
    init {
        // 用配置里的值初始化令牌上限（设置页改过也能在启动时生效）
        runCatching {
            updateImageConcurrency(imgConcurrency())
        }
    }

    /** 章节引用（统一内部表示：无论来自 preset 的 Chapter 还是自取的 ChapterRef）。 */
    private data class ChapterRefOf(val id: Int, val sort: Int, val name: String)

    private data class ChapterPlan(
        val ref: ChapterRefOf,
        val detail: JmApiClient.ChapterDetail,
    )

    /** 一张待下载图片的完整任务描述（v1.8.4：跨章统一并发池的任务单元）。 */
    private data class ImgJob(
        val target: File,
        val photoId: Int,
        val name: String,
        val domain: String,
        val vParam: String,
        val scrambleId: Int,
    )

    /** 进度快照（图片级）。 */
    data class Progress(
    val done: Int,
    val total: Int,
    val bytes: Long,
    /** v2.1.7：瞬时速度（字节/秒），由 SpeedMeter 统一给出 */
    val speedBps: Float = 0f,
    /**
     * 预计剩余秒数（v2.2.0）。-1 = 还算不出来（刚起步）。
     *
     * 只按「本次真正新下的页」估算，续传基准里那些早就在磁盘上的页不计入分母 ——
     * 否则一开跑就会算出「还剩 3 秒」，然后在剩下的几十分钟里一直显示 3 秒。
     */
    val etaSec: Long = -1L,
)

    /** 下载结果。 */
    sealed interface Outcome {
        data class Success(val chapters: Int, val images: Int) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    /**
     * 下载整本到 [saveRoot]。
     *
     * @param albumId 本子 JM 号（参与加扰参数计算，必须传）
     * @param saveRoot 书架根目录（每章一个 `%03d` 子目录）
     * @param onProgress 进度回调（每张图处理完后调用一次，含跳过的）
     */
    suspend fun download(
        albumId: Int,
        saveRoot: File,
        /** 调用方已取到的详情（v1.4.1 传入以复用，省一次 /album 请求；null 则内部自取）。 */
        preset: List<Chapter>? = null,
        /** preset 为空时用作单行本的章节名。 */
        presetBook: Book? = null,
        onProgress: (Progress) -> Unit = {},
    ): Outcome = withContext(Dispatchers.IO) {
        // v1.7.5：进度计数器改成原子类型 —— 并发下载时每张图完成都要推一次进度
        val done = AtomicInteger(0)
        val bytes = AtomicLong(0L)
        // ── v2.2.0：ETA 用的「本次新增页数 / 首次出字节时刻」──────────────
        // 续传时 done 的基准可能已经是 700/800，用 done 算速率会把 ETA 压成几秒；
        // 只有本次真正新下的页才代表当前网速。
        val runNewPages = AtomicInteger(0)
        val runStartMs = AtomicLong(0L)

        // ── 统一下载日志 `{saveDir}/.jm_progress/download_log.txt` ──────────
        // 一个文件装所有书，每行带 `[#{albumId}]` 标记（同一本书的行自然连续，
        // `DownloadEventLog.readFor(id)` 可按书过滤）；超 10MB 自动轮转为 `.old.txt`。
        //
        // v1.18.0 降频：原来采样协程**每秒**写一条进度行（v1.9.2，用户当时要求 1s 粒度），
        // 一整本 800 张的书写 800 行、每秒一次 appendText，对轻量版是纯负担。
        // 现在**只在事件点写**：开始 / 章节清单 / 完成摘要（含均速+峰值）/ 失败原因 / 停滞 / 重下。
        // 采样协程保留但不再落盘，只为完成摘要里的**峰值速度**服务（无 IO，开销可忽略）。
        val totalForLog = AtomicInteger(0)
        val t0ForLog = System.currentTimeMillis()
        // v2.1.7：峰值统计交给 SpeedMeter（它自带峰值），这里只留一个 1s 心跳把窗口滚动起来
        val speedSampler = launch(Dispatchers.IO) {
            while (isActive) {
                delay(1_000)
                com.example.jmreader.data.repository.DownloadSpeed.forBook(albumId).currentBps()
            }
        }
        try {
            try {
                // 章节列表：优先用调用方给的，否则自己取
                var chapters: List<ChapterRefOf> =
                    preset?.map { ChapterRefOf(it.id, it.sort, it.name) }
                        ?: api.albumChapters(albumId).map { ChapterRefOf(it.id, it.sort, it.name) }
            if (chapters.isEmpty()) {
                // ⚠️ v1.4.1 修复：**单行本**的 /album 的 series 本来就是空的（没有章节概念），
                // 此前一律报「未取到章节列表」→ **所有单行本都下载不了**。
                // 正确做法：把专辑自身当成唯一一章，photo_id = albumId、sort = 1。
                Log.i(TAG, "单行本（series 为空）：按单章处理，photo_id=$albumId")
                chapters = listOf(ChapterRefOf(albumId, 1, presetBook?.title ?: "第 1 话"))
            }

            // ── v1.8.4：章节清单**并发**拉取 + 短时缓存 ────────────────────
            // 原实现是一句串行 `for (ref in chapters) api.chapterDetail(ref.id)`。
            // 每章 1~2 次真实网络往返（scramble_id 不在 /chapter 响应里时还要再打一次
            // /chapter_view_template），30 章就是 30~60 次**串行** RTT ≈ 9~18 秒
            // 纯等待、字节数零增长。这正是「下载速度时好时坏」的头号来源：
            // 界面先静止十几秒，还常被 DownloadManager 的「10 秒零增长」停滞判据
            // 误判成卡死 → 取消 → 重下 → 又静止十几秒，来回抖动。
            // 现在：① 并发拉取；② 结果缓存 10 分钟，watchdog 续下不再重复付预热成本。
            val plans = fetchChapterPlans(albumId, chapters)
            var totalImages = plans.sumOf { it.detail.pageArr.size }
            com.example.jmreader.data.repository.AdaptiveDownloadTuner
                .onBookPlan(albumId, totalImages)
            // 交给每秒速度采样协程显示分母
            totalForLog.set(totalImages)
            if (plans.isEmpty()) {
                return@withContext Outcome.Failed("未取到任何章节的图片列表（/chapter 返回为空）")
            }

            // ── v2.2.0：落盘前的两项体检 ─────────────────────────────────
            // ① 残留 .part：上次进程被杀留下的续传资产。半小时内它是资产（能接着下），
            //    更久的必然是废弃任务 —— 留着只会让「关于」里的占用越算越大；
            // ② 剩余空间：不预检的后果不是"慢慢失败"，而是下到一半 ENOSPC，
            //    任务标失败、半个 .part 还占着地方，用户重试依旧失败且看不懂原因。
            val albumRootForPrep = File(saveRoot, albumId.toString())
            sweepStaleParts(albumRootForPrep)
            ensureDiskSpace(albumRootForPrep, totalImages)

            // v1.7.5：进度计数器改成原子类型 —— 并发下载时每张图完成都要推一次进度
            // （done / bytes 已提到 try 外，供上面的每秒速度采样协程读取）
            // v1.8.5：改成线程安全队列 —— 原来是非同步的 ArrayList，
            // 12 路并发写 `+=` 可能丢项甚至抛异常（结构性修改）。
            val failures = java.util.concurrent.ConcurrentLinkedQueue<String>()
            // ── v2.2.0：失败原因分类 ─────────────────────────────────────
            // 「可重试」（IO/超时/5xx）与「不可重试」（404/410/鉴权）分开记：
            // 前者的正确处置是退避后再来一次，后者再试一万次也不会变成成功 ——
            // 两者混成一条「下载失败」，用户既看不懂也做不出正确决定。
            val fatalFailures = AtomicInteger(0)
            val recordFailure = { j: ImgJob, e: Throwable ->
                val retryable = (e as? ImageFetchException)?.retryable ?: true
                if (!retryable) fatalFailures.incrementAndGet()
                val kind = if (retryable) "可重试" else "不可重试"
                failures.add("[" + kind + "] " + j.name + "：" + (e.message ?: e.javaClass.simpleName))
            }

            // ── v1.7.3 自愈：老版本写的图可能是「错误解扰」的，需要整本重下 ──
            // `{albumId}/.jm_ver` 记录写出这些图片的「解扰算法版本」。
            // 版本号低于 DESC_VERSION 说明是旧算法的产物（可能花屏）→ 全部重下。
            val verFile = File(File(saveRoot, albumId.toString()), VER_FILE)
            val wroteVer = runCatching { verFile.readText().trim().toInt() }.getOrDefault(0)
            val needRedo = wroteVer < DESC_VERSION
            if (needRedo && plans.isNotEmpty()) {
                Log.i(TAG, "整本重下：$albumId（图片解扰版本 $wroteVer < $DESC_VERSION）")
            }

            // ── v1.7.5：进度改为**单调递增**（基于磁盘上实际存在的图片）────────
            // 原来 `done` 从 0 起算、每跳过一个文件 +1 —— 续传时（watchdog 取消后重下）
            // 计数会**从头再爬一遍**，界面上就出现「170 → 150」这种倒退，
            // 速度也会因为字节数突然变小而显示成 0 B/s。
            // 现在先把磁盘上已存在的有效图片一次性计入基准，之后只累加新下载的，
            // 保证单调不减、且与字节数一致。
            run {
                val albumRoot0 = File(saveRoot, albumId.toString())
                for (pl in plans) {
                    val d0 = File(albumRoot0, "%03d".format(pl.ref.sort))
                    for (n in pl.detail.pageArr) {
                        if (needRedo) break
                        val f = existingImage(d0, n) ?: continue
                        done.incrementAndGet()
                        bytes.addAndGet(f.length())
                    }
                }
                if (done.get() > 0) {
                    Log.i(TAG, "续传基准：$albumId 已有 ${done.get()}/$totalImages 张、${bytes.get()} 字节")
                }
            }

            JmDebug.i(TAG) {
                "开始整本：$albumId，共 ${plans.size} 章 / $totalImages 张" +
                    "，进度文件=${File(saveDir, ".jm_progress/$albumId.json").absolutePath}"
            }
            DownloadEventLog.event(
                saveDir, albumId,
                "开始整本：${plans.size} 章 / $totalImages 张" +
                    if (done.get() > 0) "（续传：已有 ${done.get()} 张）" else ""
            )
            // ── v1.8.4：整本**统一并发池**（原「章内并发、章间串行」）──────────
            // 章间串行有典型的 straggler 问题：每章结束都要等本章**最慢**那张图，
            // 30 章就累计 30 次「等最慢的一张」，吞吐被反复拉回单条连接的水平
            // —— 表现就是「一阵快一阵慢」。
            // 现在先把所有章待下的页拉平成一张任务表，用一个全局并发池跑：
            // 慢图只拖住它自己那一路，其余路继续吃带宽。
            val albumRoot = File(saveRoot, albumId.toString())
            val jobs = ArrayList<ImgJob>(totalImages)

            // ── 章节级进度 ────────────────────────────────────────────────
            // 下载是「跨章统一并发池」，没有"当前在第几章"这种串行概念，
            // 能如实报告的只有「已完成 x/N 章」（本章的页全部到齐才算完）。
            // 用户对整本进度的直觉就是章节数：只给"图片 137/800"他还得自己心算。
            val totalChapters = plans.size
            val chaptersDone = AtomicInteger(0)
            val chapterRemaining = java.util.concurrent.ConcurrentHashMap<Int, AtomicInteger>()

            for (plan in plans) {
                // ⚠️ 目录结构必须与 Python 版完全一致：`{saveDir}/{albumId}/{sort:03d}/`
                // （见 jm_bridge.download_album：`album_dir = os.path.join(save_dir, str(album_id))`）。
                // v1.4.0曾漏掉 `{albumId}` 这一层 → 书架上所有已下载的书都判定为"目录不存在"，
                // 表现为「下载一直失败」。
                val dir = File(albumRoot, "%03d".format(plan.ref.sort))
                if (!dir.isDirectory && !dir.mkdirs()) {
                    // v1.6.5：不 continue —— 整本因"建不出目录"直接失败的话，
                    // 重试多少次都一样的结果。改为记失败并继续下其他章。
                    failures.add("创建目录失败：${albumRoot.name}/${dir.name}")
                    Log.w(TAG, "创建目录失败 ${dir.absolutePath}")
                    continue
                }
                // 2023-07-14 起图片 URL 必须带 v 参数，否则返回空数据；整章共用同一个 v。
                // data_original_0 缺失时（真机确实会缺）用当前时间戳兜底 —— 与 jmcomic
                // 的 get_data_original_query_params 行为一致：data_original_0 为 None → f'v={now}'。
                val vParam = extractV(plan.detail.dataOriginal0).ifEmpty {
                    (System.currentTimeMillis() / 1000).toString()
                }
                var missingInChapter = 0
                for (name in plan.detail.pageArr) {
                    // 断点续传：已下载过（.webp 或 .jpg 都认），不联网、进度已在基准里
                    if (!needRedo && existingImage(dir, name) != null) continue
                    // 清掉可能残留的坏文件，避免和新文件并存
                    runCatching { File(dir, name).takeIf { it.isFile }?.delete() }
                    jobs += ImgJob(
                        target = File(dir, name),
                        photoId = plan.ref.id,
                        name = name,
                        domain = plan.detail.domain,
                        vParam = vParam,
                        scrambleId = plan.detail.scrambleId,
                    )
                    missingInChapter++
                }
                // 本章一张不缺（续传时最常见）→ 直接算完成；否则记下还差几张，
                // 每成功一张减一，减到 0 就多一章完成。
                if (missingInChapter == 0) chaptersDone.incrementAndGet()
                else chapterRemaining[plan.ref.id] = AtomicInteger(missingInChapter)
            }

            val dlT0 = System.currentTimeMillis()
            if (jobs.isNotEmpty()) {
                // ── v1.8.9：图片并发闸门改为**全局共享**（跨书）────────────────
                // 原来这里是 `Semaphore(imgConcurrency())` 建在 download() **内部** ——
                // 也就是**每本书各有一份闸门**，于是：
                //     同时下 1 本 → 总并发 = 一份的量（实测只有 ~210 KB/s）
                //     同时下 2 本 → 总并发 = 两份的量
                // 而官方 jmcomic 是 `asyncio.Semaphore(image_concurrency)` **全局一份、跨章节共享**，
                // 无论下几本，总并发恒定（实测 24 并发 ≈ 681 KB/s，30 并发 ≈ 1 MB/s，
                // 与用户实测的「Python 轻量版稳 1 MB/s」吻合）。
                // 现在闸门是实例级（下载器是 by lazy 单例），所有书共享，
                // `imgConcurrency` 的语义从「每本多少」变成「**全局一共多少**」——
                // 与 jmcomic 的 `image_concurrency` 完全一致。
                //
                // v1.8.1：进度文件**每秒节流写一次**。
                // 原来只在「章末」写 —— 单章本（大量短篇）整本下完前界面上根本没有数字，
                // 只显示「下载中…」，用户以为状态不准/卡住了。
                val lastProgWrite = AtomicLong(0L)
                // v1.8.5：低频心跳。v1.8.4 把「每张图一条日志」关掉（性能上是对的），
                // 但完全静音之后真机上就没法用 logcat 观测吞吐了，只能靠界面截图。
                // 留一条每 30 秒一次的心跳：既能诊断，又不构成瓶颈。
                val lastBeat = AtomicLong(0L)
                coroutineScope {
                    jobs.map { job ->
                        async(Dispatchers.IO) {
                            // ── 阶段①：网络取图 —— 占用「图片并发」位，**取回后立刻归还** ──
                            // ⚠️ v1.8.5 修正 v1.8.4 的严重回退：
                            // v1.8.4 把 `sem.release()` 放在整个「取图 + 解扰 + 写盘」的外层，
                            // 于是解扰（每个名额都要几百毫秒 CPU）**也占着网络并发位**，
                            // 叠加解扰闸门只有 3 路 → 有效并发被压到 3，吞吐直接掉到 1/4。
                            // 现在网络位只覆盖真正的网络请求，解扰不再拖住后面排队的图。
val t0 = System.currentTimeMillis()
                                var usedHost = ""
                                var fetchErr: Throwable? = null
                                try {
                                    // 取图自带「指数退避 + 抖动」重试；并发位只在真正发请求时占用，
                                    // 且由本方法内部 acquire/release（取图一结束立刻归还）。
                                    val r = fetchToPartWithRetry(job, albumId)
                                    usedHost = r.second
                                } catch (e: CancellationException) {
                                    throw e                       // 取消是正常路径，不能计成失败
                                } catch (e: Exception) {
                                    fetchErr = e
                                }
                                if (fetchErr != null) {
                                    recordFailure(job, fetchErr)
                                    Log.w(TAG, "图片下载失败 photo=${job.photoId} name=${job.name}", fetchErr)
                                    return@async
                                }
                                val fetchMs = System.currentTimeMillis() - t0

                            // ── 阶段②：解扰 + 写盘 —— 只受解扰闸门约束，不占网络并发位 ──
                            val got = try {
                                writeImage(job = job, fetchMs = fetchMs, usedHost = usedHost)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                recordFailure(job, e)
                                Log.w(TAG, "图片处理失败 photo=${job.photoId} name=${job.name}", e)
                                0L
                            }
                            if (JmDebug.verbose && fetchMs > SLOW_IMAGE_MS) {
                                JmDebug.w(TAG) { "慢图取回 ${fetchMs}ms photo=${job.photoId} ${job.name}" }
                            }
                            if (got > 0L) {
                                done.incrementAndGet()
                                // 本章剩余张数减一；减到 0 = 这一章下完（原子递减，24 路并发不会数漏）
                                val leftInChapter = chapterRemaining[job.photoId]?.decrementAndGet()
                                if (leftInChapter != null && leftInChapter == 0) {
                                    chaptersDone.incrementAndGet()
                                }
                                bytes.addAndGet(got)
                                com.example.jmreader.data.repository.DownloadSpeed.add(albumId, got)
                                // ETA 只统计「本次新下的页」：续传基准里那些早就在磁盘上的页
                                // 不代表当前网速，算进去会让 ETA 从第一秒起就失真。
                                runNewPages.incrementAndGet()
                                runStartMs.compareAndSet(0L, System.currentTimeMillis())
                                // v1.8.1：每秒落一次盘，界面数字才连续（CAS 保证同一秒只有一个协程写）
                                val nowMs = System.currentTimeMillis()
                                val prevMs = lastProgWrite.get()
                                if (nowMs - prevMs >= 1_000L &&
                                    lastProgWrite.compareAndSet(prevMs, nowMs)
                                ) {
                                    writeProgress(
                                        albumId, "DOWNLOADING",
                                        done.get(), totalImages, bytes.get(),
                                        etaSec = etaSeconds(
                                            totalImages, done.get(),
                                            runNewPages.get(), runStartMs.get()
                                        ),
                                        chapters = chaptersDone.get(),
                                        chaptersTotal = totalChapters
                                    )
                                }
                                // v1.7.5：**每张图完成就推一次进度** ——
                                // 原来只在章末推一次，长章节（40+ 张）界面会长时间不动。
                                com.example.jmreader.data.repository.AdaptiveDownloadTuner
                                    .onBookProgress(albumId, done.get())
                                onProgress(
                                    Progress(
                                        done.get(), totalImages, bytes.get(),
                                        com.example.jmreader.data.repository.DownloadSpeed
                                            .forBook(albumId).smoothedBps(),
                                        etaSec = etaSeconds(
                                            totalImages, done.get(),
                                            runNewPages.get(), runStartMs.get()
                                        )
                                    )
                                )
                            }
                            // ── v1.8.6：心跳独立于「有没有图完成」──────────────
                            // v1.8.5 把心跳放在 `got > 0` 里，结果最需要它的场景
                            // （图片普遍很慢、几十秒一张都没完成）反而一条都不打。
                            // 现在放在外面：只要还在跑，每 30 秒必有一条。
                            val beatNow = System.currentTimeMillis()
                            val prevBeat = lastBeat.get()
                            if (beatNow - prevBeat >= 30_000L &&
                                lastBeat.compareAndSet(prevBeat, beatNow)
                            ) {
                                val sec = ((beatNow - dlT0) / 1000L).coerceAtLeast(1L)
                                val kb = bytes.get() / 1024L
                                Log.i(
                                    TAG,
                                    "心跳：$albumId ${done.get()}/$totalImages 张、" +
                                        "${kb}KB、已用 ${sec}s、均速 ${kb / sec} KB/s" +
                                        "（失败 ${failures.size}）"
                                )
                            }
                        }
                    }.forEach { it.await() }
                }
            }
            writeProgress(
                albumId, "DOWNLOADING", done.get(), totalImages, bytes.get(), etaSec = 0L,
                chapters = chaptersDone.get(), chaptersTotal = totalChapters
            )
            JmDebug.i(TAG) {
                "整本图片阶段结束：$albumId，${jobs.size} 张待下 / 共 $totalImages 张，" +
                    "耗时 ${System.currentTimeMillis() - dlT0}ms，累计 ${done.get()}/$totalImages"
            }
            runCatching {
                val totalSec = ((System.currentTimeMillis() - dlT0) / 1000).coerceAtLeast(1)
                DownloadEventLog.event(
                    saveDir, albumId,
                    "图片阶段结束：处理 ${jobs.size} 张（累计 ${done.get()}/$totalImages），" +
                        "耗时 ${totalSec}s，平均 ${"%.1f".format(bytes.get() / 1048576.0 / totalSec)}MB/s"
                )
            }

            if (failures.isEmpty()) {
                // 全部成功：残留 .part 一律清掉（此刻它们只可能是"下完忘了删"的垃圾）
                runCatching { sweepStaleParts(albumRoot, 0L) }
                writeProgress(
                        albumId, "DONE", done.get(), totalImages, bytes.get(), etaSec = 0L,
                        chapters = chaptersDone.get(), chaptersTotal = totalChapters
                    )
                // 完成摘要：平均 / 峰值速度（触发型日志的最后一条，App 内可查）
                runCatching {
                    val totalSec = ((System.currentTimeMillis() - dlT0) / 1000).coerceAtLeast(1)
                    val avg = bytes.get() / 1048576.0 / totalSec
                    val peak = com.example.jmreader.data.repository.DownloadSpeed
                        .forBook(albumId).peakBps() / 1048576.0
                    DownloadEventLog.event(
                        saveDir, albumId,
                        "✅ 完成：${done.get()}/$totalImages 张，${"%.0f".format(bytes.get() / 1048576.0)}MB，" +
                            "用时 ${totalSec}s，平均 ${"%.1f".format(avg)}MB/s，峰值 ${"%.1f".format(peak)}MB/s"
                    )
                }
                Outcome.Success(chapters = plans.size, images = done.get())
            } else {
                // ── v1.6.5 修「重新下载永远失败」──────────────────────
                // 原实现：**任何一张图失败 → 整本 FAILED**。而重新下载时
                // 已下好的图走断点续传跳过，只剩那张" intrinsically 有问题"的图
                // （CDN 上确实不存在 / 被删）每次都要重试、每次都失败 →
                // **这本书永远无法下载成功**（用户实测"重新下载可能会失败"）。
                //
                // 现在：绝大多数图下成功就算 DONE（缺个别页不影响阅读），
                // 只有**失败比例超过 5% 或整本一张没下成**才判 FAILED。
                val total = if (totalImages > 0) totalImages else 1
                val failRate = failures.size.toFloat() / total
                val downloaded = done.get() - failures.size
                if (failRate <= 0.05f && downloaded > 0) {
                    Log.w(
                        TAG,
                        "部分图片失败（${failures.size}/$totalImages），仍按成功处理：" +
                            failures.take(2).joinToString("；")
                    )
                    writeProgress(
                        albumId, "DONE", done.get(), totalImages, bytes.get(), etaSec = 0L,
                        chapters = chaptersDone.get(), chaptersTotal = totalChapters
                    )
                    DownloadEventLog.event(
                        saveDir, albumId,
                        "⚠️ 完成（缺页）：${downloaded}/$totalImages 张成功，${failures.size} 张失败（≤5% 按成功处理），" +
                            "平均 ${"%.1f".format(bytes.get() / 1048576.0 / ((System.currentTimeMillis() - dlT0) / 1000).coerceAtLeast(1))}MB/s"
                    )
                    Outcome.Success(chapters = plans.size, images = downloaded)
                } else {
                    // 失败原因写进进度文件 —— 下载管理只读这一个文件，
                    // 不落进去的话用户永远只看到一句「下载失败」。
                    writeProgress(
                        albumId, "FAILED", done.get(), totalImages, bytes.get(), etaSec = 0L,
                        error = "共 " + failures.size + "/" + totalImages + " 张失败，例如：" +
                            failures.take(2).joinToString("；"),
                        errorKind = if (fatalFailures.get() > 0) "fatal" else "retryable",
                        chapters = chaptersDone.get(),
                        chaptersTotal = totalChapters
                    )
                    DownloadEventLog.event(
                        saveDir, albumId,
                        "❌ 失败：${downloaded}/$totalImages 张成功，${failures.size} 张失败（>5%），" +
                            "例如：${failures.take(2).joinToString("；")}"
                    )
                    val kind = if (fatalFailures.get() > 0)
                        "其中 ${fatalFailures.get()} 张是源站已删除/鉴权失败（重试无用）"
                    else "均为网络/服务端临时错误（可重试）"
                    Outcome.Failed(
                        "共 ${failures.size}/${totalImages} 张失败，$kind，例如：" +
                            failures.take(2).joinToString("；")
                    )
                }
            }
        } catch (e: CancellationException) {
            // 取消不是失败：进度文件保持 DOWNLOADING（下次启动按"未完成"续传），
            // 只是把原因写清楚，方便用户明白"是我自己停的"。
            writeProgress(albumId, "DOWNLOADING", done.get(), 0, bytes.get(), error = "已取消")
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "整本下载异常", e)
            val msg = e.message ?: e.javaClass.simpleName
            // 这里必须落 error：像"存储空间不足"这种判定好的原因，
            // 若只写进 logcat，用户端就只剩一句"下载失败"。
            writeProgress(
                albumId, "FAILED", done.get(), 0, bytes.get(),
                error = msg,
                errorKind = if ((e as? ImageFetchException)?.retryable == false) "fatal" else "retryable"
            )
            DownloadEventLog.event(saveDir, albumId, "❌ 异常中断：$msg")
            Outcome.Failed(msg)
        }
        } finally {
            // ★ 必须显式取消采样器 —— 它是 withContext 的子协程，
            //   withContext 返回前会等所有子协程结束，死循环的它不 cancel 就死锁
            //   （真机 2026-10-08 抓到：下载完成 2 分钟后还在每秒打 0.000）。
            speedSampler.cancel()
            com.example.jmreader.data.repository.AdaptiveDownloadTuner.onBookFinished(albumId)
            // 必须摘掉本本的在飞计数：perBookLimit 是按 bookInFlight.size 均分名额的，
            // 留着旧条目会让后续每次下载都被"实际上早已结束的书"摊薄。
            bookInFlight.remove(albumId)
        }
    }

    /**
     * **并发**拉取所有章节的图片清单（v1.8.4）。
     *
     * 原来是一句串行 `for (ref in chapters) api.chapterDetail(ref.id)`：
     * 每章一次真实网络往返（[JmApiClient.chapterDetail] 里 scramble_id 缺失时还要
     * 再打一次 `/chapter_view_template`），30 章 = 30~60 次串行 RTT。
     * 这段时间**一张图都没在下**，字节数零增长，界面看着像"没速度"，
     * 还容易被 DownloadManager 的停滞判据误杀成卡死。
     *
     * 现在做两件事：
     *  ① 用 [CHAPTER_FETCH_CONCURRENCY] 路并发拉取；
     *  ② 结果**按 photoId 缓存 10 分钟** —— watchdog 续下 / 断点续传 / 同一本重试
     *     都不必再付一次预热成本（原来每次重下都要重新串行问一遍所有章节）。
     *
     * @return 按 [chapters] **原顺序**排列的计划（并发完成顺序是乱的，
     *         进度语义与目录 sort 要求有序，最后按原顺序重排）
     */
    private suspend fun fetchChapterPlans(
        albumId: Int,
        chapters: List<ChapterRefOf>,
    ): List<ChapterPlan> {
        val now = System.currentTimeMillis()
        val cached = ConcurrentHashMap<Int, JmApiClient.ChapterDetail>()
        val missing = ArrayList<ChapterRefOf>()
        for (ref in chapters) {
            val hit = chapterDetailCache[ref.id]
            if (hit != null && now - hit.first < CHAPTER_CACHE_TTL_MS) cached[ref.id] = hit.second
            else missing += ref
        }
        if (missing.isNotEmpty()) {
            val t0 = System.currentTimeMillis()
            val sem = Semaphore(CHAPTER_FETCH_CONCURRENCY)
            coroutineScope {
                missing.map { ref ->
                    async(Dispatchers.IO) {
                        sem.acquire()
                        try {
                            // v1.8.6：把 albumId 传下去 —— 现代本子可直接跳过
                            // `/chapter_view_template`（getNum 在该分支不含 scramble_id），
                            // 章节数越多省得越多（43 章 = 省 43 次 HTTP 往返）。
                            val d = runCatching { api.chapterDetail(ref.id, albumId) }.getOrNull()
                            if (d != null) {
                                chapterDetailCache[ref.id] = now to d
                                cached[ref.id] = d
                            }
                        } finally {
                            sem.release()
                            // v1.8.6：这一段**没有任何图片字节产生**，但确实是"在干活"。
                            // 每拉完一章就 touch 一次进度文件 mtime，
                            // 让 DownloadManager 的停滞判据能看出"任务还活着"，
                            // 不至于把 40~60 秒的清单拉取误判成卡死并取消。
                            touchProgress(albumId)
                        }
                    }
                }.forEach { it.await() }
            }
            Log.i(
                TAG,
                "章节清单：${missing.size} 章并发拉取完成，" +
                    "耗时 ${System.currentTimeMillis() - t0}ms（缓存命中 ${chapters.size - missing.size} 章）"
            )
        }
        return chapters.mapNotNull { ref -> cached[ref.id]?.let { ChapterPlan(ref, it) } }
    }

    /**
     * 只更新进度文件的 mtime（不改内容），作为「任务仍在活动」的信号（v1.8.6）。
     *
     * 用于**章节清单拉取阶段**：这个阶段一个图片字节都不产生，
     * 光看字节数必然"零增长"，会被 DownloadManager 当成卡死。
     *
     * 安全性：touch 的时机绑定在「真有一章拉完了」上 ——
     * 如果网络真挂起、一章也拿不回来，就不会有 touch，照样能被判出卡死。
     */
    private fun touchProgress(albumId: Int) {
        runCatching {
            val dir = File(saveDir, ".jm_progress")
            val f = File(dir, "$albumId.json")
            if (f.isFile) {
                f.setLastModified(System.currentTimeMillis())
            } else {
                // 还没有进度文件（全新下载）→ 建一个占位，语义就是"已开始、还没下到东西"
                if (!dir.isDirectory && !dir.mkdirs()) return
                f.writeText(
                    org.json.JSONObject()
                        .put("status", "DOWNLOADING")
                        .put("done", 0)
                        .put("total", 0)
                        .put("bytes", 0)
                        .toString()
                )
            }
        }
    }

    /** 下载并按需还原单张图片，返回落盘字节数。 */
    /**
     * 单张图的取图失败，带「能否重试」的判定（v2.2.0）。
     *
     * 为什么必须区分：IO/超时/5xx 值得退避后再来一次；404/410/鉴权失败
     * 再试一万次也不会变成成功。混为一谈的代价是 —— 一个死链占住并发位、
     * 拖长整本的完成时间，最后只留一句用户看不懂的「下载失败」。
     */
    private class ImageFetchException(
        val retryable: Boolean,
        val httpCode: Int,
        override val message: String,
    ) : Exception(message)

    /** 图片临时文件：与目标同目录，保证改名是同盘原子操作。 */
    private fun partFileOf(target: File): File = File(target.parentFile, target.name + PART_SUFFIX)

    /**
     * 原子改名（同目录 rename），失败再退化为「复制 + 删源」。
     *
     * 为什么不直接写目标文件：写到一半被杀时磁盘上会留下**半张图**，
     * 阅读器把它当坏页、下次续传又把它当「已完成」—— 一次意外就永久坏一页。
     */
    private fun atomicMove(src: File, dst: File): Boolean {
        if (!src.isFile) return false
        runCatching { if (dst.exists() && dst.absolutePath != src.absolutePath) dst.delete() }
        if (src.renameTo(dst)) return true
        return runCatching {
            src.inputStream().use { ins -> dst.outputStream().use { ins.copyTo(it) } }
            src.delete()
        }.getOrDefault(false)
    }

    /** 解析 `Content-Range: bytes 100-199/1234` 的总长；`*` 或没有时返回 -1。 */
    private fun parseContentRangeTotal(value: String): Long {
        val slash = value.lastIndexOf('/')
        if (slash < 0) return -1L
        return value.substring(slash + 1).trim().toLongOrNull() ?: -1L
    }

    /**
     * 落盘内容是否明显「不是图片」（典型是限流页/维护页的 HTML、JSON）。
     *
     * 只拦最典型的三种前缀：源站偶尔会返回不带标准魔数的变体图片，
     * 误判成坏文件会让整本永远缺页 —— 那个代价远大于偶尔放过一张坏图。
     */
    private fun isLikelyErrorPayload(f: File): Boolean {
        return runCatching {
            if (f.length() < MIN_IMAGE_BYTES) return true
            val head = ByteArray(16)
            val n = f.inputStream().use { it.read(head) }
            if (n <= 0) return true
            var i = 0
            while (i < n && (head[i] == 32.toByte() || head[i] == 10.toByte() ||
                    head[i] == 13.toByte() || head[i] == 9.toByte())
            ) i++
            if (i >= n) return true
            head[i] == 60.toByte() || head[i] == 123.toByte() || head[i] == 91.toByte()
        }.getOrDefault(false)
    }

    /**
     * 第 [attempt] 次重试前的等待（秒级以下的毫秒数）：指数退避 + 抖动（v2.2.0）。
     *
     * 抖动是必须的：一批图往往同时超时，若按完全相同的节奏重试，
     * 会在同一瞬间再次打向同一台 CDN —— 退避形同虚设，还更容易被源站针对性限流。
     */
    private fun backoffMs(attempt: Int): Long {
        val base = (BACKOFF_BASE_MS shl (attempt - 1).coerceIn(0, 5)).coerceAtMost(BACKOFF_MAX_MS)
        val jitter = (base * JITTER_RATIO * (Math.random() * 2 - 1)).toLong()
        return (base + jitter).coerceAtLeast(50L)
    }

    /**
     * 剩余时间的粗估（秒）；-1 = 还估不出来。
     *
     * 分子分母都用「本次新下的页 / 本次耗时」：续传时 done 里可能有几百页
     * 早就在磁盘上，拿它算速率会得出「还剩 3 秒」这种一眼假的数字。
     */
    private fun etaSeconds(total: Int, done: Int, newPages: Int, startMs: Long): Long {
        if (total <= 0 || done >= total) return 0L
        if (newPages <= 0 || startMs <= 0L) return -1L
        val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
        val perPage = elapsed.toDouble() / newPages
        val left = (total - done).coerceAtLeast(0)
        return (left * perPage / 1000.0).toLong().coerceAtLeast(0L)
    }

    /**
     * 落盘前确认空间够用（v2.2.0）。
     *
     * 不预检时最坏形态是「跑到 80% 才 ENOSPC」：任务标失败、半个 .part 占着空间、
     * 用户重试依旧失败，而界面只有一句「下载失败」。这里提前说清需要多少、只剩多少。
     */
    private fun ensureDiskSpace(albumRoot: File, totalImages: Int) {
        runCatching { albumRoot.mkdirs() }
        val free = runCatching { StatFs(albumRoot.absolutePath).availableBytes }.getOrNull() ?: return
        val need = totalImages.toLong() * EST_IMAGE_BYTES + DISK_RESERVE_BYTES
        if (free < need) {
            throw ImageFetchException(
                false, 0,
                "存储空间不足：预计需要 " + (need / 1048576L) + "MB（含 " +
                    (DISK_RESERVE_BYTES / 1048576L) + "MB 余量），当前可用 " + (free / 1048576L) + "MB"
            )
        }
    }

    /**
     * 清理目录下「已经不可能再用上」的 .part（v2.2.0——幂等，可反复调用）。
     *
     * 判据是**修改时间**而不是内容：刚被杀进程留下的 .part 是续传资产
     * （几分钟内就能接着下），躺了半小时没动过的必然是废弃任务 ——
     * 留着只会在设置页的「占用」里越算越大。
     */
    private fun sweepStaleParts(root: File, olderThanMs: Long = STALE_PART_MS) {
        if (!root.isDirectory) return
        val now = System.currentTimeMillis()
        var removed = 0
        var freed = 0L
        runCatching {
            root.walkTopDown()
                .filter { it.isFile && it.name.endsWith(PART_SUFFIX) }
                .forEach { f ->
                    if (now - f.lastModified() >= olderThanMs) {
                        freed += f.length()
                        if (f.delete()) removed++
                    }
                }
        }
        if (removed > 0) {
            Log.i(TAG, "清理临时文件：" + root.name + " 移除 " + removed + " 个 .part，释放 " + (freed / 1024L) + "KB")
        }
    }

    /** 供 DownloadManager 在「启动恢复」时清扫全局 .part（幂等）。 */
    fun sweepTempFiles(olderThanMs: Long = STALE_PART_MS) = sweepStaleParts(saveDir, olderThanMs)

    /**
     * 找到该页**实际落盘**的图片文件（v1.7.6 新增）。
     *
     * 为什么需要它：接口 `pageArr` 给的文件名是 `.webp`，但**需要解扰的图会被写成 `.jpg`**
     * （v1.6.6 起改的扩展名）。只用 `File(dir, name)` 去判断「是否已下载」永远找不到 `.jpg`，
     * 后果有两个：
     *  ① 断点续传失效 —— 每次重新下载都会把已有图片**再下一遍**（浪费流量）；
     *  ② 进度基准统计为 0 —— 续传时进度仍会「从头爬」，看起来像倒退。
     * 这里两种名字都认。
     *
     * @return 可用的文件；不存在或（对 `.webp`）是旧算法写坏的则返回 null
     */
    private fun existingImage(dir: File, name: String): File? {
        val a = File(dir, name)
        if (a.isFile && a.length() > 0L && !isStaleBrokenFile(a)) return a
        val b = File(dir, name.substringBeforeLast('.') + ".jpg")
        if (b.isFile && b.length() > 0L) return b
        return null
    }

    /**
     * 是否是「旧版本解扰写坏的」文件（v1.7.3 新增）。
     *
     * 背景：v1.6.6 之前的实现把**解扰后的 JPEG** 写到了接口给的 `.webp` 文件名里；
     * 而解扰算法本身在 v1.7.3 之前对「有余数的块」处理错误 → 这些文件是**花屏**的。
     *
     * 判据：文件名以 `.webp` 结尾，但**内容是 JPEG**（前 3 字节 `FF D8 FF`）。
     *  - 正确路径下，需要解扰的图会写成 `.jpg`；不需要解扰的图才是真 webp。
     *  - 所以「`.webp` 却是 JPEG」必然是坏文件 → 删掉重下。
     *
     * 这样老用户无需手动删库，重新下载时会自动修复。
     */
    private fun isStaleBrokenFile(f: File): Boolean {
        if (!f.name.endsWith(".webp", ignoreCase = true)) return false
        return runCatching {
            f.inputStream().use { ins ->
                val head = ByteArray(3)
                if (ins.read(head) < 3) return false
                head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() && head[2] == 0xFF.toByte()
            }
        }.getOrDefault(false)
    }

    /**
     * 阶段②：把取回的原始字节**解扰 + 落盘**（v1.8.5 从 `downloadOne` 拆出）。
     *
     * 拆分的意义：解扰是**纯 CPU + 大内存**的活儿（解码 + JPEG 重编码），
     * 必须与「网络取图」解耦 —— 否则解扰期间会一直占着图片并发位，
     * 把整个下载流水线压窄（v1.8.4 就是因为这个把速度做慢了）。
     *
     * @param fetchMs  网络取图耗时，用于慢域名判定
     * @param usedHost 实际取图成功的域名（v1.8.5 修正：v1.8.4 传的是 `job.domain`，
     *                 而它现在是空串 → 慢域名判定每次都命中 indexOf(-1) → 每 15 秒
     *                 无条件换域名 → 连接池反复重建、TLS 握手不断，越优化越慢）
     */
    private suspend fun writeImage(
        /**
         * ★ v1.9.0：这里以前传的是 **albumId**，是错的 ——
         * 官方 `JmImageTool.get_num_by_url` 的 aid 是
         *     `JmcomicText.parse_to_jm_id(url)`，而它的正则 `(photos?|albums?)/(\d+)`
         *     从图片 URL `.../media/photos/{photo_id}/00001.webp` 取的是
         *     **photo_id（章节资源 ID）**，不是 album_id。
         *
         * 后果：**单行本恰好没事**（albumId == photoId），
         * 但**多章漫画每一张图的 num 都算错** → 条带数不对 → 解扰错位 →
         * 视觉上就是「多张画叠在一起」（真机 2026-10-08 用户报告）。
         *
         * 正确值由调用方从 [ImgJob.photoId] 传入。
         */
        job: ImgJob,
        fetchMs: Long,
        usedHost: String,
    ): Long {
        // v2.2.0：落盘前先确认 .part 真的在。取图阶段成功但 .part 被外部清掉时，
        // 这里失败比"写出一张 0 字节图"好得多 —— 后者会被当成已完成，永久占位。
        val part = partFileOf(job.target)
        if (!part.isFile || part.length() <= 0L) throw IOException("临时文件缺失：" + part.name)
        // 加扰图需要还原：num 由 (scramble_id, photo_id, 文件名 stem) 三者共同决定
        val num = ImageScrambler.getNum(job.scrambleId, job.photoId, job.name)
        // v1.8.4：原来这里每张图都无条件打一条 Log.i —— 789 张就是 789 次同步
        // logd 写入，在 12 路并发下 logd 串行成瓶颈。改为只在 verbose 下打。
        JmDebug.i(TAG) {
            "解扰判定 photo=${job.photoId} scrambleId=${job.scrambleId} name=${job.name} → num=$num（取图 ${fetchMs}ms）"
        }
        // v1.8.7：这里原本还有「慢域名惩罚」（fetchMs ≥ 15s 就换域名）。
        // 已移除 —— 它与新的「随机分散」策略冲突：分散本身就是把负载摊到 6 个 CDN 上，
        // 慢域名自然只占 1/6 份额；再叠加惩罚反而会破坏分散性、逼回单域名。
        // 慢只记日志（下面这行），不做调度决策。
        if (JmDebug.verbose && fetchMs >= SLOW_IMAGE_MS) {
            JmDebug.w(TAG) { "慢取图 ${fetchMs}ms @ $usedHost" }
        }

        // ── v1.6.6 修「好几页叠在一起」─────────────────────────────
        // 坑：接口给的文件名是 `00001.webp`，但**解扰后写出的是 JPEG**
        // （descrambleJpeg 内部 `Bitmap.compress(JPEG, 95)`）。
        // 于是落盘文件「扩展名 .webp、内容实为 JPEG」——
        // Coil 按扩展名选WebP 解码器去解 JPEG，解码出错的 bitmap 高度不对
        // → LazyColumn 里各页高度错乱 → **视觉上多页叠在一起**。
        // 真机实测：拉下 00001.webp，前16 字节是 `ffd8ffe0…`（JPEG SOI + JFIF）。
        //
        // 修法：**按实际写出的格式决定扩展名** ——
        //  - 需要解扰（num>0）→ 输出 JPEG，文件名换成 `.jpg`
        //  - 不需要解扰（num<=0）→ 原样透传（本来就是接口给的格式，扩展名保持）
        return if (num > 0) {
            // 解扰只能整张做（解码 → 换序 → 重编码），所以读完 .part 再写 .tmp，
            // 最后由 .tmp 原子改名成 .jpg —— 阅读器不会看到问号图，重下也不会重名。
            val raw = part.readBytes()
            val out = descrambleJpeg(raw, num)
            val jpg = File(job.target.parentFile, job.target.nameWithoutExtension + ".jpg")
            val tmp = File(job.target.parentFile, jpg.name + TMP_SUFFIX)
            tmp.outputStream().use { it.write(out) }
            if (!atomicMove(tmp, jpg)) throw IOException("重命名失败：" + jpg.name)
            runCatching { part.delete() }
            // 旧文件名（错的 .webp）删掉，避免阅读器扫到
            if (job.target.exists() && job.target.absolutePath != jpg.absolutePath) job.target.delete()
            jpg.length()
        } else {
            // 不需要解扰 → 内容就是接口给的格式，.part 直接改名（省一次整图读 + 写）
            if (!atomicMove(part, job.target)) throw IOException("重命名失败：" + job.target.name)
            job.target.length()
        }
    }

    /**
     * 下载一张图片，**逐个 CDN 域名重试**。
     *
     * ── v1.8.7：起点从「固定上次成功的那个」改为「**在健康域名里随机挑一个**」──
     *
     * 为什么必须改：官方 jmcomic 是 **每张图** `random.choice(DOMAIN_IMAGE_LIST)`
     * （`jm_toolkit.py:444`）—— 30 个并发请求自然摊到 6 个 CDN 上，单个 CDN 的限速
     * 不会成为天花板。而我们固定用一个域名，**所有并发都压在同一个 CDN 上**，
     * 单域名限速 = 整体天花板，表现就是「跑一会停一会」。
     *
     * 但不能退回成"完全随机"：历史上实测过第一个域名 `cdn-msp.jmapiproxy1.cc`
     * 在真机上长时间不可用，纯随机会让每 6 张图就有 1 张先撞一次超时。
     * 所以这里加了一层**健康度记忆**：
     *  - 域名连续失败 [DOMAIN_FAIL_THRESHOLD] 次 → 进入 [DOMAIN_COOLDOWN_MS] 冷却；
     *  - 起步时只在**未冷却**的域名里随机挑；冷却中的仍会作为回退候选排在后面。
     *
     * 这样既拿到了"负载分散"，又不会反复踩死域名。
     */
    private suspend fun fetchToPartWithRetry(job: ImgJob, albumId: Int): Pair<Long, String> {
        var lastErr: ImageFetchException? = null
        for (attempt in 0 until MAX_IMAGE_ATTEMPTS) {
            if (attempt > 0) {
                // 指数退避 + 抖动：同时失败的一整批图如果按同一节奏重试，
                // 会在同一毫秒再次撞上同一台 CDN —— 那等于没退避，只是把尖峰挪了两秒。
                delay(backoffMs(attempt))
            }
            var acquired = false
            try {
                // ⚠️ 并发位必须「先占、后取、finally 归」：
                // 旧写法先 acquire 再进 try，若恰在两者之间被取消，许可就永远漏掉
                // （v2.0 之前的 Semaphore 泄漏事故同一类病因）。
                acquireImgSlot(albumId)
                acquired = true
                return fetchToPart(job, partFileOf(job.target))
            } catch (e: ImageFetchException) {
                lastErr = e
                if (!e.retryable) throw e
                JmDebug.w(TAG) {
                    "取图重试 " + (attempt + 1) + "/" + MAX_IMAGE_ATTEMPTS +
                        " photo=" + job.photoId + "：" + e.message
                }
            } finally {
                if (acquired) releaseImgSlot(albumId)
            }
        }
        throw lastErr ?: ImageFetchException(true, 0, "取图失败（重试次数用尽）")
    }
    private fun fetchToPart(job: ImgJob, part: File): Pair<Long, String> {
        val photoId = job.photoId
        val name = job.name
        val domain = job.domain
        val vParam = job.vParam
        val candidates = if (domain.isNotBlank()) {
            (listOf(domain) + JmApiClient.IMAGE_DOMAINS).distinct()
        } else {
            JmApiClient.IMAGE_DOMAINS
        }
        val startIdx = pickStartDomainIndex(candidates.size)
        val ordered = (candidates.drop(startIdx) + candidates.take(startIdx)).distinct()
        // ── v1.8.9：回退链**只走健康域名** ──────────────────────────────
        // 原来 ordered 包含**全部**域名（含正在冷却的）。真机日志抓到的问题：
        // `cdn-msp3.jmapinodeudzn.net` 在手机网络下不可用，撞上一次要白等
        // **connectTimeout 8 秒**，然后还会继续尝试其它被冷却的域名 ——
        // 单张图最坏等 8s × 5 = 40 秒，**24 个名额全被占住却一个字节没进**。
        // 这正是「跑一会停一会」的机制之一：速度从 691 KB/s 掉到 435 KB/s。
        // 现在：优先只试健康域名；全部在冷却时才退回全集（宁可慢也不能全卡）。
        val healthy = ordered.filter { isDomainHealthy(it) }
        val plan0 = if (domain.isNotBlank()) {
            listOf(domain) + ordered.filter { it != domain }
        } else {
            ordered
        }
        val plan = healthy.ifEmpty { plan0 }

        var lastErr: ImageFetchException? = null
        for (host in plan) {
            // 每次换域名都重读 .part 长度：上一家可能刚把它删掉（长度不一致）或写长了
            val have = if (part.isFile) part.length() else 0L
            val url = buildString {
                append("https://").append(host)
                append("/media/photos/").append(photoId).append('/').append(name)
                if (vParam.isNotEmpty()) append("?v=").append(vParam)
            }
            val idx = JmApiClient.IMAGE_DOMAINS.indexOf(host)
            try {
                val len = fetchToPartOnce(url, part, have)
                if (len <= 0L) throw ImageFetchException(true, 0, "空响应体")
                // 只有在「按整张长度也说得过去」时才闻内容：模型里 <512B 一律算可疑，
                // 但续传刚追加了几百字节的 .part 也是这个尺寸 —— 直接判坏会删掉进度、
                // 每次重试都从头再来，反而更慢。
                if (len >= MIN_IMAGE_BYTES && isLikelyErrorPayload(part)) {
                    // 200 也可能是「限流页 / 维护页」——按图片解码出来就是一堆坏像素，
                    // 与其污染书架，不如当场丢弃重试。
                    part.delete()
                    throw ImageFetchException(true, 200, "内容不是图片（疑似错误页）")
                }
                if (idx >= 0) markDomainOk(idx)
                return len to host
            } catch (e: ImageFetchException) {
                lastErr = e
                if (idx >= 0) markDomainFail(idx, e)
                if (!e.retryable) throw e
                // 回退日志降级为 verbose —— 并发分散后容易刷屏
                JmDebug.w(TAG) { "图片域名 " + host + " 失败（photo=" + photoId + "）：" + e.message }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // 取消/超时是控制流，不是"这张图失败" —— 包成可重试异常会把取消吞掉，
                // 表现为"点了取消还在下"。
                throw e
            } catch (e: Exception) {
                val wrapped = ImageFetchException(true, 0, e.message ?: e.javaClass.simpleName)
                lastErr = wrapped
                if (idx >= 0) markDomainFail(idx, e)
                JmDebug.w(TAG) { "图片域名 " + host + " 异常（photo=" + photoId + "）：" + wrapped.message }
            }
        }
        throw lastErr ?: ImageFetchException(true, 0, "所有图片域名都不可用")
    }

    /**
     * 对**单个域名**发一次请求（可能带 Range），把结果落到 [part]。
     *
     * @param have 本地已有字节数；> 0 时带 `Range: bytes=have-`，服务端回 206 就只传增量
     * @return 落盘后 .part 的总字节数
     */
    private fun fetchToPartOnce(url: String, part: File, have: Long): Long {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            // JM 的图片校验 Referer —— jmcomic 把它写死为 18comic.vip
            .header("Referer", REFERER)
            .apply { if (have > 0L) header("Range", "bytes=" + have + "-") }
            .build()
        return http.newCall(req).execute().use { resp ->
            val code = resp.code
            part.parentFile?.mkdirs()
            when {
                // ── 服务端支持续传：只传剩下的部分，追加到 .part 尾部 ──
                code == 206 -> {
                    FileOutputStream(part, true).use { out ->
                        resp.body?.byteStream()?.copyTo(out) ?: error("空响应体")
                    }
                    val total = parseContentRangeTotal(resp.header("Content-Range") ?: "")
                    val len = part.length()
                    if (total > 0L && len != total) {
                        // 长度对不上 = .part 本身是脏的（上次写到一半被杀）。
                        // 继续追加只会得到一张永远解不开的图 → 整张丢掉重来。
                        part.delete()
                        throw ImageFetchException(true, code, "续传长度不一致：$len/$total")
                    }
                    return@use len
                }
                // ── 服务端忽略 Range（或不支持 206）→ 回退整张重下 ──
                code == 200 -> {
                    FileOutputStream(part, false).use { out ->
                        resp.body?.byteStream()?.copyTo(out) ?: error("空响应体")
                    }
                    val len = part.length()
                    val expect = resp.body?.contentLength() ?: -1L
                    if (expect > 0L && len != expect) {
                        part.delete()
                        throw ImageFetchException(true, code, "长度不一致：$len/$expect")
                    }
                    return@use len
                }
                // ── Range 越界：源站换了图 / .part 比源文件还长 → 删掉从头下 ──
                code == 416 -> {
                    part.delete()
                    throw ImageFetchException(true, code, "HTTP 416（Range 越界，改为整张下载）")
                }
                // ── 限流：**降速重试**，不是失败 ──
                // 把 429/403 当成「这张图坏了」会让整本缺页；源站真实语义是
                // 「你太快了」，正确处置是全局降并发 + 退避，等窗口过去再继续。
                code == 429 || code == 403 -> {
                    onServerThrottle(code, resp.header("Retry-After")?.toLongOrNull() ?: 0L)
                    throw ImageFetchException(true, code, "HTTP $code（限流，降速后重试）")
                }
                code in 500..599 -> throw ImageFetchException(true, code, "HTTP $code（服务端错误）")
                else -> throw ImageFetchException(false, code, "HTTP $code（不可重试）")
            }
        }
    }

    /**
     * 在**未冷却**的域名里随机挑一个起点（v1.8.7）。
     *
     * 全部都在冷却时（极端情况，说明网络整体挂了）退化为全域随机，
     * 至少不会卡在一个永远不动的域名上。
     */
    /**
     * 域名是否处于健康状态（不在冷却期）。
     *
     * 注意 `domain` 可能是接口直接给的域名（不在内置列表里），一律视为健康。
     */
    private fun isDomainHealthy(domain: String): Boolean {
        val idx = JmApiClient.IMAGE_DOMAINS.indexOf(domain)
        if (idx < 0) return true
        return (domainCooldownUntil[idx] ?: 0L) <= System.currentTimeMillis()
    }

    /**
     * 在**未冷却**的域名里随机挑一个起点（v1.8.7）。
     *
     * 全部都在冷却时（极端情况，说明网络整体挂了）退化为全域随机，
     * 至少不会卡在一个永远不动的域名上。
     */
    private fun pickStartDomainIndex(n: Int): Int {
        if (n <= 1) return 0
        val now = System.currentTimeMillis()
        val healthy = (0 until n).filter { (domainCooldownUntil[it] ?: 0L) <= now }
        val pool = if (healthy.isEmpty()) (0 until n).toList() else healthy
        return pool.random()
    }

    /** 域名成功 → 清掉失败计数与冷却（v1.8.7）。 */
    private fun markDomainOk(index: Int) {
        domainFailStreak.remove(index)
        domainCooldownUntil.remove(index)
    }

    /**
     * 域名失败 → 累计失败次数，达阈值进入冷却（v1.8.9 起阈值 = 1）。
     *
     * ── v1.8.9 两处修正 ──
     * **① 阈值 2 → 1。** 真机上 `cdn-msp3.jmapinodeudzn.net` 不可用，
     * 阈值 2 意味着前两张图要各浪费一次 8 秒超时才开始避开它。
     * 偶发抖动误判的代价只是"10 分钟内少一个候选"，远小于持续白等超时的代价。
     *
     * **② 日志节流。** 原来 24 个并发可能**同时**失败、同时打同一条日志
     * （实测刷了 10+ 条），而且因为 `markDomainFail` 里会清零计数，
     * 后到的协程又从 0 累加 → 形成刷屏循环。现在同一个域名 60 秒内只记一次。
     */
    private fun markDomainFail(index: Int, err: Throwable? = null) {
        val streak = (domainFailStreak[index] ?: 0) + 1
        domainFailStreak[index] = streak
        if (streak < DOMAIN_FAIL_THRESHOLD) return
        val host = JmApiClient.IMAGE_DOMAINS.getOrNull(index)
        domainCooldownUntil[index] = System.currentTimeMillis() + DOMAIN_COOLDOWN_MS
        domainFailStreak.remove(index)
        // ── v1.8.9：失败**原因**分类统计（诊断用）──────────────────────
        // 没有原因就分不清"被限流"和"网络慢"，而这两者的对策完全相反
        // （限流要降并发，网络慢要加超时）。按 host 归类，最后一次打印各类计数。
        val kind = when (err) {
            null -> "空响应"
            is java.net.SocketTimeoutException -> "超时"
            is java.net.UnknownHostException -> "DNS解析失败"
            is java.net.ConnectException -> "连接失败"
            is javax.net.ssl.SSLException -> "TLS失败"
            else -> (err.message ?: err.javaClass.simpleName).take(40)
        }
        domainFailKinds.computeIfAbsent(index) { java.util.concurrent.ConcurrentHashMap() }
            .merge(kind, 1, Int::plus)
        val now = System.currentTimeMillis()
        val last = lastDomainLog.getOrDefault(index, 0L)
        if (now - last < DOMAIN_LOG_THROTTLE_MS) return
        lastDomainLog[index] = now
        val breakdown = domainFailKinds[index]?.entries?.joinToString { "${it.key}×${it.value}" } ?: ""
        Log.w(
            TAG,
            "图片域名 [$index] $host 不可用 → 冷却 ${DOMAIN_COOLDOWN_MS / 60_000} 分钟，" +
                "期间只尝试其余域名。失败原因：$breakdown"
        )
    }

    /**
     * 把加扰的 JPEG 字节流还原为正常图片字节流。
     *
     * `num <= 0` 表示该图未加扰，原样返回。还原后以 JPEG 95% 写出（漫画是照片类内容，
     * 95% 几乎不可见损失）。真机核验（2026-10-06）：926×1331、`num=6`（`1331 % 6 = 5`，
     * 正好覆盖「除不尽有余数」的分支），图片顺序与原版完全一致。
     */
    private suspend fun descrambleJpeg(raw: ByteArray, num: Int): ByteArray {
        // v1.8.4：解码 + JPEG 重编码是**纯 CPU + 大内存**操作 ——
        // 一张 1200×1700 的图解码后约 8MB（ARGB_8888），再 95% 重编码要几百毫秒。
        // 图片并发开到 12 时若 12 张同时编解码，会瞬间吃掉上百 MB 并打满 CPU，
        // 引发 GC 抖动、把网络线程饿死 → 吞吐周期性掉到很低（"时好时坏"）。
        // 这里限制同时编解码的路数；**网络下载仍然全并发**，不受这个闸门影响。
        descrambleSem.acquire()
        try {
            val bmp: Bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return raw
            val fixed = ImageScrambler.decode(bmp, num)
            if (fixed === bmp) {
                bmp.recycle()
                return raw
            }
            val bos = ByteArrayOutputStream(raw.size)
            fixed.compress(Bitmap.CompressFormat.JPEG, 95, bos)
            fixed.recycle()
            bmp.recycle()
            return bos.toByteArray()
        } finally {
            descrambleSem.release()
        }
    }

    /** 从首图 URL 里取 `v=` 参数（2023-07-14 起必需，缺失会返回空数据）。 */
    private fun extractV(dataOriginal0: String): String {
        if (dataOriginal0.isBlank()) return ""
        val i = dataOriginal0.indexOf("?v=")
        if (i < 0) return ""
        val tail = dataOriginal0.substring(i + 3)
        val amp = tail.indexOf('&')
        return if (amp >= 0) tail.substring(0, amp) else tail
    }

    /**
     * 写入进度文件（与 Python 侧 `jm_bridge._write_progress_file` 同格式同路径）。
     * 卡死检测靠 `mtime` 判断"长时间无更新"，因此每张图后都要写一次。
     */
    private fun writeProgress(
        albumId: Int,
        status: String,
        done: Int,
        total: Int,
        bytes: Long,
        /** >0 = 预计剩余秒数；0 = 已到终态不再显示；-1 = 还算不出来（刚起步，样本不足）。
         *  进度文件是下载管理**唯一**的读取源，ETA 不落盘就只能靠界面自己瞎猜。 */
        etaSec: Long = -1L,
        /** 失败/取消的可读原因。空串 = 无错误（不要写进 JSON，避免残留旧错误）。 */
        error: String = "",
        /** 失败性质："fatal"（换了域名重试也没用，如 404/410/鉴权）或 "retryable"。 */
        errorKind: String = "",
        /** 已完成章节数（0 = 还不知道）。章节级进度比图片数更接近用户对整本的直觉。 */
        chapters: Int = 0,
        /** 总章节数（0 = 还没排到章节清单，界面据此判断要不要显示「章节 x/y」）。 */
        chaptersTotal: Int = 0,
    ) {
        runCatching {
            val dir = File(saveDir, ".jm_progress")
            if (!dir.isDirectory && !dir.mkdirs()) return
            val f = File(dir, "$albumId.json")
            val o = org.json.JSONObject()
                .put("status", status)
                .put("done", done)
                .put("total", total)
                .put("bytes", bytes)
                .put("etaSec", etaSec)
                .put("mtime", System.currentTimeMillis())
                .put("chapters", chapters)
                .put("chaptersTotal", chaptersTotal)
            // 错误字段只在真有错误时写：进度文件每次整体重写，
            // 无条件写空串会把"上一轮失败原因"和"这一轮正常"混在一起，读方无法区分。
            if (error.isNotEmpty()) o.put("error", error)
            if (errorKind.isNotEmpty()) o.put("errorKind", errorKind)
            f.writeText(o.toString())
            // v1.7.3：整本完成后盖「解扰算法版本」章，供下次判断是否需要自愈重下
            if (status == "DONE") {
                runCatching {
                    File(File(saveDir, albumId.toString()), VER_FILE)
                        .writeText(DESC_VERSION.toString())
                }
            }
        }.onFailure { Log.w(TAG, "写进度文件失败", it) }
    }

    /**
     * 外部改写进度文件的状态（用户暂停 / 界面判定中断）。
     *
     * 为什么外部要能动这个文件：`.jm_progress/{id}.json` 是「下到哪了」的唯一真源，
     * `DownloadManager.resumePendingDownloads()` 只认它（downloads 行可能被用户清空）。于是：
     *   · 「暂停」若只写 DB —— 杀进程重启后进度文件仍是 DOWNLOADING 且 done<total，
     *     会被当成未完成任务自动续传，暂停等于白按；
     *   · 「10 分钟无进展」这类界面侧判定，原因也只有落进这个文件才读得回来
     *     （downloads 表刻意没有 error 列，不为一句提示再赌一次表迁移）。
     *
     * 只改状态类字段，done/total/bytes 原样保留 —— 断点续传全靠它们。
     * 文件不存在时什么都不做：预取阶段还没写过进度，DB 行足以表达状态。
     */
    fun markStatus(albumId: Int, status: String, error: String = "", errorKind: String = "") {
        runCatching {
            val f = File(File(saveDir, ".jm_progress"), "$albumId.json")
            if (!f.exists()) return
            val o = org.json.JSONObject(f.readText())
            o.put("status", status)
            o.put("etaSec", 0L)          // 已停下的任务不该再显示倒计时
            o.put("mtime", System.currentTimeMillis())
            if (error.isNotEmpty()) o.put("error", error) else o.remove("error")
            if (errorKind.isNotEmpty()) o.put("errorKind", errorKind) else o.remove("errorKind")
            f.writeText(o.toString())
        }.onFailure { Log.w(TAG, "改写进度状态失败", it) }
    }

    internal companion object {   // v1.7.9：internal 以便 DownloadManager 读取并发常量
        /** 用户暂停：只存在于进度文件与 downloads 行，下载引擎本身不认识这个状态。 */
        const val STATUS_PAUSED = "PAUSED"

        const val TAG = "NativeAlbumDl"

        /**
         * 图片级并发**默认值**。
         *
         * ── v1.8.7 改 6→16；v1.8.9 再改 16→**24**（都是拍脑袋，实测后定的）──
         *
         * v1.8.9 在本机做了基准测试（30 张真实图 / CDN 边缘缓存已预热 / 每组取 2 次最好成绩）：
         *
         * | 图片并发 | 吞吐 |
         * |---|---|
         * | 1 | 36.8 KB/s |
         * | 2 | 62.7 KB/s |
         * | 4 | 81.5 KB/s |
         * | 6 | 107 KB/s |
         * | 12 | 210 KB/s |
         * | 16 | 477 KB/s |
         * | 24 | **681 KB/s** |
         * | 30（jmcomic 默认） | ≈ 1 MB/s |
         *
         * 用户实测「Python 轻量版能稳 1 MB/s」—— 轻量版走 jmcomic，
         * 它的 `download.threading.image` 默认就是 **30**（全局共享，见 [imgConcurrency] 语义）。
         * 我们取 24：已能到 681 KB/s，再往上对手机 CPU/内存压力大
         * （每张图解码后约 8MB，24 路同解码峰值 200MB+），留 24 作为默认。
         */
        const val DEFAULT_IMAGE_CONCURRENCY = 24

        /** 图片级并发**上限**（设置页最大只能选到它）。对齐官方 30。 */
        const val MAX_IMAGE_CONCURRENCY = 128

        // ── v2.2.0：断点续传 / 退避 / 限流 / 存储的调参面 ──────────────

        /** 单张图**取图**的最大尝试次数（整张重下，不含解扰失败）。3 次约覆盖 2s+4s 的退避。 */
        const val MAX_IMAGE_ATTEMPTS = 3

        /** 退避基数：第 n 次重试等 base × 2^(n-1)（400ms → 800ms → 1.6s…，封顶 8s）。 */
        const val BACKOFF_BASE_MS = 400L
        const val BACKOFF_MAX_MS = 8_000L

        /** 抖动比例 ±30%：避免同一批失败图在同一毫秒再次撞向同一台 CDN。 */
        const val JITTER_RATIO = 0.3

        /** 半张图的临时文件后缀；与目标同目录，保证改名是同盘原子操作。 */
        const val PART_SUFFIX = ".part"

        /** 解扰后的中间文件后缀（同样靠改名落定，避免半张图被读到）。 */
        const val TMP_SUFFIX = ".tmp"

        /** 超过这个年龄的 .part 视为废弃任务（续传价值按分钟计，不按天计）。 */
        const val STALE_PART_MS = 30 * 60_000L

        /** 预留空间：任何时刻都给系统留出可写余量，否则日志/DB 写入也会开始报错。 */
        const val DISK_RESERVE_BYTES = 64L * 1024 * 1024

        /** 单页大小的**保守**估计（实际多为 200KB~1MB，宁高勿低才拦得住 ENOSPC）。 */
        const val EST_IMAGE_BYTES = 1_500_000L

        /** 小于它的响应体一律当坏数据（16 字节是探测魔数所需的最小长度）。 */
        const val MIN_IMAGE_BYTES = 512L

        /** 429/403 之后软上限维持多久（取 Retry-After 与它的较大值）。 */
        const val THROTTLE_HOLD_MS = 20_000L

        /** 软上限的下限：再低就等于串行了，弱网也没有收益。 */
        const val MIN_THROTTLE_LIMIT = 4

        /** 限流日志节流：24 路并发可能同时收到 429，不节流就是刷屏。 */
        const val THROTTLE_LOG_INTERVAL_MS = 30_000L

        /** 令牌等待轮询间隔（15ms ≈ 66 次/秒，满载时开销可忽略）。 */
        const val TOKEN_POLL_MS = 15L

        /** 多本并行时每本至少保底的名额：低于它就等于这本轮空转。 */
        const val MIN_PER_BOOK_IMAGES = 4

        /**
         * v1.8.7 之前的默认值（v1.7.9 起的 6）。
         *
         * 保留它只为做**一次性升级**：老用户的 DB 里已经持久化了 `"max_concurrent_downloads=6"`，
         * 改默认值对他们无效。而 6 已从 v1.8.7 的档位（4/8/16/24/32）里移除，
         * 所以读到 6 必然是"老默认值"而非用户主动选的 → 直接提到 16。
         */
        const val LEGACY_DEFAULT_IMAGE_CONCURRENCY = 6

        /**
         * 章节清单并发拉取路数（v1.8.4 引入 6；v1.8.6 提到 8）。
         *
         * 真机实测单次 `/chapter` 要 4~8 秒（接口本身慢），43 章在 6 路下要 55 秒。
         * 提到 8 路 + 跳过现代本子多余的 `/chapter_view_template`，清单阶段 ≈ 降到 1/3。
         */
        const val CHAPTER_FETCH_CONCURRENCY = 8

        /** 章节清单缓存有效期（v1.8.4）。watchdog 续下/重下时免掉重复预热。 */
        const val CHAPTER_CACHE_TTL_MS = 10 * 60_000L

        /**
         * 同时做「解码 + JPEG 重编码」的路数上限（v1.8.4 引入，**v1.8.5 从 3 放宽到 6**）。
         *
         * 这一步是纯 CPU + 大内存，完全不限流（12 路全上）会有内存压力和 GC 抖动；
         * 但定得太低（3）会直接变成吞吐瓶颈。v1.8.5 起网络取图已与解扰解耦
         * （网络位在取图完成时就释放），所以这里的数值只影响解扰本身的吞吐，
         * 取 6 与常见 8 核 SoC 的解码并行度匹配。
         */
        const val DESCRAMBLE_CONCURRENCY = 12

        /**
         * 单张图取回耗时超过此值 → **只记日志**（v1.8.7 起不再触发域名切换）。
         *
         * 域名调度改为「随机分散 + 失败冷却」后，慢不再需要单独惩罚 ——
         * 负载本来就摊在 6 个 CDN 上，慢域名自然只占 1/6 份额。
         */
        const val SLOW_IMAGE_MS = 15_000L

        /** 域名连续失败多少次进入冷却（v1.8.7 定 2；**v1.8.9 改为 1**）。 */
        const val DOMAIN_FAIL_THRESHOLD = 1

        /**
         * 域名冷却时长（v1.8.9：10 → 30 分钟）。
         *
         * 真机上 `cdn-msp3.jmapinodeudzn.net` 确实不可用（PC 上却正常），
         * 说明是**该手机网络下**的问题，可能持续很久 → 冷却拉长，
         * 避免每10 分钟重新踩一次。
         */
        const val DOMAIN_COOLDOWN_MS = 30 * 60_000L

        /** 同一域名的失败日志节流间隔（v1.8.9，避免 24 并发同时失败刷屏）。 */
        const val DOMAIN_LOG_THROTTLE_MS = 60_000L

        /** 图片解扰算法版本（引用 ImageScrambler，保证单一真源）。 */
        const val DESC_VERSION = ImageScrambler.ALGO_VERSION

        /** 记录解扰算法版本的标记文件名。 */
        const val VER_FILE = ImageScrambler.VER_MARKER
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
        const val REFERER = "https://18comic.vip/"

        /**
         * 域名健康度（v1.8.7）：host 下标 → 连续失败次数。
         *
         * 达 [DOMAIN_FAIL_THRESHOLD] 次即进冷却、计数清零。
         * 进程级记忆（by lazy 单例下静态等价），重启下载后仍有效。
         */
        private val domainFailStreak = ConcurrentHashMap<Int, Int>()

        /** 域名冷却截止时刻（v1.8.7）：host 下标 → epochMillis。 */
        private val domainCooldownUntil = ConcurrentHashMap<Int, Long>()

        /** 各域名上次打印失败日志的时刻（v1.8.9，用于节流）。 */
        private val lastDomainLog = ConcurrentHashMap<Int, Long>()

        /**
         * 各域名的失败原因分类计数（v1.8.9，诊断用）。
         *
         * `host下标 -> ("超时" | "连接失败" | "HTTPxxx" ...) -> 次数`
         * 没有它就分不清「被源站限流」和「网络本身慢」—— 而这两者对策完全相反。
         */
        private val domainFailKinds =
            ConcurrentHashMap<Int, ConcurrentHashMap<String, Int>>()

        /**
         * 章节详情缓存：`photoId -> (取回时刻, ChapterDetail)`（v1.8.4）。
         *
         * 命中缓存就不再打 `/chapter`，watchdog 续下 / 断点续传 / 同一本重试
         * 都不必重新串行问一遍所有章节。
         */
        private val chapterDetailCache =
            ConcurrentHashMap<Int, Pair<Long, JmApiClient.ChapterDetail>>()
    }

    /**
     * 解扰并发闸门实例（v1.8.4）。
     *
     * 放在实例里而不是 companion：by lazy 单例下等价，但实例字段语义更清晰，
     * 也便于将来按设备内存动态调整 [DESCRAMBLE_CONCURRENCY]。
     */
    private val descrambleSem = Semaphore(DESCRAMBLE_CONCURRENCY)

    // ── v1.8.9：全局共享的图片并发闸门（跨书）──────────────────────────
    //
    // 为什么要令牌式而不是 `Semaphore`：
    //  kotlinx 的 Semaphore **许可数在构造时固定**，改配置就得重建；
    //  而下载进行中重建会让挂在旧 Semaphore 上的协程**永远等不到许可 → 死锁**。
    // 令牌式把「上限」变成可变原子量，改配置时立刻生效，且不可能死锁：
    //     许可 = `tokens.get() < tokenLimit.get()`
    //     竞争 = `compareAndSet` 抢票
    //     等待 = `delay(15)` 轮询重试
    // 满载时轮询开销可忽略（每个等待协程约 66 次/秒），换取的是配置动态生效 + 零竞态。
// ★ v1.8.9 首版曾把 `tokens` 初始化成 `DEFAULT_IMAGE_CONCURRENCY`（24）——
//   那其实是「上限」，不是「已占用数」。于是 `tokens < tokenLimit` 在启动时就是
//   `24 < 24` = false → **所有协程永远拿不到名额 → 0 并发卡死**。
//   真机启动日志当场抓到：「全局图片并发上限 → 24（当前在飞 24）」（此时零下载在跑）。
//   `tokens` 是**已占用计数**，初始必须为 0。
private val tokens = AtomicInteger(0)
private val tokenLimit = AtomicInteger(DEFAULT_IMAGE_CONCURRENCY)
private val tokenLock = Any()

    /** 当前在飞的图片下载数（诊断用）。 */
    val inFlightImages: Int get() = tokens.get()

    /** 当前的全局图片并发上限（诊断用）。 */
    val imageConcurrencyLimit: Int get() = tokenLimit.get()

    /**
     * 设置页改动并发后由 [DownloadManager.refreshConcurrency] 调用，**立即生效**
     * （下一张图就能感觉到，不必等下一本 / 下一章）。
     */
    fun updateImageConcurrency(n: Int) {
        val t = n.coerceIn(1, MAX_IMAGE_CONCURRENCY)
        synchronized(tokenLock) { tokenLimit.set(t) }
        Log.i(TAG, "全局图片并发上限 → $t（当前在飞 ${tokens.get()}）")
    }

    // ── v2.2.0：每本书的在飞张数 ─────────────────────────────────────
    // 只有全局名额时，先起跑的那本会把名额吃满，后入队的书一直拿不到位置，
    // 界面上就是「排队里的书永远 0%」。按书限一份，才能真正多本并行。
    private val bookInFlight = ConcurrentHashMap<Int, AtomicInteger>()

    // ── v2.2.0：源站限流时的临时软上限 ───────────────────────────────
    // tokenLimit 是**策略上限**（设置页 / 调速器给的）。429/403 说明这个上限对源站偏高，
    // 于是再叠一层临时软上限：降 25%、维持一段时间、到期自动放开。
    // 为什么不直接改 tokenLimit —— 那会把用户设置的档位冲掉，恢复时只能靠猜。
    @Volatile private var throttleLimit = Int.MAX_VALUE
    @Volatile private var throttleUntilMs = 0L
    private var lastThrottleLogMs = 0L

    /** 真正生效的全局图片并发 = min(策略上限, 限流软上限)。 */
    private fun effectiveImageLimit(): Int {
        if (throttleUntilMs <= System.currentTimeMillis()) {
            throttleLimit = Int.MAX_VALUE
            return tokenLimit.get()
        }
        return minOf(tokenLimit.get(), throttleLimit).coerceAtLeast(MIN_THROTTLE_LIMIT)
    }

    /**
     * 源站回了 429/403：**降速**而不是把这张图判死（v2.2.0）。
     *
     * 同时通知调速器 —— 否则它每 2 秒看到吞吐回升就想把并发加回去，
     * 一边降一边加，结果就是持续被限流、持续重试，速度反而更差。
     */
    private fun onServerThrottle(status: Int, retryAfterSec: Long) {
        val now = System.currentTimeMillis()
        synchronized(tokenLock) {
            val base = effectiveImageLimit()
            throttleLimit = (base * 3 / 4).coerceAtLeast(MIN_THROTTLE_LIMIT)
            throttleUntilMs = now + maxOf(THROTTLE_HOLD_MS, retryAfterSec * 1000L)
        }
        runCatching {
            com.example.jmreader.data.repository.AdaptiveDownloadTuner
                .onThrottle(if (status == 429) "429" else "403")
        }
        if (now - lastThrottleLogMs >= THROTTLE_LOG_INTERVAL_MS) {
            lastThrottleLogMs = now
            Log.w(
                TAG,
                "源站限流 HTTP " + status + " → 全局图片并发软上限 " + throttleLimit +
                    "，维持 " + ((throttleUntilMs - now) / 1000L) + "s 后自动放开"
            )
        }
    }

    /**
     * 每本书能同时用掉多少名额。
     *
     * 只有一本在跑时放开到全局上限（单本最需要并发：实测 24 并发 ≈ 681KB/s）；
     * 多本并行时按本数均分，下限 [MIN_PER_BOOK_IMAGES] —— 保证每本都能推进，
     * 而不是让一本独占全部带宽、其余本书停在 0%。
     */
    private fun perBookLimit(globalLimit: Int): Int {
        val books = bookInFlight.size.coerceAtLeast(1)
        if (books <= 1) return globalLimit
        return (globalLimit / books).coerceAtLeast(MIN_PER_BOOK_IMAGES)
    }

    /** 占一个图片下载名额（同时受全局上限与该书上限约束）。 */
    private suspend fun acquireImgSlot(albumId: Int) {
        while (true) {
            synchronized(tokenLock) {
                val limit = effectiveImageLimit()
                val mine = bookInFlight.getOrPut(albumId) { AtomicInteger(0) }
                if (tokens.get() < limit && mine.get() < perBookLimit(limit)) {
                    tokens.incrementAndGet()
                    mine.incrementAndGet()
                    return
                }
            }
            delay(TOKEN_POLL_MS)
        }
    }

    /** 归还名额。只在**确实占到**之后调用（调用方用 acquired 标记兜住取消路径）。 */
    private fun releaseImgSlot(albumId: Int) {
        synchronized(tokenLock) {
            tokens.decrementAndGet()
            val mine = bookInFlight[albumId]
            if (mine != null && mine.decrementAndGet() <= 0) bookInFlight.remove(albumId)
        }
    }
}
