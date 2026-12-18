package com.example.jmreader.data.api

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 接口线路发现与容灾（v1.1.0）。
 *
 * 同源客户端把「当前可用服务器列表」放在一个公开可读的加密配置文件里（字节云对象存储），
 * 客户端拉取后在内存里随机挑一条使用；线路失效时切换下一条。这里做等价实现：
 *   1. 依次尝试 [HOST_SOURCES]，首个成功即用；
 *   2. 解密得到 `Server` 数组（形如 ["www.xxx.net", ...]）；
 *   3. 进程内缓存，遇失败调用 [failover] 切下一条。
 *
 * 实测（2026-09-29）：两条配置源均 200，解出 4 条线路且 search 接口全部可用。
 */
internal object JmApiHost {

    private const val TAG = "JmApiHost"

    /** 线路配置源（客户端常量）。 */
    private val HOST_SOURCES = listOf(
        "https://rup4a04-c01.tos-ap-southeast-1.bytepluses.com/newsvr-2025.txt",
        "https://rup4a04-c02.tos-cn-hongkong.bytepluses.com/newsvr-2025.txt",
    )

    private const val UA =
        "Mozilla/5.0 (Linux; Android 15; V2417A) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/128.0.0.0 Mobile Safari/537.36"

    /**
     * v2.2.0 P0：**静态兜底池**。
     * 原来配置源全挂时只会「沿用旧值」，而冷启动时旧值是空列表 → 一条线路都没有，
     * 首次搜索直接失败。这里合并官方硬编码（PythonApi.smali）与我们动态配置里见过的全部域名。
     * 顺序按 2026-10-23 实测（手机 TCP:443 建连 + 可用性）排，最快的在前。
     */
    private val FALLBACK_HOSTS = listOf(
        "www.cdnutc.me",
        "www.cdngwc.club",
        "www.cdngwc.cc",
        "www.cdnutc.cc",
        "www.cdnhjk.net",
        "www.cdngwc.net",
    )

    /** 体检结果有效期 / 配置缓存有效期 / 单条探测超时 */
    private const val PROBE_TTL_MS = 30 * 60 * 1000L
    private const val CACHE_TTL_MS = 6 * 60 * 60 * 1000L
    // v2.2.1：2.5s 太短 —— 真机实测 5G 下到 Cloudflare 的 TLS 握手就要 0.7~4.3s，
    // 首版体检把 6 条全判成「超时」（而搜索其实正常）。放到 6s，仍远小于一次下载。
    private const val PROBE_TIMEOUT_MS = 6_000L
    private const val COOLDOWN_MS = 10 * 60 * 1000L

    @Volatile private var appCtx: Context? = null
    @Volatile private var lastProbeAt = 0L
    private val cooldownUntil = ConcurrentHashMap<String, Long>()

    @Volatile
    private var hosts: List<String> = emptyList()

    @Volatile
    private var index: Int = 0

    private val lock = Mutex()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    /** 体检专用客户端：2.5s 超时，慢的线路不该拖住启动。 */
    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Application.onCreate 里调一次：拿到 Context 用来缓存线路配置。 */
    fun init(context: Context) {
        appCtx = context.applicationContext
        loadCachedHosts()
    }

    private fun prefs() = appCtx?.getSharedPreferences("jm_api_host", Context.MODE_PRIVATE)

    private fun loadCachedHosts() {
        val p = prefs() ?: return
        val ts = p.getLong("ts", 0L)
        if (System.currentTimeMillis() - ts > CACHE_TTL_MS) return
        val raw = p.getString("hosts", null) ?: return
        val list = raw.split(',').filter { it.isNotBlank() }
        if (list.isNotEmpty()) {
            hosts = list
            index = 0
            Log.i(TAG, "线路来自本地缓存（${((System.currentTimeMillis() - ts) / 60000)} 分钟前）：$list")
        }
    }

    private fun saveCachedHosts(list: List<String>) {
        prefs()?.edit()
            ?.putString("hosts", list.joinToString(","))
            ?.putLong("ts", System.currentTimeMillis())
            ?.apply()
    }

