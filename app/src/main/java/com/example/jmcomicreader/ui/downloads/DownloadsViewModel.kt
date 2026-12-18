package com.example.jmreader.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jmreader.data.image.NativeAlbumDownloader
import com.example.jmreader.data.local.Download
import com.example.jmreader.data.repository.DownloadProgress
import com.example.jmreader.data.repository.JmRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 下载页顶部分段（全部 / 下载中 / 已完成 / 失败）。
 *
 * 为什么不放 ViewModel 里当 StateFlow：分段只影响**展示**，不参与任何数据推导，
 * 页面里用 rememberSaveable 存一个枚举就够（旋屏不丢），少一条流就少一次全列表重组。
 */
enum class DownloadFilter { ALL, ACTIVE, DONE, FAILED }

/**
 * 下载管理：对齐 Windows 版底部悬浮按钮「下载管理」。
 * 展示进行中/已完成的下载任务与本地书架漫画（标题由 books 流补全）。
 */
class DownloadsViewModel(private val repo: JmRepository) : ViewModel() {

    /**
     * 下载记录行：local=true 表示该漫画当前在本地（账本行 savedDir 非空，可离线读）。
     *
     * v2.2：补 coverUrl / author / tags 三个**只读快照**（来自 books 流），
     * 供卡片画封面缩略图与作者/标签行。三个都是带默认值的新增参数，
     * 旧的「Row(download, title, local)」三参构造仍然合法（源码兼容，不动调用方）。
     */
    data class Row(
        val download: Download,
        val title: String,
        val local: Boolean,
        val coverUrl: String = "",
        val author: String = "",
        val tags: String = "",
    )

    /**
     * 未完成任务总览（页面顶部那条总进度条的数据）。
     *
     * 口径：比例只用**图片级**进度（DownloadProgress 的 done/total）累加 ——
     * Download 行里的 progress/total 是**章节级**且只在下载完成时落库，
     * 拿它算实时比例会一直停在 0。排队中的任务只报数量、不并入比例，
     * 单位不同的两个数硬加会得出误导性的百分比。
     */
    data class Summary(
        val activeCount: Int = 0,
        val queuedCount: Int = 0,
        val pausedCount: Int = 0,
        val failedCount: Int = 0,
        val doneImages: Int = 0,
        val totalImages: Int = 0,
        val speedBps: Float = 0f,
        val remainingBytes: Long = 0L,
        val etaSeconds: Long? = null,
    )

