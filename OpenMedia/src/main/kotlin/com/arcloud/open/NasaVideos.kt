package com.arcloud.open

import com.arcloud.core.ArCache
import com.arcloud.core.ArHttp
import com.arcloud.core.ArQuality
import com.arcloud.core.arLink
import com.lagradost.cloudstream3.HomePageResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.mainPageOf
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import org.json.JSONObject

/**
 * ناسا — مكتبة الفيديو الرسمية (images-api.nasa.gov). محتوى ملكية عامة بالكامل.
 * كل عنصر يُفتح بأعلى جودة متاحة مع بدائل أقل حجماً.
 */
class NasaVideos : MainAPI() {
    override var mainUrl = "https://images-api.nasa.gov"
    override var name = "ناسا"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Documentary)

    companion object {
        private const val TTL = 12L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        private val SECTIONS = linkedMapOf(
            "أبولو والقمر" to "apollo moon",
            "المريخ" to "mars rover",
            "الأرض من الفضاء" to "earth from space",
            "محطة الفضاء" to "space station",
            "أرتيميس" to "artemis",
            "تلسكوب جيمس ويب" to "james webb",
            "السدم والمجرات" to "nebula galaxy",
            "إقلاع الصواريخ" to "rocket launch"
        )
    }

    /** عنوان دقيق لكل عنصر (واجهة ناسا ترجع المعرّف بدل العنوان عند البحث به). */
    private val titles = HashMap<String, String>()

    override val mainPage = mainPageOf(*SECTIONS.keys.map { it to SECTIONS.getValue(it) }.toTypedArray())

    private suspend fun searchVideos(query: String, limit: Int = 30): List<SearchResponse> {
        val url = "$mainUrl/search?q=${enc(query)}&media_type=video&page_size=$limit"
        val raw = ArCache.get("nasa:q:$url", TTL) {
            try { ArHttp.text(url, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        } ?: return emptyList()

        val items = try {
            JSONObject(raw).optJSONObject("collection")?.optJSONArray("items") ?: return emptyList()
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<SearchResponse>()
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val data = item.optJSONArray("data")?.optJSONObject(0) ?: continue
            val id = data.optString("nasa_id").ifBlank { continue }
            val title = data.optString("title").ifBlank { id }
            val thumb = item.optJSONArray("links")?.optJSONObject(0)?.optString("href")
                ?.takeIf { it.startsWith("http") }

            titles[id] = title
            out.add(
                newMovieSearchResponse(title, id, TvType.Documentary) {
                    this.posterUrl = thumb
                }
            )
        }
        return out
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse =
        newHomePageResponse(request.name, searchVideos(request.data), hasNext = false)

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return searchVideos(query, 40)
    }

    override suspend fun load(url: String): LoadResponse {
        // المكتبة تحوّل المعرّف إلى رابط كامل عبر fixUrl، فنستعيد المعرّف الحقيقي
        val id = url.substringBefore(SEP).substringAfterLast('/').substringBefore('?').substringBefore('&')
        val metaUrl = "$mainUrl/search?nasa_id=$id"
        val raw = ArCache.get("nasa:meta:$id", TTL) {
            try { ArHttp.text(metaUrl, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        }

        var title = titles[id] ?: id
        var plot: String? = null
        var poster: String? = null

        if (raw != null) {
            val item = try {
                JSONObject(raw).optJSONObject("collection")?.optJSONArray("items")?.optJSONObject(0)
            } catch (e: Exception) { null }
            val data = item?.optJSONArray("data")?.optJSONObject(0)
            val remote = data?.optString("title")?.takeIf { it.isNotBlank() && it != id }
            if (remote != null) title = remote
            plot = data?.optString("description")?.takeIf { it.isNotBlank() }
            poster = item?.optJSONArray("links")?.optJSONObject(0)?.optString("href")
                ?.takeIf { it.startsWith("http") }
        }

        return newMovieLoadResponse(title, url, TvType.Documentary, id) {
            this.posterUrl = poster
            this.plot = plot
            this.tags = listOf("ناسا", "ملكية عامة")
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val id = data.substringBefore(SEP).substringAfterLast('/').substringBefore('?')
        val raw = ArCache.get("nasa:asset:$id", TTL) {
            try { ArHttp.text("$mainUrl/asset/$id") } catch (e: Exception) { null }
        } ?: return false

        val files = try {
            JSONObject(raw).optJSONObject("collection")?.optJSONArray("items") ?: return false
        } catch (e: Exception) { return false }

        var found = false
        for (i in 0 until files.length()) {
            val href = files.optJSONObject(i)?.optString("href") ?: continue
            val isVideo = href.endsWith(".mp4", true) || href.endsWith(".mov", true) ||
                href.endsWith(".m3u8", true) || href.endsWith(".webm", true)
            if (!isVideo) continue

            val quality = when {
                href.contains("~orig", true) -> 1080
                href.contains("720", true) -> 720
                href.contains("large", true) -> 720
                href.contains("medium", true) -> 480
                href.contains("small", true) -> 360
                href.contains("mobile", true) -> 360
                else -> 0
            }
            callback.invoke(
                arLink(
                    source = this.name,
                    name = "ناسا • ${ArQuality.label(quality)}",
                    url = href,
                    referer = mainUrl,
                    quality = quality
                )
            )
            found = true
        }
        return found
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
