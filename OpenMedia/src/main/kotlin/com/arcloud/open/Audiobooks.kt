package com.arcloud.open

import com.arcloud.core.ArCache
import com.arcloud.core.ArHttp
import com.arcloud.core.ArText
import com.arcloud.core.arLink
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newEpisode
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newTvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import org.json.JSONObject

/**
 * كتب صوتية — LibriVox: كتب الملكية العامة يقرأها متطوعون (قانونية 100%).
 * كل كتاب يُعرض كمسلسل، وكل فصل حلقة قابلة للتشغيل.
 */
class Audiobooks : MainAPI() {
    override var mainUrl = "https://librivox.org"
    override var name = "كتب صوتية"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.AudioBook)

    companion object {
        private const val API = "https://librivox.org/api/feed/audiobooks"
        private const val TTL = 24L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        private val SECTIONS = linkedMapOf(
            "أحدث الإضافات" to 0,
            "استكشاف 1" to 30,
            "استكشاف 2" to 60,
            "استكشاف 3" to 90,
            "استكشاف 4" to 120,
            "استكشاف 5" to 150
        )
    }

    override val mainPage = mainPageOf(*SECTIONS.keys.map { it to it }.toTypedArray())

    private suspend fun list(offset: Int): List<SearchResponse> {
        val url = "$API?format=json&limit=30&offset=$offset&extended=0"
        val raw = ArCache.get("lv:list:$offset", TTL) {
            try { ArHttp.text(url, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        } ?: return emptyList()

        val books = try {
            JSONObject(raw).optJSONArray("books") ?: return emptyList()
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<SearchResponse>(books.length())
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            val id = b.optString("id").ifBlank { continue }
            val title = b.optString("title").trim().ifBlank { "كتاب" }
            out.add(
                newMovieSearchResponse(title, "$mainUrl/book/$id", TvType.AudioBook) {
                    this.posterUrl = null
                }
            )
        }
        return out
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val offset = SECTIONS[request.data] ?: 0
        return newHomePageResponse(request.name, list(offset), hasNext = true)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        val cached = ArCache.get("lv:q:${ArText.normalize(query)}", TTL) {
            fetchBooks(query)
        } ?: return emptyList()
        return cached
    }

    /** يجرّب: العنوان ثم المؤلف ثم التنقيب المحلي — واجهة LibriVox ضعيفة في البحث. */
    private suspend fun fetchBooks(query: String): List<SearchResponse>? {
        for (param in listOf("title", "author")) {
            val url = "$API?format=json&limit=40&$param=${enc(query)}&extended=0"
            val raw = try { ArHttp.text(url, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
                ?: continue
            val found = parseBooks(raw, query)
            if (found.isNotEmpty()) return found
        }
        // تنقيب محلي في أول 150 كتاباً
        val local = ArrayList<SearchResponse>()
        listOf(0, 30, 60, 90, 120).forEach { offset ->
            if (local.isNotEmpty()) return@forEach
            list(offset).forEach { if (ArText.contains(it.name, query)) local.add(it) }
        }
        return local
    }

    private fun parseBooks(raw: String, query: String): List<SearchResponse> {
        val books = try {
            JSONObject(raw).optJSONArray("books") ?: return emptyList()
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<SearchResponse>()
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            val id = b.optString("id").ifBlank { continue }
            val title = b.optString("title").trim()
            if (query.isNotBlank() && !ArText.contains(title, query)) continue
            out.add(newMovieSearchResponse(title, "$mainUrl/book/$id", TvType.AudioBook))
        }
        return out
    }

    override suspend fun load(url: String): LoadResponse {
        val id = url.substringAfterLast("/").substringBefore('?')
        val api = "$API?id=$id&format=json&extended=1"
        val raw = ArCache.get("lv:book:$id", TTL) {
            try { ArHttp.text(api, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        } ?: throw IllegalStateException("تعذّر جلب الكتاب")

        val book = try {
            JSONObject(raw).getJSONArray("books").getJSONObject(0)
        } catch (e: Exception) { throw IllegalStateException("بيانات كتاب غير صالحة") }

        val sections = book.optJSONArray("sections") ?: throw IllegalStateException("لا توجد فصول")
        val episodes = ArrayList<com.lagradost.cloudstream3.Episode>(sections.length())
        for (i in 0 until sections.length()) {
            val s = sections.optJSONObject(i) ?: continue
            val listen = s.optString("listen_url")
            if (!listen.startsWith("http")) continue
            episodes.add(
                newEpisode(listen) {
                    this.name = s.optString("title").ifBlank { "فصل ${i + 1}" }
                    this.episode = i + 1
                    this.season = 1
                }
            )
        }

        val authors = book.optJSONArray("authors")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("last_name")?.takeIf { it.isNotBlank() }
            }
        }.orEmpty()

        return newTvSeriesLoadResponse(
            book.optString("title").trim(),
            url,
            TvType.AudioBook,
            episodes
        ) {
            this.plot = book.optString("description")
                .replace(Regex("<[^>]+>"), "")
                .take(1200)
            this.tags = authors + listOfNotNull(book.optString("language").takeIf { it.isNotBlank() })
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val src = data.substringBefore(SEP)
        if (!src.startsWith("http")) return false
        callback.invoke(arLink(this.name, "تشغيل", src))
        return true
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