    // v1.18.0：删掉「隐藏下载记录」——download_after(hide/delete) 与之配套的
    // showHidden / hiddenCount / hiddenRows 三个流全部下线（hiddenRows 与设置页的
    // hiddenDownloadRows 早已是零消费方的孤儿）。DB 的 downloads.hidden 列保留不动，
    // 避免为删一个无用列再赌一次「重写表」的迁移风险。
    val rows: StateFlow<List<Row>> =
        combine(repo.observeDownloads(), repo.observeBooks()) { dls, books ->
            // v1.12.0 单表：books 流即账本全量（含已删本地的行），title 兜底/local 全部从行上取
            val bookById = books.associateBy { it.id }
            dls
                .map { dl ->
                    val b = bookById[dl.bookId]
                    Row(
                        download = dl,
                        title = b?.title?.takeIf { it.isNotBlank() } ?: ("JM-" + dl.bookId),
                        local = b != null && b.savedDir.isNotBlank(),
                        // 元数据是账本行上的快照，不在本地也能显示（封面走 Coil 磁盘缓存）
                        coverUrl = b?.coverUrl.orEmpty(),
                        author = b?.author.orEmpty(),
                        tags = b?.tags.orEmpty(),
                    )
                }
                // v14：三流合并 + 建全表 Map 的开销挪出主线程
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 实时下载进度（图片级 done/total + 速度），以 bookId 为键。 */
    private val _progresses = MutableStateFlow<Map<Int, DownloadProgress>>(emptyMap())

    /** 单本下载进度流（v14）：供下载卡片**独立**订阅。
     * 原实现在页面顶层 collect 整张 Map —— 下载中每 500ms 推一个新 Map，
     * 整页（含 MainScaffold 与全部卡片）跟着每 500ms 重组一次。
     * 现在每张卡片只订阅自己那一条，且 distinctUntilChanged 过滤掉内容未变的推送。
     */
    fun progressFor(bookId: Int): Flow<DownloadProgress?> =
        _progresses.map { it[bookId] }.distinctUntilChanged()
    val progresses: StateFlow<Map<Int, DownloadProgress>> = _progresses.asStateFlow()

    /**
     * 汇总流（v2.2）：只给顶部总进度条订阅。
     *
     * 为什么单独开一条流而不是让页面 collect progresses：
     * 整张 Map 每秒推一次，谁订阅谁每秒重组；这里先聚合成 Summary 再
     * distinctUntilChanged —— 总量没变的那一秒直接不发，总览条也就不重组。
     */
    fun summary(): Flow<Summary> = combine(rows, _progresses) { list, map ->
        var active = 0
        var queued = 0
        var paused = 0
        var failed = 0
        var done = 0
        var total = 0
        var speed = 0f
        var remain = 0L
        // 各本引擎 ETA 的最大值：并行下载时整体完成时间≈最慢那一本
        var etaKnown = 0L
        for (r in list) {
            when (r.download.status) {
                "DOWNLOADING" -> {
                    active++
                    val p = map[r.download.bookId] ?: continue
                    if (p.total > 0) {
                        done += p.done
                        total += p.total
                        speed += p.speed
                        remain += estimateRemainingBytes(p.bytes, p.done, p.total)
                        if (p.etaSec > 0) etaKnown = maxOf(etaKnown, p.etaSec)
                    }
                }
                "QUEUED" -> queued++
                STATUS_PAUSED -> paused++
                "FAILED" -> failed++
            }
        }
        Summary(
            activeCount = active,
            queuedCount = queued,
            pausedCount = paused,
            failedCount = failed,
            doneImages = done,
            totalImages = total,
            speedBps = speed,
            remainingBytes = remain,
            // 优先用引擎落盘的 ETA 取最大，而不是「总剩余/总速度」——
            // 后者在多本并行时等价于假设串行，几乎总是偏大（2 本各剩 10 分钟会显示 20 分钟）。
            // 引擎一本都还没算出（-1，刚起步样本不足）时，才退回粗估；
            // 速度低于 1B/s 算出来全是噪音（除以极小数得出几小时），宁可不显示。
            etaSeconds = when {
                etaKnown > 0L -> etaKnown
                speed > 1f && remain > 0L -> (remain / speed).toLong()
                else -> null
            },
        )
    }.distinctUntilChanged()

    /** 下载提示（v7.3.1 起为失败；JM-12 增加「已完成跳过」），页面 Toast 展示后清空。 */
    private val _downloadError = MutableStateFlow<String?>(null)
    val downloadError: StateFlow<String?> = _downloadError.asStateFlow()
    fun consumeDownloadError() { _downloadError.value = null }

    /** JM 号输入 / 剪贴板候选：普通入队，已完成的书跳过而不是强制重下。 */
    fun startDownload(bookId: Int, onAlreadyDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching { repo.downloadAlbum(bookId) }
                .onSuccess { result ->
                    if (result == com.example.jmreader.data.repository.DownloadStartResult.ALREADY_DONE) {
                        onAlreadyDone()
                    }
                }
                .onFailure { _downloadError.value = it.message ?: "下载失败" }
        }
    }

