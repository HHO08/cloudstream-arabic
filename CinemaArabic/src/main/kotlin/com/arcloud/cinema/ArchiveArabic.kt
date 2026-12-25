package com.arcloud.cinema

import com.arcloud.core.ArCache
import com.arcloud.core.ArHttp
import com.arcloud.core.ArQuality
import com.arcloud.core.ArSubs
import com.arcloud.core.ArText
import com.arcloud.core.arLink
import com.arcloud.core.arSubtitle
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
 * أفلام عربية من archive.org — مصدر ثابت لا يعتمد على سكرابينغ صفحات متغيّرة:
 *  - واجهة بحث JSON رسمية (advancedsearch.php)
 *  - ملفات mp4 مباشرة (h.264) بصيغتين للجودة
 *  - ملفات ترجمة .srt عربية تُكتشف تلقائياً وتُمرَّر للتطبيق
 */
open class ArchiveArabic : MainAPI() {
    override var mainUrl = "https://archive.org"
    override var name = "سينما الأرشيف"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.Movie)

    companion object {
        private const val TTL = 24L * 60L * 60L * 1000L
        private const val SEP = "\u0001"
        private const val FIELDS = "identifier,title,year,description,creator,downloads"

    }

    /** الأقسام = استعلامات archive.org جاهزة. تُورَّث وتُستبدل في المزوّدات الفرعية. */
    open val sections: LinkedHashMap<String, String> = linkedMapOf(
        "سينما مصرية كلاسيكية" to "subject:(Egyptian cinema) AND mediatype:(movies)",
        "أفلام نادرة" to "collection:(feature_films) AND language:(Arabic)",
        "سينما عربية" to "language:(Arabic) AND mediatype:(movies) AND format:(h.264)",
        "وثائقيات عربية" to "language:(Arabic) AND mediatype:(movies) AND subject:(documentary)",
        "كلاسيكيات عالمية بالعربية" to "collection:(classic_tv) AND language:(Arabic)"
    )

    override val mainPage get() = mainPageOf(*sections.keys.map { it to it }.toTypedArray())

    // ---------------------------------------------------------------- بحث

    private fun searchUrl(query: String, page: Int, rows: Int = 30): String =
        "$mainUrl/advancedsearch.php?q=${enc(query)}" +
            "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=description&fl[]=creator&fl[]=downloads" +
            "&rows=$rows&page=$page&output=json&sort[]=downloads+desc"

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    private suspend fun runQuery(query: String, page: Int, rows: Int = 30): List<SearchResponse> {
        val url = searchUrl(query, page, rows)
        val raw = ArCache.get("q:$url", TTL) { ArHttp.text(url) } ?: return emptyList()
        val docs = try {
            JSONObject(raw).getJSONObject("response").getJSONArray("docs")
        } catch (e: Exception) {
            return emptyList()
        }

        val out = ArrayList<SearchResponse>(docs.length())
        for (i in 0 until docs.length()) {
            val d = docs.optJSONObject(i) ?: continue
            val id = d.optString("identifier").ifBlank { continue }
            val title = ArText.cleanTitle(d.optString("title")).ifBlank { id }
            out.add(
                newMovieSearchResponse(title, "$mainUrl/details/$id", TvType.Movie) {
                    this.posterUrl = "$mainUrl/services/img/$id"
                    this.year = ArText.yearOf(d.optString("year")) ?: ArText.yearOf(title)
                }
            )
        }
        return out
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val query = sections[request.data] ?: request.data
        val items = runQuery(query, page)
        return newHomePageResponse(request.name, items, hasNext = items.size >= 30)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = ArText.cleanTitle(query)
        if (q.isBlank()) return emptyList()
        // بحث في العنوان + الوصف، مقصور على الأفلام
        return runQuery("(title:($q) OR description:($q)) AND mediatype:(movies)", 1, 40)
    }

    // ---------------------------------------------------------------- صفحة العمل

    private fun metadataUrl(identifier: String) = "$mainUrl/metadata/$identifier"

    override suspend fun load(url: String): LoadResponse {
        val id = url.substringAfter("/details/").substringBefore('?').trim()
        if (id.isBlank()) throw IllegalArgumentException("معرّف غير صالح: $url")

        val meta = fetchMeta(id)
        val title = ArText.cleanTitle(meta.optJSONObject("metadata")?.optString("title")).ifBlank { id }
        val desc = meta.optJSONObject("metadata")?.optString("description")?.let { stripHtml(it) }
        val year = ArText.yearOf(meta.optJSONObject("metadata")?.optString("year")) ?: ArText.yearOf(title)
        val creator = meta.optJSONObject("metadata")?.optString("creator")
        val videos = videoFiles(meta)

        return newMovieLoadResponse(title, url, TvType.Movie, id) {
            this.posterUrl = "$mainUrl/services/img/$id"
            this.year = year
            this.plot = desc
            this.tags = listOfNotNull(creator?.takeIf { it.isNotBlank() })
            this.comingSoon = videos.isEmpty()
            this.duration = meta.optJSONObject("metadata")?.optString("runtime")?.let { parseRuntime(it) }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val id = data.substringBefore(SEP).trim()
        if (id.isBlank()) return false

        val meta = fetchMeta(id)
        val videos = videoFiles(meta)
        if (videos.isEmpty()) return false

        // الترجمة أولاً حتى تكون جاهزة عند بدء التشغيل
        videos.flatMap { it.subs }
            .distinct()
            .forEach { name ->
                val lang = ArSubs.langOf(name)
                subtitleCallback.invoke(
                    arSubtitle(lang, "$mainUrl/download/$id/${encPath(name)}")
                )
            }

        videos.sortedByDescending { it.quality }.forEach { v ->
            callback.invoke(
                arLink(
                    source = this.name,
                    name = "${ArQuality.label(v.quality)} • ${if (v.faststart) "mp4" else "أرشيف"}",
                    url = "$mainUrl/download/$id/${encPath(v.name)}",
                    referer = mainUrl,
                    quality = v.quality
                )
            )
        }
        return videos.isNotEmpty()
    }

    // ---------------------------------------------------------------- أدوات

    private data class Video(val name: String, val quality: Int, val faststart: Boolean, val subs: List<String>)

    private suspend fun fetchMeta(id: String): JSONObject {
        val raw = ArCache.get("meta:$id", TTL) { ArHttp.text(metadataUrl(id)) }
            ?: throw IllegalStateException("تعذّر جلب بيانات $id من archive.org")
        return JSONObject(raw)
    }

    private fun videoFiles(meta: JSONObject): List<Video> {
        val files = meta.optJSONArray("files") ?: return emptyList()
        val subs = ArrayList<String>()
        val videos = ArrayList<Video>()

        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            val name = f.optString("name")
            if (name.isBlank()) continue

            if (ArSubs.isSubtitleFile(name)) {
                subs.add(name)
                continue
            }
            val lower = name.lowercase()
            if (!lower.endsWith(".mp4") && !lower.endsWith(".m3u8") && !lower.endsWith(".mkv")) continue

            val format = f.optString("format").lowercase()
            val quality = when {
                lower.contains("512kb") || format.contains("512kb") -> 480
                lower.contains("1080") -> 1080
                lower.contains("720") -> 720
                format.contains("h.264") -> 0 // المصدر الرئيسي، الجودة تُترك للتلقائي
                else -> 0
            }
            videos.add(Video(name, quality, format.contains("h.264"), emptyList()))
        }

        val arSubs = subs.filter { ArSubs.langOf(it) == "ar" }
        val finalSubs = if (arSubs.isNotEmpty()) arSubs else subs
        return videos.map { it.copy(subs = finalSubs) }.distinctBy { it.name }
    }

    private fun encPath(name: String): String =
        name.split('/').joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun stripHtml(input: String): String =
        input.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&quot;", "\"").replace("&amp;", "&").replace("&nbsp;", " ")
            .trim()

    private fun parseRuntime(raw: String): Int? {
        val mins = Regex("(\\d{1,3})\\s*(?:min|دقيقة|دقائق)", RegexOption.IGNORE_CASE)
            .find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return mins?.times(60)
    }
}
