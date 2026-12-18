package com.example.jmreader.data.repository

import com.example.jmreader.data.local.Book
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 首页「推荐」快照缓存（v2.1.6）。
 *
 * 定位：**一页 JSON**，24 小时过期，放在 cacheDir（系统清理也不心疼）。
 * 进首页先用它立刻画出内容，后台再刷新一次 —— 这是「极致轻量」和「一进来就有东西看」的交集：
 * 不加依赖、不加常驻线程、不加图片缓存，只多一个几十 KB 的文本文件。
 */
object DiscoverCache {

    private const val TTL_MS = 24 * 60 * 60 * 1000L

    data class Snapshot(val books: List<Book>, val seed: String, val ts: Long)

    fun load(cacheDir: String?): Snapshot? = runCatching {
        val f = file(cacheDir) ?: return null
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        val arr = o.optJSONArray("books") ?: return null
        val books = ArrayList<Book>(arr.length())
        for (i in 0 until arr.length()) {
            val b = arr.getJSONObject(i)
            books.add(
                Book(
                    id = b.getInt("id"),
                    title = b.optString("title"),
                    author = b.optString("author"),
                    coverUrl = b.optString("cover"),
                    tags = b.optString("tags"),
                    description = b.optString("desc"),
                    pageCount = b.optInt("pages"),
                )
            )
        }
        Snapshot(books, o.optString("seed"), o.optLong("ts"))
    }.getOrNull()

    fun isFresh(s: Snapshot?): Boolean =
        s != null && s.books.isNotEmpty() && System.currentTimeMillis() - s.ts < TTL_MS

    fun save(cacheDir: String?, seed: String, books: List<Book>) {
        runCatching {
            val f = file(cacheDir) ?: return
            val arr = JSONArray()
            books.forEach { b ->
                arr.put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("title", b.title)
                        put("author", b.author)
                        put("cover", b.coverUrl)
                        put("tags", b.tags)
                        put("desc", b.description)
                        put("pages", b.pageCount)
                    }
                )
            }
            f.writeText(
                JSONObject().apply {
                    put("ts", System.currentTimeMillis())
                    put("seed", seed)
                    put("books", arr)
                }.toString()
            )
        }
    }

    private fun file(cacheDir: String?): File? =
        cacheDir?.let { File(it, "discover.json") }
}