    // ── v1.8.8：速度改为「每 1 秒的真实差值」，**不做任何平滑** ──────────
    //
    // 用户原话：「下载速度别搞滑动了，自己骗自己」。
    //
    // v1.8.3 我把「上一帧 500ms 差值」改成了「4 秒滑动窗口 + 指数平滑(0.55/0.45)」，
    // 读数确实变好看了 —— 但那是**修饰过的数字**：网络卡顿时窗口会被几秒前的样本拉高、
    // 停顿后又会缓慢衰减，看上去"还在下"，实际上那一刻可能一个字节都没进。
    // 这类数字**没法用来判断问题**，只是好看。
    //
    // 现在回到最朴素的定义：**相邻两次采样之间，实际下载了多少字节 / 实际过了多少秒**。
    //   · 采样周期固定 1 秒；
    //   · 这一秒字节数没变 → 就显示 0，**不沿用上一次的数**（那才是骗人）；
    //   · 跨度用实测时间差，不假设正好 1.0 秒（进度文件每秒才落一次盘，读写有相位差）。
    //
    // 存 albumId -> (上次采样时刻ms, 上次字节数)。
    private val _speedPrev = HashMap<Int, Pair<Long, Long>>()

    // 下载中断判定阈值：进度文件/DB 行超过此时长无更新，视为进程被杀/卡死的死任务
    private val STALE_MS = 10 * 60 * 1000L

    /** 取消下载并删除内容（清理「下载一半出问题」的卡死任务：停飞 + 删本地 + 删 DB）。 */
    fun cancelAndDelete(bookId: Int) {
        viewModelScope.launch {
            runCatching { repo.cancelAndDeleteDownload(bookId) }
        }
    }

    /** 重新下载（下载记录卡片「重新下载」/ JM 号直达下载：重新整本下载到书架）。
     *  v7.3.1：失败原因写入 downloadError，页面 Toast 提示（此前静默，用户以为没反应）。
     *  v2.0：走 DownloadManager.redownload（force=true）——正在下载的先取消再重新入队，
     *  旧版会被去重挡住 = 点了没反应。 */
    fun redownload(bookId: Int) {
        viewModelScope.launch {
            runCatching { repo.redownload(bookId) }
                .onFailure { _downloadError.value = it.message ?: "下载失败" }
        }
    }

    // ────────────────────────────────────────────────────────────────
    // v2.2 暂停 / 继续 / 批量
    //
    // DownloadManager 没有 pause API，也不允许改它的签名，所以暂停在**本层合成**：
    //   暂停 = cancelDownload（真的停掉协程、从 FIFO 队列摘掉）+ 把行状态改 PAUSED；
    //   继续 = 行状态先回 QUEUED（界面立刻变"排队中"）+ redownload(force=true)
    //          （断点续传：目标文件已存在且非空的图片会跳过，不从头再下）。
    // 写自定义状态用 reconcileDownloadStatus 是唯一不碰数据层的入口：
    // 它只做 downloads 行的 copy(status=...)，不碰文件、不碰其它表。
    //
    // ⚠️ 已知边界：App 重启后 DownloadManager.resumePendingDownloads() 会按
    // .jm_progress/*.json 里「未完成」的记录自动续传，进度文件还在 → PAUSED 的任务
    // 会在下次启动时被自动拉起。所以暂停只保证「本次运行内不再下」。
    // ────────────────────────────────────────────────────────────────

    /** 暂停单本：真在下 → 停掉；排队中 → 出队并标暂停（用户意图是"先别下"）。 */
    fun pause(bookId: Int) {
        viewModelScope.launch { pauseInternal(bookId) }
    }

    /** 继续 / 重试单本：失败、已暂停都可点（排队中的任务本来就会自己开跑，点了也无害）。 */
    fun resume(bookId: Int) {
        viewModelScope.launch { resumeInternal(bookId) }
    }

    /** 全部暂停：只停「下载中」的；排队中的保持排队，不擅自改用户排好的队列。 */
    fun pauseAll() {
        viewModelScope.launch {
            rows.value.filter { it.download.status == "DOWNLOADING" }
                .forEach { pauseInternal(it.download.bookId) }
        }
    }

