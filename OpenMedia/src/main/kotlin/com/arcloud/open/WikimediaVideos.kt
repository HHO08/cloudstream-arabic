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
import com.lagradost.cloudstream3.newHomePageResponse
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import org.json.JSONObject

/**
 * ويكيميديا كومنز — فيديوهات بترخيص حرّ (CC / ملكية عامة)، مستضافة على سيرفرات ويكيميديا.
 * قانونية بلا أي جدال، وثباتها كله من ثبات المؤسسة نفسها.
 */
class WikimediaVideos : MainAPI() {
    override var mainUrl = "https://commons.wikimedia.org"
    override var name = "ويكيميديا"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Documentary, TvType.Movie)

    companion object {
        private const val API = "https://commons.wikimedia.org/w/api.php"
        private const val TTL = 12L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        private val SECTIONS = linkedMapOf(
            "وثائقيات" to "filetype:video documentary film",
            "طبيعة وحياة برية" to "filetype:video wildlife",
            "فضاء" to "filetype:video NASA mission",
            "تاريخ وأرشيف" to "filetype:video history archive",
            "علوم" to "filetype:video physics experiment",
            "حفلات وموسيقى" to "filetype:video concert performance"
        )
    }

    override val mainPage = mainPageOf(*SECTIONS.keys.map { it to SECTIONS.getValue(it) }.toTypedArray())

    /**
     * نهج خطوتين: بحث خفيف (list=search) ثم جلب معلومات الملفات دفعة واحدة.
     * السبب: نهج generator+imageinfo يفشل كثيراً بـ "cirrussearch-too-busy-error".
     */
    private suspend fun runSearch(query: String, limit: Int = 15): List<SearchResponse> {
        // بحث نصّي (قد يرد "too busy") ثم احتياط قاطع عبر تصنيف ويكيميديا
        val titles = searchTitles(query, limit)
        val found = if (titles.isEmpty()) emptyList() else fileInfos(titles)
        return if (found.isNotEmpty()) found else categoryFallback()
    }

    /**
     * احتياط لا يعتمد على محرك البحث إطلاقاً: جلب أعضاء "Category:Videos" مباشرة.
     * هذا يجعل القسم لا يعود فارغاً أبداً حتى لو كان البحث محجوباً.
     */
    private suspend fun categoryFallback(): List<SearchResponse> {
        val url = "$API?action=query&generator=categorymembers&gcmtitle=Category%3AVideos" +
            "&gcmtype=file&gcmlimit=24&prop=imageinfo&iiprop=url%7Cmime&iiurlwidth=480&format=json"
        val raw = ArCache.get("wm:cat", 30L * 60L * 1000L) {
            try {
                ArHttp.text(url, headers = mapOf("Accept" to "application/json", "User-Agent" to ArHttp.APP_UA))
            } catch (e: Exception) { null }
        } ?: return emptyList()
        return parsePages(raw)
    }

    private suspend fun searchTitles(query: String, limit: Int): List<String> {
        val url = "$API?action=query&list=search&srsearch=${enc(query)}&srnamespace=6&srlimit=$limit&format=json"
        repeat(2) { attempt ->
            val raw = ArCache.get("wm:s:$url:$attempt", TTL) {
                try { ArHttp.text(url, headers = mapOf("Accept" to "application/json", "User-Agent" to ArHttp.APP_UA)) } catch (e: Exception) { null }
            } ?: return@repeat
            val arr = try { JSONObject(raw).optJSONObject("query")?.optJSONArray("search") } catch (e: Exception) { null }
            if (arr != null && arr.length() > 0) {
                return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.optString("title")?.ifBlank { null } }
            }
        }
        return emptyList()
    }

    private suspend fun fileInfos(titles: List<String>): List<SearchResponse> {
        val out = ArrayList<SearchResponse>()
        titles.chunked(20).forEach { chunk ->
            val joined = chunk.joinToString("|")
            val url = "$API?action=query&titles=${enc(joined).replace("+", "%20")}" +
                "&prop=imageinfo&iiprop=url%7Cmime&iiurlwidth=480&format=json"
            val raw = ArCache.get("wm:i:$joined", TTL) {
                try { ArHttp.text(url, headers = mapOf("Accept" to "application/json", "User-Agent" to ArHttp.APP_UA)) } catch (e: Exception) { null }
            } ?: return@forEach
            out.addAll(parsePages(raw))
        }
        return out
    }

    /** يحوّل رد API إلى نتائج — مشترك بين البحث والتصنيف. */
    private fun parsePages(raw: String): List<SearchResponse> {
        val pages = try {
            JSONObject(raw).optJSONObject("query")?.optJSONObject("pages")
        } catch (e: Exception) { null } ?: return emptyList()

        val out = ArrayList<SearchResponse>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val mime = info.optString("mime")
            if (!mime.startsWith("video/")) continue

            val fileUrl = info.optString("url")
            if (!fileUrl.startsWith("http")) continue

            val title = page.optString("title")
                .removePrefix("File:")
                .substringBeforeLast('.')
                .replace('_', ' ')
                .let { ArText.cleanTitle(it) }

            val thumb = info.optString("thumburl").takeIf { it.startsWith("http") }
            out.add(
                newMovieSearchResponse(title, listOf(fileUrl, thumb ?: "", mime).joinToString(SEP), TvType.Documentary) {
                    this.posterUrl = thumb
                }
            )
        }
        return out
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = runSearch(request.data)
        return newHomePageResponse(request.name, items, hasNext = false)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return runSearch("filetype:video $query", 40)
    }

    override suspend fun load(url: String): LoadResponse {
        val parts = url.split(SEP)
        val fileUrl = parts.getOrNull(0)?.takeIf { it.startsWith("http") }
            ?: throw IllegalStateException("رابط ملف غير صالح")
        val thumb = parts.getOrNull(1)?.takeIf { it.startsWith("http") }

        return newMovieLoadResponse(
            fileUrl.substringAfterLast('/').replace('_', ' ').substringBeforeLast('.'),
            url,
            TvType.Documentary,
            fileUrl
        ) {
            this.posterUrl = thumb
            this.tags = listOf("ويكيميديا كومنز", "ترخيص حرّ")
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val fileUrl = data.substringBefore(SEP)
        if (!fileUrl.startsWith("http")) return false
        callback.invoke(arLink(this.name, "مشاهدة", fileUrl, referer = mainUrl))
        return true
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