    /** 探测单条线路：能拿到任意 HTTP 响应（含 403）就算「通」，返回耗时毫秒。 */
    private fun probe(host: String): Long? {
        val t0 = SystemClock.elapsedRealtime()
        return runCatching {
            val req = Request.Builder().url("https://$host/").header("User-Agent", UA).build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.code in 200..499) SystemClock.elapsedRealtime() - t0 else null
            }
        }.getOrNull()
    }

    /**
     * v2.2.0 P0：冷启动体检 —— 并发探测「动态配置 ∪ 静态兜底」，按可用性 + 耗时排序。
     * 结果 30 分钟内复用；探测失败的线路进 10 分钟冷却，避免反复撞同一堵墙。
     */
    suspend fun warmUp(): List<String> {
        if (hosts.isEmpty()) runCatching { refresh() }
        val now = System.currentTimeMillis()
        if (now - lastProbeAt < PROBE_TTL_MS && hosts.isNotEmpty()) return hosts

        val pool = (hosts + FALLBACK_HOSTS).distinct()
        val results = coroutineScope {
            pool.map { h -> async(Dispatchers.IO) { h to probe(h) } }.awaitAll()
        }
        val okCount = results.count { it.second != null }
        // v2.2.1：一条都探不通时，**不要**把所有线路打进冷却 —— 多半是当前网络/探针问题，
        // 而不是 6 条线路同时坏了。此时保留原顺序，正常请求照旧能跑（真机验证过：
        // 体检 0/6 的同时搜索完全正常）。
        if (okCount == 0) {
            cooldownUntil.clear()
            lastProbeAt = now
            Log.w(TAG, "体检全体失败（$PROBE_TIMEOUT_MS ms 内无响应），保持原顺序、不冷却任何线路")
            return hosts
        }
        val ranked = results
            .sortedWith(compareBy({ it.second == null }, { it.second ?: Long.MAX_VALUE }))
            .map { it.first }
        results.forEach { (h, ms) ->
            if (ms == null) cooldownUntil[h] = System.currentTimeMillis() + COOLDOWN_MS
            else cooldownUntil.remove(h)
        }
        if (ranked.isNotEmpty()) {
            hosts = ranked
            index = 0
            lastProbeAt = now
            saveCachedHosts(ranked)
            val ok = results.count { it.second != null }
            Log.i(
                TAG,
                "体检完成（$ok/${results.size} 可用）→ " +
                    ranked.joinToString { h ->
                        val ms = results.first { it.first == h }.second
                        "$h=${ms?.let { "${it}ms" } ?: "超时"}"
                    }
            )
        }
        return hosts
    }

    /**
     * 已确认 TLS 不可用的线路（v1.2.8 真机实测）。
     *
     * 诊断结论：设备上逐条直连 `/album` 验证，只有 `www.cdnhjk.net` 抛
     * `SSLHandshakeException: Chain validation failed`，cause 是
     * `TrustManagerImpl.getTrustedChainForServer` —— Android 走证书里的
     * AIA「颁发者网址」去补中间证书，而该路径在当前网络下不通。
     * 另外三条（cdngwc.cc / .net / .club）TLS 正常。
     *
     * 证书本身没坏（电脑端握手成功、链完整 3 层），**因此不需要放宽证书校验** ——
     * 直接把这台设备的坏线路排除掉即可，也就不必牺牲中间人防护。
     */
    @Volatile
    private var badHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * 标记线路不可用（仅限 TLS 握手类错误），后续 current()/failover() 会跳过。
     *
     * 非 suspend：内部只做集合操作与切换，不触发 `refresh()`（那是 suspend）。
     */
    fun markBad(host: String, reason: String) {
        if (host.isBlank()) return
        if (badHosts.add(host)) {
            Log.w(TAG, "线路标记为不可用并跳过：$host（$reason）")
        }
        // 若这条正是当前在用的，索引前移一格（等价于同步的 failover）
        if (hosts.isNotEmpty() && hosts.getOrNull(index) == host) {
            val n = hosts.size
            repeat(n) {
                index = (index + 1) % n
                if (hosts[index] !in badHosts) {
                    Log.w(TAG, "线路切换 → ${hosts[index]}")
                    return
                }
            }
            Log.w(TAG, "已无可用线路")
        }
    }

    /** 当前线路（未初始化时先拉配置）；无可用线路返回 null。 */
    suspend fun current(): String? {
        if (hosts.isEmpty()) refresh()
        return pickUsable()
    }

    /** 切换下一条**可用**线路（容灾）。 */
    suspend fun failover(): String? {
        if (hosts.size <= 1) return pickUsable()
        // 最多轮一圈，跳过已被标记不可用的线路
        repeat(hosts.size) {
            index = (index + 1) % hosts.size
            if (pickUsable() != null) {
                Log.w(TAG, "线路切换 → ${hosts[index % hosts.size]}")
                return pickUsable()
            }
        }
        return null
    }

    /** 在 hosts 中找一条未被标记 bad 的线路；找不到返回 null。 */
    private fun pickUsable(): String? {
        val list = hosts
        if (list.isEmpty()) return null
        val now = System.currentTimeMillis()
        for (i in list.indices) {
            val h = list[(index + i) % list.size]
            if (h !in badHosts && (cooldownUntil[h] ?: 0L) <= now) {
                if (i > 0) index = (index + i) % list.size
                return h
            }
        }
        // 全在冷却里：宁可试一条，也别直接失败（冷却只是「别优先用」，不是「禁用」）
        return list.getOrNull(index)
    }

    /** 拉取并解密线路配置；成功则替换缓存并复位到第 0 条。 */
    suspend fun refresh(): List<String> = lock.withLock {
        // v2.0.9：配置源改为**并行**拉取。原来串行 try 两个源，第一个源挂掉时要先等满
        // readTimeout(12s) 才轮到第二个 —— 冷启动/切网后首个搜索就是这么被拖慢的。
        // 并行后最坏只花一个超时时间；仍按 HOST_SOURCES 顺序取第一个成功解密的源（行为不变）。
        val texts = coroutineScope {
            HOST_SOURCES.map { src ->
                async(Dispatchers.IO) { runCatching { fetchText(src) }.getOrNull()?.trim() }
            }.awaitAll()
        }
        for (text in texts) {
            if (text.isNullOrEmpty()) continue

            val plain = JmApiCrypto.decryptHostConfig(text) ?: continue
            val list = runCatching {
                val arr = JSONObject(plain).optJSONArray("Server") ?: return@runCatching null
                (0 until arr.length())
                    .mapNotNull { arr.optString(it).takeIf { h -> h.isNotBlank() } }
            }.getOrNull()

            if (!list.isNullOrEmpty()) {
                hosts = list
                index = 0
                saveCachedHosts(list)
                Log.i(TAG, "线路已就绪：$list")
                return@withLock list
            }
        }
        // v2.2.0：拉不到就用静态兜底池，绝不空手而归
        if (hosts.isEmpty()) {
            hosts = FALLBACK_HOSTS
            index = 0
            Log.w(TAG, "线路配置拉取失败，启用静态兜底池：$FALLBACK_HOSTS")
        } else {
            Log.w(TAG, "线路配置拉取失败，沿用旧值：$hosts")
        }
        hosts
    }

    private suspend fun fetchText(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("空响应体")
        }
    }
}