    /** 全部继续：把所有失败 / 已暂停的任务重新入队。 */
    fun resumeAll() {
        viewModelScope.launch {
            rows.value.filter {
                it.download.status == "FAILED" || it.download.status == STATUS_PAUSED
            }.forEach { resumeInternal(it.download.bookId) }
        }
    }

    /** 清理已完成：只删「已完成」的记录行，**不碰**已下载的本地内容与书架行。 */
    fun clearFinished() {
        viewModelScope.launch {
            rows.value.filter { it.download.status == "DONE" }
                .forEach { runCatching { repo.deleteDownloadRecord(it.download.bookId) } }
        }
    }

    /** 批量删除记录（只删 downloads 行，本地内容与书架保留）。 */
    fun deleteRecords(bookIds: List<Int>) {
        viewModelScope.launch {
            bookIds.forEach { runCatching { repo.deleteDownloadRecord(it) } }
        }
    }

    private suspend fun pauseInternal(bookId: Int) {
        // 先取消（真正停协程/出队），再落状态：顺序反了会被 cancel 后的收尾覆盖回 DOWNLOADING
        runCatching { repo.cancelDownload(bookId) }
        // 走 markDownloadStatus 而不是只改 DB：它同时把进度文件写成 PAUSED，
        // 否则杀进程重启后 resumePendingDownloads 会按进度文件把这一本接着下，暂停白按。
        runCatching { repo.markDownloadStatus(bookId, STATUS_PAUSED, "用户暂停") }
        _speedPrev.remove(bookId)
        // 暂停后这一本不再有进度推送：把它从进度表摘掉，总览条才不会一直算它的旧速度
        val cur = _progresses.value
        if (cur.containsKey(bookId)) _progresses.value = cur - bookId
    }

    private suspend fun resumeInternal(bookId: Int) {
        runCatching {
            // 同时更新进度文件与 DB：只改 DB 时，下载轮询仍会读到旧的 PAUSED/FAILED，
            // 把刚重新排队的任务当成已暂停或已定稿；错误原因也会继续显示。
            repo.markDownloadStatus(bookId, STATUS_QUEUED)
            repo.redownload(bookId)
        }.onFailure {
            // 入队失败要如实回退，否则界面会停在「排队中」的幽灵状态
            runCatching { repo.reconcileDownloadStatus(bookId, "FAILED") }
            _downloadError.value = it.message ?: "继续下载失败"
        }
    }

    /** 清空全部下载记录（仅删 downloads 表，不影响书架与已下载内容）。 */
    fun clearAllRecords() {
        viewModelScope.launch {
            runCatching { repo.clearAllDownloadRecords() }
        }
    }

    /** 删除单条下载记录（仅删记录，不影响书架与已下载内容）。 */
    fun deleteRecord(bookId: Int) {
        viewModelScope.launch {
            runCatching { repo.deleteDownloadRecord(bookId) }
        }
    }

