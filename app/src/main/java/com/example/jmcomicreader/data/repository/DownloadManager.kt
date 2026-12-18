package com.example.jmreader.data.repository

import android.util.Log
import com.example.jmreader.data.api.JmApiClient
import com.example.jmreader.data.image.NativeAlbumDownloader
import com.example.jmreader.data.local.AppDatabase
import com.example.jmreader.data.local.Book
import com.example.jmreader.data.local.Chapter
import com.example.jmreader.data.local.Download
import com.example.jmreader.data.log.DownloadEventLog
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Job
import kotlin.coroutines.coroutineContext
// v2.0：`kotlinx.coroutines.sync.Semaphore` 已随 Semaphore 排队方案一起移除 ——
// 它的许可泄漏缺陷（acquire 后、try 前被取消 → finally 不存在）是「排队永远不动」的根因，
// 历史教训完整保留在本类头部的注释里。
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import com.example.jmreader.data.api.JmApiHost

/**
 * 实时下载进度（图片级，真源是 `.jm_progress/{albumId}.json`）。
 *
 * 全部字段都来自那一个文件 —— DB 的 downloads 行只有状态与章节计数，
 * 页级数字/失败原因/ETA 都在进度文件里，避免为它们再加一次表迁移。
 */
data class DownloadProgress(
    val status: String,   // DOWNLOADING | DONE | FAILED | CANCELLED | NOT_FOUND
    val done: Int,         // 已完成图片数
    val total: Int,        // 总图片数
    val bytes: Long,       // 累计已下载字节数
    val speed: Float,      // 瞬时速度（字节/秒，指数平滑）
    val mtime: Long = 0L,  // 进度文件最后修改时间(ms)，用于判定下载是否已中断（长时间无更新=死任务）
    /** 预计剩余秒数：-1 = 还算不出来（刚起步），0 = 已到终态。 */
    val etaSec: Long = -1L,
    /** 可读的失败/取消原因（空串 = 没出错）。下载管理直接把它显示给用户。 */
    val error: String = "",
    /** 失败性质："fatal" = 换域名重试也没用（404/410/鉴权），"retryable" = 网络类可重试。 */
    val errorKind: String = "",
    /**
     * 整本总字节的估值（0 = 还不知道）。
     *
     * 进度文件只累计「已下字节」，没有总字节 —— 引擎是按张下的，总大小要全下完才知道。
     * 这里按「已下平均页大小 × 总页数」在数据层估一次，界面直接显示「已下 12.3 MB / 约 45 MB」。
     * 放在这里而不是界面里算：一旦两处各算一遍，稍有改动就会互相矛盾。
     */
    val estTotalBytes: Long = 0L,
    /**
     * 已完成章节数 / 总章节数（0 = 还不知道）。
     *
     * 下载是跨章统一并发池，没有"当前在第几章"，能如实给的只有「已完成 x/N 章」。
     * 章节按「本章所有页都到齐」计数，所以这个数只增不减、不会来回跳。
     */
    val chapters: Int = 0,
    val chaptersTotal: Int = 0,
)

/** 普通下载入口的受理结果（JM-12）：调用方据此区分「已入队」与「已完成，无需重下」。 */
enum class DownloadStartResult { QUEUED, ALREADY_DONE }

/**
 * 下载域：整本下载、进度轮询、取消/删除、下载后行为、状态纠正。
 * 从 JmRepository 拆出。
 *
 * @param saveDir 下载落盘目录
 * @param configProvider 读取配置（并发数等），由门面注入避免循环依赖
 * @param onDetailInvalidated 详情内存缓存失效回调（下载完成后 savedDir 变更需失效）
 */