    init {
        viewModelScope.launch {
            while (true) {
                val active = runCatching { repo.getDownloads() }.getOrDefault(emptyList())
                    .filter { it.status == "DOWNLOADING" }
                if (active.isEmpty()) {
                    if (_progresses.value.isNotEmpty()) _progresses.value = emptyMap()
                    _speedPrev.clear()
                    // v2.0.2：没有下载任务时**挂起等状态变化**，不再每秒查一次 downloads 表。
                    // Room 的 observeDownloads 会在任一任务变成 DOWNLOADING 时推送。
                    // ⚠️ 这里不能包 runCatching：协程取消也是 Exception，被吞掉会变成死循环。
                    repo.observeDownloads().first { list ->
                        list.any { it.status == "DOWNLOADING" }
                    }
                    continue
                }
                val map = HashMap<Int, DownloadProgress>(active.size)
                val now = System.currentTimeMillis()
                for (dl in active) {
                    val prog = runCatching { repo.getDownloadProgress(dl.bookId) }.getOrNull()
                    if (prog == null) {
                        _speedPrev.remove(dl.bookId)
                        continue
                    }
                    when (prog.status) {
                        "DONE", "FAILED", "CANCELLED" -> {
                            // 进度文件已定稿，但 DB 仍 DOWNLOADING（Kotlin 落库被协程取消/异常跳过）→ 纠正
                            _speedPrev.remove(dl.bookId)
                            runCatching {
                                repo.reconcileDownloadStatus(
                                    dl.bookId, if (prog.status == "DONE") "DONE" else "FAILED"
                                )
                            }
                            continue
                        }
                        "DOWNLOADING" -> {
                            // 进度文件长时间未更新（>10min）= 下载已中断（进程被杀/卡死），纠正为失败
                            if (prog.mtime > 0 && now - prog.mtime > STALE_MS) {
                                _speedPrev.remove(dl.bookId)
                                // 原因也写进进度文件：否则用户在「查看原因」里只看到通用文案
                                runCatching {
                                    repo.markDownloadStatus(
                                        dl.bookId, "FAILED",
                                        "超过 10 分钟没有任何进展（进程被杀或网络卡死）"
                                    )
                                }
                                continue
                            }
                        }
                        // 进度文件已被另一处标成暂停：不推进、不纠正、也不报进度，
                        // 免得总览条把已经停下的任务继续算进"下载中"。
                        NativeAlbumDownloader.STATUS_PAUSED -> {
                            _speedPrev.remove(dl.bookId)
                            continue
                        }
                        "NOT_FOUND" -> {
                            // 预取阶段（文件尚未创建）或文件缺失。若 DB 行很旧（>10min）仍无进度文件，
                            // 视为下载已中断，纠正为失败；否则按预取中处理（不展示进度）。
                            _speedPrev.remove(dl.bookId)
                            if (now - dl.createdAt > STALE_MS) {
                                runCatching {
                                    repo.markDownloadStatus(
                                        dl.bookId, "FAILED",
                                        "一直没生成进度文件（下载没有真正开始，多为线路不可用）"
                                    )
                                }
                                continue
                            }
                        }
                    }
                    // v2.1.7：速度统一由 SpeedMeter 给（3s 滑动窗口、真实时间），不再按轮询差值估
                    val speed = if (prog.status == "DOWNLOADING")
                        com.example.jmreader.data.repository.DownloadSpeed
                            .forBook(dl.bookId).currentBps() else 0f
                    map[dl.bookId] = prog.copy(speed = speed)
                }
                _progresses.value = map
                // v1.8.8：采样周期 1 秒（v1.8.3 曾用 500ms + 平滑掩盖问题）。
                // 与进度文件「每秒节流写一次盘」的频率对齐 → 差值恰好覆盖一次写入，不会漏采样。
                delay(1000)
            }
        }
    }

    companion object {
        /** 本层合成的「已暂停」状态（DownloadManager 不认识它，只当作非完成态）。 */
        const val STATUS_PAUSED = "PAUSED"

        /** 排队态字符串（避免页面里裸写）。 */
        const val STATUS_QUEUED = "QUEUED"
    }
}

/**
 * 剩余字节估算（v2.2）：进度文件只给「累计已下字节」和「已下/总张数」，没有总字节数，
 * 所以用**已下图片的平均字节数**推到剩余张数上。
 *
 * done<=0 时返回 0：一张都还没下完，平均值没有意义，宁可不显示。
 * 这是估值（不同章节的图大小差异会让后半程轻微失真），所以页面文案一律写「约」。
 */
internal fun estimateRemainingBytes(bytes: Long, done: Int, total: Int): Long {
    if (done <= 0 || total <= done || bytes <= 0L) return 0L
    val perImage = bytes / done
    return perImage * (total - done)
}