class DownloadManager(
    db: AppDatabase,
    private val saveDir: String,
    private val configProvider: suspend (String) -> String?,
    private val onDetailInvalidated: (Int) -> Unit,
    // v1.16.1：根 Job 必须用 SupervisorJob。原来是裸 `CoroutineScope(Dispatchers.IO)`
    // —— 任一子协程的未捕获异常会**连带取消整个 scope**：watchdog、启动恢复、
    // 之后所有 dispatch 的 launch 全部变成「已取消态，body 不执行」，
    // 而 enqueue 还在照常往 pending/active 里放死任务 → 新点的下载全部静默卡住，
    // 只有重启（新进程新 scope）或……重下也不行。单本书翻车不得拖垮整个调度器。
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val downloadDao = db.downloadDao()
    private val bookDao = db.bookDao()

    // ── JM-10：下载失败后 5s 自动继续 ────────────────────────────────
    /** 已排定的自动重试 Job（按书）。用户取消/暂停/删除时必须撤销，否则会跟用户意图打架。 */
    private val autoRetryJobs = ConcurrentHashMap<Int, Job>()
    /** 连续自动重试次数（按书）。成功后清零；达上限后停手，避免线路整体故障时无限空转。 */
    private val autoRetryAttempts = ConcurrentHashMap<Int, Int>()
    /** 用户主动停止过（取消/暂停/删除）的书：不再自动重试，直到用户手动重下。 */
    private val userStopped = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    /**
     * 原生下载器（v1.2.8）：整本下载的纯 Kotlin 实现，用于「去掉 Python」。
     *
     * v1.4.0 起 Chaquopy 已整体移除，**没有 Python 兜底**：原生下载器是唯一路径，
     * 失败就如实标记失败、由用户在下载管理里重试。
     * （原 useNativeDownloader 开关与「失败回退 Python」分支已删，避免后人误判链路。）
     */

    private val nativeDownloader by lazy {
        NativeAlbumDownloader(
            api = JmApiClient,
            // ── v1.8.4：显式配置调度器与连接池 ──────────────────────────
            // OkHttp 默认 `maxRequestsPerHost = 5`、`connectionPool` 只保留 5 条空闲连接。
            // 图片并发开到 12 时，实际只有 5 条能真正并发，其余在 Dispatcher 里排队；
            // 而超出的连接用完即关 → 下一批又要重做 TCP + TLS 握手（每个 2~3 个 RTT），
            // 吞吐因此**周期性塌一下**再恢复，界面上就是"速度时好时坏"。
            // 这里把每 host 并发与空闲连接数都抬到 ≥ 图片并发上限。
            //
            // readTimeout 保持 60s。v1.8.4 曾缩到 30s 想"更早回收并发位"，
            // 但那对**弱网**是负优化：CDN 抖动时单张图读到 30 秒以上很常见，
            // 一超时就得换域名重下整张，反而更慢。v1.8.5 改回 60s。
            // ── v1.8.7：并发对齐官方客户端后，连接池/调度器也要跟上 ──────────
            // 官方 jmcomic 的 `image_concurrency = 30`，其 HTTP 客户端连接池就是 30。
            // 我们把图片并发提到 16（× 2 本 = 32）后，连接池若还停在 16，
            // 超出部分用完即关 → 反复 TLS 握手，等于又把并发压回去。
            //
            // connectTimeout 20s → **8s**：域名改为「健康域里随机挑」之后，
            // 万一批到真正不可用的域名，必须**尽快失败**才能快速回退到下一个；
            // 20 秒的连接超时会让一次误选白白吃掉 20 秒（与 JmApiHost 的 8s 对齐）。
            http = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .dispatcher(
                    okhttp3.Dispatcher().apply {
                        maxRequests = MAX_BOOK_CONCURRENCY * NativeAlbumDownloader.MAX_IMAGE_CONCURRENCY + 8
                        maxRequestsPerHost = NativeAlbumDownloader.MAX_IMAGE_CONCURRENCY + 4
                    }
                )
                .connectionPool(
                    // 空闲连接保留 5 分钟（OkHttp 默认值）。v1.8.4 曾设 1 分钟，
                    // 章节之间/重试间隙稍长就会把连接全丢掉 → 重新 TLS 握手。
                    // 容量按「书本并发 × 图片并发」的最大值给足，避免高并发下反复建连。
                    okhttp3.ConnectionPool(
                        NativeAlbumDownloader.MAX_IMAGE_CONCURRENCY + 16,
                        5,
                        TimeUnit.MINUTES
                    )
                )
                .build(),
            saveDir = File(saveDir),
            imgConcurrency = { imgConcurrency },
        )
    }

    /** v1.1.1：下载完成时把章节列表落库（此前只写 books，导致本地无章节 → 离线读不了）。 */
    private val chapterDao = db.chapterDao()

    // ════════════════════════════════════════════════════════════════
    // v2.0 下载队列：显式 FIFO + 单调度器（**取代 v14 的 Semaphore 方案**）
    //
    // ── 为什么要重构 ────────────────────────────────────────────────
    // 旧方案：每本书一个协程挂在 `Semaphore(MAX_BOOK_CONCURRENCY)` 上排队，
    // 它有一个**结构性缺陷**：
    //
    //     acquireBookSlot()          // ← 在 try 之外
    //     try { download() } finally { releaseBookSlot() }
    //
    // `acquireBookSlot` 内部是「sem.acquire() 成功 → 轮询 bookConcurrency（delay 250ms）」。
    // 如果协程恰好在轮询的 delay 处被取消（用户取消 / 作用域关闭），
    // CancellationException 会把 acquire 函数直接炸出去 —— **try 还没进，finally 不存在**，
    // 刚被 sem.acquire() 吃掉的许可就永远还不回去了。
    //
    // MAX_BOOK_CONCURRENCY = 2 → 泄漏 2 次后 Semaphore 永久枯竭：
    // 之后**所有**下载（包括手动点「重新下载」）都挂在 acquire() 上永远不动。
    // 表现就是用户报告的「**排队的漫画永远排队，只有重启 App 才能真的重下**」
    // —— 重启后 Semaphore 是新对象，名额"恢复"了。旧方案同时还有：
    //   · `cancelDownload()` 是**空函数**（没有 Job 引用，根本取消不了协程）
    //   · 一本下完，下一本要靠 delay(250) 轮询 + watchdog 5s 兜底才被推进
    //
    // ── 新方案 ─────────────────────────────────────────────────────
    //   pending : ConcurrentLinkedQueue<Int>    FIFO 等待队列（排队顺序的权威来源）
    //   active  : ConcurrentHashMap<Int, Job>   正在下载的任务（**持有 Job，可真取消**）
    //   dispatch(): 只要 active.size < bookConcurrency 就从 pending 头部取任务启动。
    //
    //   · **没有信号量** → 结构上不可能泄漏名额
    //   · 一本结束（成功/失败/取消）→ finally 里 active.remove + **立即 dispatch**，
    //     下一本马上开跑，不等 watchdog
    //   · 全部入口（导入批量 / 手动重下 / 启动恢复 / 老图自愈 / watchdog 续传）
    //     收口到 [enqueue]，同一本书在 pending+active 里最多一份
    // ════════════════════════════════════════════════════════════════

    /** FIFO 等待队列。排队顺序的权威来源。 */
    private val pending = java.util.concurrent.ConcurrentLinkedQueue<Int>()

    /** 正在下载的任务（albumId → Job）。持有 Job 才能**真正取消**（旧版 cancelDownload 是空函数）。 */
    private val active = java.util.concurrent.ConcurrentHashMap<Int, kotlinx.coroutines.Job>()

    /** dispatch 的互斥锁：防止「完成腾位」和「新入队」两个 dispatch 并发超发名额。 */
    private val dispatchLock = Any()

    /**
     * 本次运行是「用户手动的强制重下」。
     *
     * 为什么需要一个集合：跳过已完成书的判据写在 [downloadAlbumInternal] 里，
     * 而 QUEUED 落库是**异步**的 —— 强制重下时任务可能先被调度起来，
     * 那一刻 DB 里还写着 DONE，判据会把用户明确要求的重下当成"已完成"直接跳过。
     * 用 id 标记跨过这一段竞态，任务启动后立即清除。
     */
    private val forcedRuns = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()

    // ── v1.7.9：并发数改为设置页可调 ────────────────────────────────
    /** 同时在下载的本数（1~3，默认 2）。 */
    @Volatile
    private var bookConcurrency: Int = DEFAULT_BOOK_CONCURRENCY

    /** 图片级并发上限来源（设置页），转推给下载器的全局闸门。 */
    @Volatile
    private var imgConcurrency: Int = NativeAlbumDownloader.DEFAULT_IMAGE_CONCURRENCY

    /**
     * 从配置刷新并发设置（v1.7.9）。
     *
     * 由 `JmRepository.applyDownloadConcurrency()` 在启动与设置页改动时调用。
     * 范围：本数 1~[MAX_BOOK_CONCURRENCY]，图片 1~[NativeAlbumDownloader.MAX_IMAGE_CONCURRENCY]。
     */
    suspend fun refreshConcurrency() {
        val b = runCatching {
            configProvider("book_download_concurrency")?.toIntOrNull()
        }.getOrNull()?.coerceIn(1, MAX_BOOK_CONCURRENCY) ?: DEFAULT_BOOK_CONCURRENCY
        val raw = runCatching {
            configProvider("max_concurrent_downloads")?.toIntOrNull()
        }.getOrNull()
        val i = when {
            raw == null -> NativeAlbumDownloader.DEFAULT_IMAGE_CONCURRENCY
            // v1.8.7：老用户 DB 里存着旧默认值 6（v1.7.9 起的默认值），
            // 而 6 已不在新档位（4/8/16/24/32）中 —— 读到它就说明是"旧默认残留"
            // 而不是用户主动选的，直接提到新的默认值 16。
            raw == NativeAlbumDownloader.LEGACY_DEFAULT_IMAGE_CONCURRENCY ->
                NativeAlbumDownloader.DEFAULT_IMAGE_CONCURRENCY
            else -> raw.coerceIn(1, NativeAlbumDownloader.MAX_IMAGE_CONCURRENCY)
        }
        bookConcurrency = b
        imgConcurrency = i
        // v2.1.0：智能模式开关（默认开；写 0 关闭 = 退回纯手动并发）
        AdaptiveDownloadTuner.enabled =
            (configProvider("download_smart_concurrency")?.toIntOrNull() ?: 1) != 0
        // 把设置页的上限同步给调速器（它只会在这个天花板下自己找最优值）
        AdaptiveDownloadTuner.updateCeilings(i, SMART_MAX_BOOK_CONCURRENCY)
        // v1.8.9：把并发上限推给下载器的**全局共享闸门**，立即生效（不必等下一本）。
        // 同时打一条诊断日志，便于真机确认「全局上限」与「当前在飞数」。
        runCatching {
            nativeDownloader.updateImageConcurrency(i)
            // v2.5.8：日志打**真实生效**的本数并发 —— 智能模式下 dispatch() 用的是
            // AdaptiveDownloadTuner.currentBooks（受 SMART_MAX_BOOK_CONCURRENCY 约束），
            // 原来直接打 $b 会与真实值不符（例如设置 3 本、调速器当下只跑 1 本）。
            val effectiveBooks = if (AdaptiveDownloadTuner.enabled) {
                AdaptiveDownloadTuner.currentBooks.coerceIn(1, SMART_MAX_BOOK_CONCURRENCY)
            } else {
                bookConcurrency
            }
            val smartTag = if (AdaptiveDownloadTuner.enabled) " [智能调速生效]" else " [智能调速已关闭]"
            Log.i(
                TAG,
                "并发设置：全局图片 $i 个请求同时发出（不限单本；同时下 $effectiveBooks 本共享这 $i 个名额，" +
                    "用户设置 $b 本）$smartTag 当前在飞 ${nativeDownloader.inFlightImages}"
            )
        }
    }

    /** v1.7.9：启动时按配置初始化一次并发设置。 */
    init {
        scope.launch { runCatching { refreshConcurrency() } }
        // v2.1.0：智能下载调速 —— 每 2 秒采一次吞吐，按 AIMD 调图片并发与同时下载本数
        scope.launch {
            while (true) {
                delay(2_000)
                if (!AdaptiveDownloadTuner.enabled) continue
                if (active.isEmpty() && pending.isEmpty()) continue
                runCatching {
                    val (imgs, _) = AdaptiveDownloadTuner.onSample(
                        inFlight = nativeDownloader.inFlightImages,
                        queueDepth = pending.size,
                    )
                    if (imgs != nativeDownloader.imageConcurrencyLimit) {
                        nativeDownloader.updateImageConcurrency(imgs)
                    }
                    dispatch()
                }.onFailure { Log.w(TAG, "智能调速采样失败：${it.message}") }
            }
        }
    }

    /**
     * 把一组漫画加入下载队列（fire-and-forget，**立即返回**不阻塞调用方）。
     * 内部走 [enqueue] 统一收口：入队即写 QUEUED 记录（下载管理立刻可见），
     * 由调度器按 `bookConcurrency` 逐本启动，完成后落 DONE/书架。
     */
    fun enqueueAlbums(ids: List<Int>) {
        if (ids.isEmpty()) return
        // v2.1.0：一批批量下载开始时复位调速器（从保守值重新往上探）
        if (active.isEmpty() && pending.isEmpty()) AdaptiveDownloadTuner.reset()
        ids.forEach { enqueue(it) }
    }

    /**
     * 手动重下（下载管理卡片「重新下载」）。`force = true`：
     * 若该书正在下载，**先取消当前任务再重新入队**（旧实现会被去重挡住 = 点了没反应）。
     */
    suspend fun redownload(albumId: Int) = withContext(Dispatchers.IO) {
        // JM-10：用户手动重下 = 明确恢复意图，清除停止标记、重置重试计数、撤销待执行的自动重试，
        // 否则旧的延时 Job 可能在手动重下后再次入队，造成重复下载。
        clearManualStop(albumId)
        // JM-12：先摘出并等旧任务完全收尾，再入新队列。否则旧任务迟到的 finally
        // 可能清掉新任务的 forcedRuns，取消回调也可能把新进度覆盖成旧状态。
        val oldJob = synchronized(dispatchLock) { active.remove(albumId) }
        if (oldJob != null) {
            oldJob.cancel()
            oldJob.join()
        }
        // 旧任务的 finally 若看到 FAILED 可能刚排上自动重试；现在用户已明确手动重下，
        // 再清一次，避免 5 秒后新旧两条入队链相撞。
        clearManualStop(albumId)
        // 清掉上次 FAILED/PAUSED 的进度状态与错误原因，避免界面在新任务启动前
        // 读到旧终态并把 DB 误纠正回 FAILED。
        nativeDownloader.markStatus(albumId, "QUEUED")
        enqueue(albumId, force = true)
    }

    /**
     * 用户从失败 / 暂停状态手动继续（JM-12）：保留断点续传，不强制取消正在跑的任务，
     * 但必须清掉暂停/取消时留下的停止标记与重试计数，否则本次失败后不会再自动续传。
     */
    fun clearManualStop(albumId: Int) {
        userStopped.remove(albumId)
        autoRetryAttempts.remove(albumId)
        cancelAutoRetry(albumId)
    }

    /**
     * 整本下载到本地书架目录。
     *
     * v2.0 起本函数**只负责入队并立即返回**（真正的下载由调度器启动）——
     * 保持 suspend 签名是为了兼容现有调用方（`JmRepository` 透传、各 ViewModel
     * 的 `scope.launch { repo.downloadAlbum(id) }`）；本函数只挂起到「受理入队」，
     * 不等待整本下载完成。返回 [DownloadStartResult.ALREADY_DONE] 时不会产生队列任务。
     */
    suspend fun downloadAlbum(albumId: Int): DownloadStartResult = withContext(Dispatchers.IO) {
        // enqueue 的 DB 判空在异步 launch 里；这里先查一次，让 UI 能即时提示「已完成」。
        // 真正入队时仍有第二道幂等闸，两处任意一道生效都不会重复回源。
        val row = runCatching { downloadDao.get(albumId) }.getOrNull()
        if (row?.status == "DONE" && isAlbumContentPresent(albumId)) {
            logEvent(albumId, "跳过下载：JM 号入口提交时已完成且本地内容完整")
            return@withContext DownloadStartResult.ALREADY_DONE
        }
        // 暂停态不在 enqueue 的「可覆盖为 QUEUED」分支里；先把 DB 与进度文件
        // 同时改回排队，否则调度期间界面仍显示暂停，轮询也会按 PAUSED 丢弃进度。
        if (row?.status == NativeAlbumDownloader.STATUS_PAUSED) {
            markStatus(albumId, "QUEUED")
        }
        clearManualStop(albumId)
        enqueue(albumId)
        DownloadStartResult.QUEUED
    }

    /** 是否已完成且本地确有章节目录（剪贴板过滤重复候选 / UI 提示用）。 */
    suspend fun isDownloadComplete(albumId: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            downloadDao.get(albumId)?.status == "DONE" && isAlbumContentPresent(albumId)
        }.getOrDefault(false)
    }

    /**
     * 统一入队收口。
     *
     * @param force true = 用户手动重下：正在下载的先取消再重新入队；
     *              false = 一般入队：已在下载/已排队则忽略（去重）。
     */
    private fun enqueue(albumId: Int, force: Boolean = false) {
        // v2.1.2：一轮下载从「队列为空」开始时复位调速器（触发压测 / 回到保守起始值）
        if (active.isEmpty() && pending.isEmpty()) AdaptiveDownloadTuner.reset()
        // v1.16.1：队列变更整体纳入 dispatchLock —— 与 runDownload.finally 的
        // 「摘 entry + dispatch」互斥。否则强制重下的 `active.remove → pending.add`
        // 会和旧任务的迟到 finally 交错，dispatch 的 `active.containsKey → continue`
        // 把已 poll 的同一本书**直接丢弃** → 书落入「QUEUED 记录但不在任何队列」的
        // limbo（界面永远显示「排队中（队列第 N 位）」）。
        // 标记必须无条件打上：强制重下最常见的场景恰恰是「这本书状态是 DONE」，
        // 那时 active 里没有它、走不到下面的分支，判据稍后就会把它当已完成跳过。
        if (force) forcedRuns[albumId] = true
        synchronized(dispatchLock) {
            if (active.containsKey(albumId)) {
                if (!force) {
                    Log.i(TAG, "入队跳过：$albumId 正在下载中")
                    return
                }
                // 强制重下：取消当前任务。runDownload 的 finally 会腾位并重新 dispatch。
                // 这里只是把 Job 从 active 摘掉并 cancel，队列位置由下面重新排。
                active.remove(albumId)?.cancel()
                Log.i(TAG, "强制重下：$albumId 取消当前任务，重新入队")
            }
            if (pending.contains(albumId)) {
                if (!force) return
                pending.remove(albumId)     // 强制时挪到队尾重新排
            }
            pending.add(albumId)
        }
        // 入队即写 QUEUED 记录（v1.2.4 行为保持：下载管理里立刻可见，而不是毫无痕迹）。
        // ⚠️ v1.16.1：dispatch() 必须等这条落库之后 —— 原来是两条路各跑各的，
        // 迟到的 QUEUED 写会把已经 DOWNLOADING、甚至已 DONE 的记录覆盖回「排队中」
        // （幽灵排队：界面显示排队中，实际在下或已下完）。放进同一个 launch 里保序。
        scope.launch {
            var alreadyDone = false
            runCatching {
                val cur = downloadDao.get(albumId)
                // ── 幂等：已完成且内容还在 → 不产生任何任务 ──────────────
                // 同一本书的下载入口有好几个（列表页 / 详情页 / 批量导入 / 启动恢复），
                // 用户重复点、或两个入口撞在一起都很常见。若不拦，每次都会重新回源
                // 拉一遍章节清单（单本 30 章 = 30 次 RTT），然后逐张跳过 —— 纯粹的空转。
                // force（手动「重新下载」）例外：那是明确的「再来一次」。
                if (!force && cur?.status == "DONE" && isAlbumContentPresent(albumId)) {
                    alreadyDone = true
                } else if (cur == null || cur.status == "DONE" || cur.status == "FAILED" ||
                    cur.status == NativeAlbumDownloader.STATUS_PAUSED
                ) {
                    // 断点续传保留 done/total/bytes，只把旧终态与错误原因清掉。
                    nativeDownloader.markStatus(albumId, "QUEUED")
                    downloadDao.upsert(
                        Download(
                            bookId = albumId,
                            status = "QUEUED",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            if (alreadyDone) {
                // 它已经在上面的 synchronized 块里被放进 pending 了，这里必须摘掉 ——
                // 否则调度器会把它当普通任务启动，等于白跑一遍预热。
                synchronized(dispatchLock) { pending.remove(albumId) }
                logEvent(albumId, "跳过入队：已完成且本地内容完整")
                Log.i(TAG, "入队跳过：$albumId 已完成且本地内容完整")
                return@launch
            }
            dispatch()
        }
    }

    /**
     * 调度：只要 active 未满就把 pending 头部的任务启动。
     *
     * synchronized 保护「检查 active.size → poll → put」这个复合操作 ——
     * 「一本完成腾位」和「新任务入队」可能同时触发 dispatch，不加锁会超发名额。
     * 锁内只做 launch（非阻塞），不会有性能问题。
     */
    private fun dispatch() {
        synchronized(dispatchLock) {
            // v2.1.0：智能模式用调速器给的本数（≤ 用户设的天花板），关掉时就是原值
            val cap = if (AdaptiveDownloadTuner.enabled)
                AdaptiveDownloadTuner.currentBooks.coerceIn(1, SMART_MAX_BOOK_CONCURRENCY)
            else bookConcurrency
            while (active.size < cap) {
                val id = pending.poll() ?: break
                if (active.containsKey(id)) {
                    // v1.16.1：入队/摘除都已在同一把锁内，此状态理论不可达。
                    // 真出现了至少留个现场，别静默丢任务。
                    Log.w(TAG, "调度异常：$id 同时在 active 与 pending，跳过本轮")
                    continue
                }
                val job = scope.launch { runDownload(id) }
                active[id] = job
                Log.i(
                    TAG,
                    "调度：$id 开始下载（active=${active.size}/$cap，" +
                        "排队 ${pending.size} 本）"
                )
            }
        }
    }

    /**
     * 单本书的下载执行体（由调度器启动）。
     *
     * finally 里的 `active.remove + dispatch()` 是新架构的**心脏**：
     * 无论成功、失败还是被取消，都立即腾出名额并拉起下一本 ——
     * 旧架构这一步要靠 watchdog 每 5 秒轮询兜底。
     */
    private suspend fun runDownload(albumId: Int) {
        // v1.16.1：本协程自己的 Job —— finally 摘 active 时做身份校验。
        // cancelDownload / 强制重下是「先摘 entry 再 cancel」，旧任务的迟到 finally
        // 若无条件 remove，会把同书**新任务**的 entry 一起摘掉 → 新任务脱离监控 →
        // watchdog 之后取消它全是空转 → 同书重复并发下载不断累积。
        val self = coroutineContext[Job]!!
        try {
            downloadAlbumInternal(albumId)
        } catch (e: CancellationException) {
            throw e                      // 取消是正常路径，照旧抛出让协程收尾
        } catch (e: Throwable) {
            // v1.16.1：异常必须在这里收官。downloadAlbumInternal 会显式 throw e，
            // 一路逃出本协程就会连带取消整个 scope（见 scope 处注释）。
            // 在这里落 FAILED、腾位，调度器与其它书不受影响。
            Log.e(TAG, "下载任务异常收官：$albumId", e)
            logEvent(albumId, "❌ 任务异常收官：${e.message ?: e.javaClass.simpleName}")
            runCatching {
                downloadDao.upsert(
                    Download(bookId = albumId, status = "FAILED", createdAt = System.currentTimeMillis())
                )
            }
        } finally {
            // 摘 entry + 腾位 dispatch 在同一把锁内完成 —— 与 enqueue 的队列变更
            // 互斥，否则 dispatch 可能 poll 到「刚取消又入队」的同一本书并丢弃它。
            synchronized(dispatchLock) {
                active.remove(albumId, self)
                forcedRuns.remove(albumId)
                dispatch()
            }
            // JM-10：任务收官后统一判定 —— 成功清重试计数；失败则调度 5s 后自动续传。
            // 放在 finally（而非各失败分支）是为了覆盖所有失败落点：详情失败、
            // Outcome.Failed、落库异常、Throwable 收官，一处收口不遗漏。
            val finalStatus = runCatching { downloadDao.get(albumId)?.status }.getOrNull()
            if (finalStatus == "DONE") {
                autoRetryAttempts.remove(albumId)
                userStopped.remove(albumId)
            } else if (finalStatus == "FAILED") {
                scheduleAutoRetry(albumId)
            }
        }
    }

    /**
     * JM-10：失败后自动重试（5 秒后重新入队，断点续传，不从头下）。
     *
     * 设计要点：
     * - 只重试 "retryable"（网络类）失败；进度文件标 "fatal"（404/410/鉴权）的直接放弃 —— 换域名也没用。
     * - 连续重试有上限 [MAX_AUTO_RETRY]，防线路整体故障时无限空转；用户手动重下会重置计数。
     * - 用户主动取消/暂停/删除会撤销待执行重试（见 cancelAutoRetry / userStopped），不与用户意图打架。
     * - 延时结束再二次确认仍是 FAILED（期间可能已手动重下成功），避免重复入队。
     */
    private fun scheduleAutoRetry(albumId: Int) {
        if (autoRetryJobs.containsKey(albumId)) return   // 已排定，不重复
        if (albumId in userStopped) return                // 用户主动停过
        val attempt = (autoRetryAttempts[albumId] ?: 0) + 1
        if (attempt > MAX_AUTO_RETRY) {
            Log.w(TAG, "自动重试已达上限（$MAX_AUTO_RETRY 次）：$albumId，停止")
            logEvent(albumId, "⏹ 自动重试 $MAX_AUTO_RETRY 次仍失败，停止（可手动重试）")
            return
        }
        autoRetryAttempts[albumId] = attempt
        val job = scope.launch {
            try {
                delay(AUTO_RETRY_DELAY_MS)
                if (albumId in userStopped) return@launch
                val cur = runCatching { downloadDao.get(albumId) }.getOrNull()
                if (cur?.status != "FAILED") return@launch   // 期间已手动重下/成功
                // fatal 失败不重试：换域名也没用，如实停在 FAILED 让用户看到原因
                val prog = runCatching { getDownloadProgress(albumId) }.getOrNull()
                if (prog?.errorKind == "fatal") {
                    Log.w(TAG, "失败性质 fatal，不自动重试：$albumId（${prog.error}）")
                    logEvent(albumId, "⏹ 失败为 fatal（${prog.error}），不自动重试")
                    return@launch
                }
                Log.i(TAG, "自动重试 $attempt/$MAX_AUTO_RETRY：$albumId（5s 后断点续传）")
                logEvent(albumId, "↻ 失败后 5s 自动重试（第 $attempt 次）")
                enqueue(albumId, force = true)
            } finally {
                autoRetryJobs.remove(albumId)
            }
        }
        autoRetryJobs[albumId] = job
    }

    /** 撤销某书待执行的自动重试（用户取消/暂停/删除时调用）。 */
    private fun cancelAutoRetry(albumId: Int) {
        autoRetryJobs.remove(albumId)?.cancel()
    }

    private suspend fun downloadAlbumInternal(albumId: Int) {
        // 幂等第二道闸：即便有别的路径绕过 enqueue 直接拉起本任务（启动恢复、
        // 强制重下的迟到调用），已完成的书也不再回源确认章节清单 —— 那只是纯等待。
        val forced = forcedRuns.remove(albumId) == true
        if (!forced && isAlbumContentPresent(albumId) && downloadDao.get(albumId)?.status == "DONE") {
            logEvent(albumId, "跳过下载：已完成且本地内容完整")
            return
        }
        downloadDao.upsert(
            Download(bookId = albumId, status = "DOWNLOADING", createdAt = System.currentTimeMillis())
        )
        try {
            // v1.4.1：下载前先取一次详情（书名/作者/封面/章节）。
            // 详情拿不到就别白跑几百个请求了，直接标失败。
            val detail = runCatching { JmApiClient.albumDetail(albumId) }.getOrNull()
            if (detail == null) {
                Log.w("DownloadManager", "下载中止：详情获取失败（$albumId），接口可能不可用")
                logEvent(albumId, "❌ 下载中止：详情获取失败（接口可能不可用）")
                runCatching {
                    downloadDao.upsert(Download(bookId = albumId, status = "FAILED", createdAt = System.currentTimeMillis()))
                }
                return
            }
            when (val r = nativeDownloader.download(albumId, File(saveDir), detail.second, detail.first)) {
                is NativeAlbumDownloader.Outcome.Success -> {
                    Log.i("DownloadManager", "原生下载成功：$albumId，共 ${r.images} 张 / ${r.chapters} 章")
                    logEvent(albumId, "落库开始：${r.chapters} 章 / ${r.images} 张")
                    // ⚠️ savedDir 必须是 `{root}/{albumId}`（与 Python 版一致）——
                    // 传根目录会让书里记录的路径少一层，表现为"下载完但打不开"。
                    finishDownload(albumId, File(saveDir, albumId.toString()).absolutePath, r.chapters, detail.first, detail.second)
                    return
                }
                is NativeAlbumDownloader.Outcome.Failed -> {
                    // 不再回退：如实标失败，让用户在下载管理里看到并可重试
                    Log.w("DownloadManager", "下载失败：${r.reason}")
                    // 原因同时进统一日志：进度文件会被下次重下覆盖，日志才是可追溯的那份
                    logEvent(albumId, "❌ 下载失败：${r.reason}")
                    runCatching { downloadDao.upsert(Download(bookId = albumId, status = "FAILED", createdAt = System.currentTimeMillis())) }
                    return
                }
            }
        } catch (e: Exception) {
            // 落库异常（协程被取消、bookDao NPE 等）。
            // 不可把状态永远卡在 DOWNLOADING：按进度文件纠正一次。
            val p = runCatching { getDownloadProgress(albumId) }.getOrNull()
            when (p?.status) {
                "DONE" -> runCatching { reconcileDownloadStatus(albumId, "DONE") }
                "FAILED", "CANCELLED", "NOT_FOUND" ->
                    runCatching { reconcileDownloadStatus(albumId, "FAILED") }
            }
            throw e
        }
    }

    /**
     * 下载完成后的统一收尾（v1.2.8 提取）。
     *
     * 原生下载器与 Python 两条路径**共用这一套落库逻辑**，避免行为漂移：
     *  downloads 表 → books 行（必要时用 comic_status 快照重建）→ 标签库 → chapters 表
     *  → 详情缓存失效 → comic_status 位 → 回收站拾回 → 按设置处理下载记录。
     *
     * @param meta Python 响应的 data 段（原生路径传 null —— 它不返回元数据，
     *             此时书名/作者/封面全部回退到已有记录或 comic_status 快照）。
     */
    private suspend fun finishDownload(
        albumId: Int,
        savedDir: String,
        chapterCount: Int,
        metaBook: Book,
        metaChapters: List<Chapter>,
    ) {
        downloadDao.upsert(
            Download(
                bookId = albumId,
                status = "DONE",
                total = chapterCount,
                progress = chapterCount,
                savedDir = savedDir
            )
        )
        // 4.2.1 / 4.13.0：账本行可能不存在（JM 号直达下载）或已存在（看过/已删本地的号）——
        // 下载响应的专辑元数据（title/author/cover/tags）优先，账本行补缺
        // （v1.4.1：元数据直接来自原生 `albumDetail`，不再经过 Python 的 JSON 响应）。
        val existing = bookDao.get(albumId)
        val title = metaBook.title.ifBlank { existing?.title ?: "JM-$albumId" }
        val author = metaBook.author.ifBlank { existing?.author ?: "" }
        val cover = metaBook.coverUrl.ifBlank { existing?.coverUrl ?: "" }
        val tags = metaBook.tags.ifBlank { existing?.tags ?: "" }
            if (existing != null) {
                // v6.0.3：下载完成时更新 addedAt = 完成时间，书架「下载时间」排序 = 下载完成顺序（最新在前）
                bookDao.upsert(
                    existing.copy(
                        savedDir = savedDir, title = title, author = author,
                        coverUrl = cover, tags = tags,
                        addedAt = System.currentTimeMillis()
                    )
                )
            } else {
                bookDao.upsert(
                    Book(
                        id = albumId,
                        title = title,
                        author = author,
                        coverUrl = cover,
                        tags = tags,
                        savedDir = savedDir,
                        addedAt = System.currentTimeMillis()
                    )
                )
            }
            // ── v1.1.1：章节列表落库 ──────────────────────────────
            // 修复：此前下载只写 books（savedDir）不写 chapters，于是「JM 号直达下载」等
            // 没访问过详情页的路径下 chapters 表为空 → 阅读器找不到章节（报「本章未下载」）、
            // 书架点卡片只能跳联网详情页 → 离线完全看不了已下载的漫画。
            // 另外把 chapters 表里已有的 finished 标记保留（重下不该清掉已读进度）。
            // v1.2.8：原生路径没有 Python 的 chapter_list，改为从本地目录重建
            // （每章一个 `%03d` 子目录，目录名即 sort，章节 id 从详情页补）。
            // v1.4.1：章节直接用下载前 `albumDetail` 取到的列表（不再解析 Python 的 chapter_list）。
            // 只登记**确实有内容**的章（目录存在）—— 没下成功的章不该出现在章节列表里。
            val albumDir = File(File(savedDir).parentFile ?: File(savedDir), albumId.toString())
            val finishedMap = runCatching { chapterDao.get(albumId).associate { it.id to it.finished } }
                .getOrDefault(emptyMap())
            val chList = metaChapters.mapNotNull { ch ->
                if (!File(albumDir, "%03d".format(ch.sort)).isDirectory) return@mapNotNull null
                ch.copy(finished = finishedMap[ch.id] ?: 0)
            }
            if (chList.isNotEmpty()) {
                // v1.12.0：单章漫画（唯一章且章 id == bookId）不入章节表（省行 + 少一态）；
                // 兼容旧数据：顺手清掉历史单章行
                val isSingleChapter = metaChapters.size == 1 && metaChapters[0].id == albumId
                if (isSingleChapter) chapterDao.delete(albumId)
                else runCatching { chapterDao.upsertAll(chList) }
            }
            else Log.w("DownloadManager", "章节落库跳过：无任何章节目录（$albumId）")
            onDetailInvalidated(albumId)   // 详情内存缓存里的 savedDir 已过期（否则详情页仍显示「未下载」）
    }

    /**
     * 按进度文件纠正卡死的下载状态：Python 已实际完成/失败（落盘 saved_dir / 进度文件定稿），
     * 但 Kotlin 侧落库被协程取消/异常跳过，导致 DB 仍停在 DOWNLOADING → 下载管理误显示「下载中」。
     * 由下载管理轮询循环与 downloadAlbum 异常分支调用，让已完成/失败的下载自动纠正为正确状态。
     */
    /**
     * 改写下载状态（用户暂停 / 界面判定中断），**同时写进度文件与 DB 行**。
     *
     * 只写 DB 是不够的：`resumePendingDownloads()` 的续传真源是 `.jm_progress` 目录下的 json
     * （DB 行可能被「清空下载记录」删掉），所以暂停必须落进进度文件才跨进程有效；
     * 反过来只写文件也不够：下载管理列表读的是 DB 行。两处都写，才是一致状态。
     */
    suspend fun markStatus(albumId: Int, status: String, error: String = "") =
        withContext(Dispatchers.IO) {
            nativeDownloader.markStatus(albumId, status, error)
            reconcileDownloadStatus(albumId, status)
        }

    suspend fun reconcileDownloadStatus(albumId: Int, status: String) {
        val dl = downloadDao.get(albumId) ?: return
        if (dl.status == status) return
        val savedDir = File(saveDir, albumId.toString()).absolutePath
        val updated = if (status == "DONE") dl.copy(status = "DONE", savedDir = savedDir)
                      else dl.copy(status = status)
        downloadDao.upsert(updated)
        if (status == "DONE") {
            // v6.0.3：纠正路径同样刷新 addedAt，保证「下载时间」排序一致
            runCatching { bookDao.get(albumId)?.let { bookDao.upsert(it.copy(savedDir = savedDir, addedAt = System.currentTimeMillis())) } }
            onDetailInvalidated(albumId)
        }
    }

    // ── v1.12.0 单表：原 onDownloaded（落 comic_status 快照 + 置 LOCAL|DOWNLOADED 位）退役——
    // 下载完成时账本行已由上面的 upsert 写好 localDir（行即状态），无独立登记表可写。

    /**
     * 取消某本漫画的整本下载（v1.4.0：原生链路）。
     *
     * 原生下载器是**同步串行**的协程，取消 = 取消该协程本身
     * （`download()` 在 `withContext(Dispatchers.IO)` 里，协程取消会自然中断）。
     * 调用方（下载管理的「取消并删除」）已经负责取消 job 与清理 DB/本地内容，
     * 这里保留空实现只为不改动调用点。
     */
    /**
     * 取消下载（v2.0 起**真正取消**）。
     *
     * 旧实现是空函数（只有一行注释「靠协程取消」——但根本没有 Job 引用，
     * 协程取消不了，进度文件照写、网络请求照发）。现在：
     *   · 在下载中 → 摘出 Job 并 cancel()（downloadAlbumInternal 的 catch 会把
     *     状态按进度文件纠正，finally 腾位并调度下一本）；
     *   · 在排队中 → 直接从队列移除（QUEUED 记录留在 DB，由「清空记录」清理）。
     */
    suspend fun cancelDownload(albumId: Int) {
        // JM-10：用户主动取消/暂停 → 撤销待执行的自动重试并打停止标记，
        // 否则 5s 后自动重试会把用户刚停的任务又拉起来（"点了没用"）。
        cancelAutoRetry(albumId)
        userStopped.add(albumId)
        val job = active.remove(albumId)
        val how = when {
            job != null -> "终止协程"
            pending.remove(albumId) -> "从排队队列移除"
            else -> "任务不在队列中（可能已完成）"
        }
        Log.i(TAG, "取消下载 $albumId：$how")
        // 用户主动取消是排障时必须能区分的一类"失败" —— 不记的话，
        // 事后只能看到"下到 137/800 就没了"，分不清是他自己停的还是崩的。
        logEvent(albumId, "⏸ 取消下载：$how")
        if (job != null) {
            job.cancel()
            // JM-12：等取消收尾真正结束再返回。下载器的 CancellationException 分支会把
            // 进度写成 DOWNLOADING；若调用方（暂停）紧接着写 PAUSED 而这里不等待，
            // 两个写入顺序反过来就会把 PAUSED 覆盖掉，导致重启后又被自动续传。
            runCatching { job.join() }
        }
    }

    /**
     * 取消下载并删除内容：用于下载管理清理「下载一半出问题」的卡死任务。
     * 1) 通知 Python 停止同 id 的飞行中下载（最佳努力）；
     * 2) 删除本地内容目录（saveDir/{albumId}）与进度文件；
     * 3) 删除 DB 记录（级联 chapters / downloads / read_progress / book）。
     */
    suspend fun cancelAndDeleteDownload(albumId: Int, cascadeRemove: suspend (Int) -> Unit) {
        // JM-10：删除内容 = 明确停止，撤销待执行的自动重试并打标记
        cancelAutoRetry(albumId)
        userStopped.add(albumId)
        // 1) 取消下载任务并**等它真正退出**再删文件 ——
        //    旧实现 cancelDownload 是空的，删文件时下载协程还在跑，
        //    经常出现「删了又被写出半个文件」。现在 join 保证退出后再动手。
        val job = active.remove(albumId)
        if (job != null) {
            job.cancel()
            runCatching { job.join() }
        }
        pending.remove(albumId)
        // 2) 删除本地内容（部分或完整）+ 进度文件
        withContext(Dispatchers.IO) {
            val albumDir = File(saveDir, albumId.toString())
            if (albumDir.exists()) albumDir.deleteRecursively()
            val progFile = File(saveDir, ".jm_progress" + File.separator + "$albumId.json")
            if (progFile.exists()) progFile.delete()
            // 顺手清掉别处遗留的 `.part`（超过 30 分钟的才算垃圾）：
            // 被取消的下载常常留下半张临时文件，不清就会一直占着空间。
            runCatching { nativeDownloader.sweepTempFiles() }
            // v1.9.2：统一下载日志是**全局共享**的，不随单本书删除（保留完整历史供排查）
        }
        // 3) 删除 DB 记录（级联清理，避免孤儿数据）
        cascadeRemove(albumId)
    }

    /** 当前下载任务快照（供进度轮询判断哪些 album 还在下载中）。 */
    suspend fun getDownloads(): List<Download> = downloadDao.observeAll().first()

    fun observeDownloads(): Flow<List<Download>> = downloadDao.observeAll()
    suspend fun getDownload(bookId: Int): Download? = downloadDao.get(bookId)

    /**
     * 等待某本下载进入终态（DONE / FAILED），最多 [timeoutMs]。
     *
     * v2.0.2：v2.0 队列化后 [downloadAlbum] **入队即返回**，但详情页 / 阅读器 / 搜索卡片
     * 仍按「调用返回 = 下载完成」处理 —— 进度浮层立刻消失、甚至直接弹「下载完成」。
     * 这里用 downloads 表 Flow 等终态；必须先看到 QUEUED/DOWNLOADING 再认终态，
     * 否则「上一轮已经是 DONE」会立刻返回假完成。
     */
    suspend fun awaitCompletion(albumId: Int, timeoutMs: Long = 30 * 60_000L): Boolean {
        // 普通入口发现「已完成且内容完整」时不会再入队，也就没有 QUEUED/DOWNLOADING
        // 前兆可观察；先查一次，立即返回，避免调用方白等到超时。
        if (isDownloadComplete(albumId)) return true
        var started = false
        val terminal = withTimeoutOrNull(timeoutMs) {
            downloadDao.observeAll()
                .map { list -> list.firstOrNull { it.bookId == albumId }?.status }
                .first { st ->
                    // 必须先看到 QUEUED/DOWNLOADING 再认终态：重新下载时 Flow 的第一帧
                    // 可能还是上一轮的 DONE。内容完整的「直接跳过」已在函数开头返回，
                    // 这里不要再做目录 IO（Flow 收集可能在主线程）。
                    if (st == "QUEUED" || st == "DOWNLOADING") started = true
                    started && (st == "DONE" || st == "FAILED")
                }
        }
        return terminal == "DONE"
    }

    /** 清空全部下载记录（下载管理「清空历史记录」；仅删 downloads 表，不影响书架与已下载内容）。 */
    suspend fun clearAllDownloadRecords() = downloadDao.clearAll()

    /** 删除单条下载记录（隐藏记录页「删除」；仅删记录，不影响书架与已下载内容）。 */
    suspend fun deleteDownloadRecord(bookId: Int) = downloadDao.delete(bookId)

    /**
     * 读取某本漫画的实时下载进度（图片级）。
     * 进度由 NativeAlbumDownloader 每完成一张图落盘到 saveDir/.jm_progress/{albumId}.json，
     * 此处直接读文件，实时反映原生下载器的写入进度。
     * speed 由调用方（ViewModel 轮询）按两次轮询间的字节增量估算。
     */
    suspend fun getDownloadProgress(albumId: Int): DownloadProgress = withContext(Dispatchers.IO) {
        val file = File(saveDir, ".jm_progress" + File.separator + "$albumId.json")
        if (!file.exists()) return@withContext DownloadProgress("NOT_FOUND", 0, 0, 0, 0f, 0L)
        runCatching {
            val root = JSONObject(file.readText())
            val done = root.optInt("done", 0)
            val total = root.optInt("total", 0)
            val bytes = root.optLong("bytes", 0)
            DownloadProgress(
                status = root.optString("status", "NOT_FOUND"),
                done = done,
                total = total,
                bytes = bytes,
                // 速度走 SpeedMeter 的平滑值：本函数每 500ms~1s 被轮询一次，
                // 若各调用方自己按"两次轮询差值"算，节奏不同就会得到互相矛盾的数字。
                speed = DownloadSpeed.forBook(albumId).smoothedBps(),
                mtime = file.lastModified(),
                etaSec = root.optLong("etaSec", -1L),
                error = root.optString("error", ""),
                errorKind = root.optString("errorKind", ""),
                estTotalBytes = estimateAlbumTotalBytes(bytes, done, total),
                chapters = root.optInt("chapters", 0),
                chaptersTotal = root.optInt("chaptersTotal", 0)
            )
        }.getOrDefault(DownloadProgress("NOT_FOUND", 0, 0, 0, 0f, 0L))
    }

    /**
     * 整本总字节估值：已下字节 +（已下平均页大小 × 剩余页数）。
     *
     * done<=0 时返回 0 —— 一张都还没下完，平均值没有意义，宁可不显示「约 0 MB」。
     * 不同章节的图大小差异会让估算轻微失真，所以界面文案一律写「约」。
     */
    private fun estimateAlbumTotalBytes(bytes: Long, done: Int, total: Int): Long {
        if (done <= 0 || total <= 0 || bytes <= 0L) return 0L
        val perImage = bytes / done
        return bytes + perImage * (total - done).coerceAtLeast(0)
    }

    // ── v1.18.0：运行时看门狗已移除 ────────────────────────────────
    // 原「卡死检测 + 自动续传重下」（v6.0.8 起，5s 一轮扫全部 DOWNLOADING、
    // 60s 无进展就取消重下、最多自动重试 8 次）整块删除，约 250 行。
    // 删的理由：① 它误杀过真下载（代码注释自认「重试 4 次后标 FAILED，
    // 但其实它一直在正常下」）；② 每 5 秒读进度文件 + 查库，对轻量版是纯负担；
    // ③ 用户要的是「轻」，卡死手动重下即可（下载页有「⟳ 继续下载」）。
    // **启动续传 [resumePendingDownloads] 保留** —— 那是可感知的能力：
    // 退出 App 后未完成的下载下次启动会自动接着下。

    /**
     * App 启动时恢复未完成的下载（v6.0.19，v1.6.7 加首帧延迟）。
     *
     * 扫描 downloads 表 status=DOWNLOADING/QUEUED 的任务逐本重新下载——
     * 断点续传靠「目标文件已存在且非空则跳过」，不重复下已完成的图片。
     *
     * ── v1.6.7 修「关闭 App 后进度不能继续」─────────────────────
     * 原实现 `scope.launch { ... }` **立刻**开始恢复，但那时：
     *   ① App 刚 onCreate，接口线路（`JmApiHost.current()`）还在后台预热，
     *      `albumDetail` 大概率拿不到 → 直接标 FAILED → 用户看到"续传失败"；
     *   ② `JmRepository` 里 `downloads` 的`also{}` 块早于 `library` 初始化，
     *      恢复流程用到 library 时可能尚未就绪。
     * 现在：**延迟 1.5s + 拉取前先等线路就绪（最多 10s）**，
     * 让启动噪声过去再恢复，显著提高续传成功率。
     */
    fun resumePendingDownloads() {
        scope.launch {
            // ① 等启动阶段过去 + 线路就绪（best-effort，超时也继续）
            delay(1_500)
            runCatching {
                repeat(20) {                      // 最多 20 × 500ms = 10s
                    if (JmApiHost.current() != null) return@runCatching
                    delay(500)
                }
            }
            // ② 再留一点余量给 DB / 协程池就绪
            delay(300)

            // ── v1.7.0 改为「扫进度文件」而非只查 DB ──────────────────────
            // 旧实现只查 downloads 表的 DOWNLOADING/QUEUED，漏掉两种真实情况：
            //   ① watchdog 重试超限后把记录标成 FAILED → 不在恢复列表 → 永不续传；
            //   ② 用户手动「清空下载历史」后记录就没了。
            // 而**进度文件 `.jm_progress/{albumId}.json` 才是"下到哪了"的真源**，
            // 它一定在磁盘上。改为：扫目录里所有 `status != DONE` 且 `done < total` 的 id。
            val byProgress = scanUnfinishedFromProgressFiles()
            val allRows = runCatching { downloadDao.observeAll().first() }.getOrDefault(emptyList())
            val byDb = allRows
                .filter { it.status == "DOWNLOADING" || it.status == "QUEUED" }
                .map { it.bookId }
            // 第二道暂停判据：旧版本暂停时只写了 DB（进度文件还是 DOWNLOADING），
            // 光靠扫进度文件会把它们当未完成续上。两道都看，暂停状态才跨版本可靠。
            val pausedIds = allRows
                .filter { it.status == NativeAlbumDownloader.STATUS_PAUSED }
                .map { it.bookId }
                .toSet()
            val pending = (byProgress + byDb).distinct().filter { it > 0 && it !in pausedIds }
            // 启动时扫一遍临时文件：上次进程被杀会留下大量 `.part`，
            // 它们既占空间又会让续传误以为"已经有内容"。只清超过 30 分钟的，
            // 免得把另一个进程（多进程/多实例）正在写的文件删掉。
            runCatching { nativeDownloader.sweepTempFiles() }
            if (pending.isEmpty()) return@launch
            Log.i("DownloadManager", "恢复未完成下载：${pending.size} 本（进度文件 ${byProgress.size} + DB ${byDb.size}）")
            enqueueAlbums(pending)
        }
    }


    /**
     * 扫 `.jm_progress` 目录里的进度文件，返回**未下完**的专辑 id 列表（v1.7.0）。
     *
     * 判据：status不是 DONE/NOT_FOUND，且 done < total。
     * 进度文件才是"下到哪了"的真源 —— DB 记录可能被用户清理掉，
     * 或被 watchdog 标成 FAILED 而不在恢复列表里，但进度文件一定还在磁盘上。
     */
    private fun scanUnfinishedFromProgressFiles(): List<Int> {
        val dir = File(saveDir, ".jm_progress")
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".json") } ?: return emptyList()
        val out = ArrayList<Int>()
        for (f in files) {
            val id = f.nameWithoutExtension.toIntOrNull() ?: continue
            val ok = runCatching {
                val o = org.json.JSONObject(f.readText())
                val st = o.optString("status")
                val done = o.optInt("done", 0)
                val total = o.optInt("total", 0)
                // PAUSED 不续传：用户按过暂停，重启 App 不能自作主张接着下。
                st != "DONE" && st != "NOT_FOUND" && st != NativeAlbumDownloader.STATUS_PAUSED &&
                    total > 0 && done < total
            }.getOrDefault(false)
            if (ok) out.add(id)
        }
        return out
    }

    // ════════════════════════════════════════════════════════════════
    // 下载目录与去重判据
    // ════════════════════════════════════════════════════════════════

    /** 下载落盘目录 `{saveDir}/{albumId}`（与历史目录结构保持一致，不能加层）。 */
    private fun albumDirOf(albumId: Int): File = File(saveDir, albumId.toString())

    /**
     * 本地内容是否还在：目录存在且至少有一个章节目录。
     *
     * 判据刻意**不依赖进度文件**：用户可以在下载管理里清空记录（不删文件），
     * 也能手动删掉 `.jm_progress`，但目录本身才是"内容还在"的硬证据。
     * 只做一到两次 `listFiles`，调用点都在 IO 协程里。
     */
    private fun isAlbumContentPresent(albumId: Int): Boolean {
        val dir = albumDirOf(albumId)
        if (!dir.isDirectory) return false
        return dir.listFiles()?.any { it.isDirectory } == true
    }

    /**
     * 写统一下载日志（DownloadEventLog）。
     *
     * 刻意包一层：日志是排障的旁路，写失败绝不能影响下载本身，
     * 也免得每个调用点都写一遍 runCatching。
     */
    private fun logEvent(albumId: Int, message: String) {
        runCatching { DownloadEventLog.event(File(saveDir), albumId, message) }
    }

    private companion object {
        const val TAG = "DownloadManager"

        /** JM-10：失败后自动重试的延时（5 秒，用户要求）。 */
        const val AUTO_RETRY_DELAY_MS = 5_000L
        /** JM-10：连续自动重试上限，防线路整体故障时无限空转。 */
        const val MAX_AUTO_RETRY = 3

        /** 书本级并发默认值。 */
        const val DEFAULT_BOOK_CONCURRENCY = 2

        /**
         * 书本级并发**硬上限**。
         *
         * 总并发 = 本数 × 图片并发。取 3 是因为默认图片并发 6：
         * 3 × 6 = 18 个请求，源站还能接受；再高（12 图 × 3 本 = 36）容易被风控。
         */
        const val MAX_BOOK_CONCURRENCY = 3
    /** v2.1.0：智能模式允许同时下载的本数上限（用户设置的 1~3 是基线，队列充足时可被智能模式放大到 6）。 */
    const val SMART_MAX_BOOK_CONCURRENCY = 6
    }
}
