package com.arcloud.live

import com.arcloud.core.ArCache
import com.arcloud.core.ArHttp
import com.arcloud.core.ArLive
import com.arcloud.core.ArQuality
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
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newLiveStreamLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink

/**
 * قنوات عربية مباشرة — 480+ قناة مصنّفة من قوائم iptv-org المفتوحة.
 *
 * نقاط القوة مقابل مزوّدي البث المعتادين:
 *  - تصنيف حقيقي (أخبار/رياضة/أفلام/أطفال/دينية...) بدل قائمة مسطّحة.
 *  - يقرأ Referer وUser-Agent من الملف، وهي السبب الأول لفشل قنوات عربية.
 *  - كاش 6 ساعات: تنقل سريع بلا تحميل 1MB عند كل ضغطة.
 *  - بحث متسامح مع الهمزات والتشكيل.
 */
class IptvArabic : MainAPI() {
    override var mainUrl = "https://iptv-org.github.io"
    override var name = "قنوات عربية +"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = false
    override val supportedTypes = setOf(TvType.Live)

    companion object {
        private const val PLAYLIST = "https://iptv-org.github.io/iptv/languages/ara.m3u"
        private const val TTL = 6L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        /** التصنيفات المعروضة → قيمة group-title في الملف (null = الأفضل جودة). */
        private val CATEGORIES = linkedMapOf(
            "الأفضل جودة" to "",
            "أخبار" to "News",
            "رياضة" to "Sports",
            "أفلام" to "Movies",
            "مسلسلات" to "Series",
            "أطفال" to "Kids",
            "دينية" to "Religious",
            "موسيقى" to "Music",
            "وثائقيات" to "Documentary",
            "ترفيه" to "Entertainment",
            "عام" to "General",
            "أخرى" to "Undefined"
        )
    }

    override val mainPage = mainPageOf(
        *CATEGORIES.keys.map { it to it }.toTypedArray()
    )

    /** ذاكرة سريعة: رابط البث → القناة، حتى لا يخطئ العنوان عند الفتح. */
    private val known = HashMap<String, ArLive.Channel>()

    private suspend fun channels(): List<ArLive.Channel> =
        ArCache.get("iptv-ara", TTL) {
            val raw = ArHttp.text(PLAYLIST, headers = mapOf("Accept" to "*/*"))
            val parsed = ArLive.parseM3u(raw)
            ArLive.dedupe(parsed)
        } ?: emptyList()

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val all = channels()
        if (all.isEmpty()) return newHomePageResponse(request.name, emptyList())

        val wanted = CATEGORIES[request.data] ?: request.data
        val list = if (wanted.isBlank()) {
            ArQuality.sortDesc(all, { it.quality })
        } else {
            ArQuality.sortDesc(
                all.filter { ch -> ch.group.split(';').any { it.trim().equals(wanted, true) } },
                { it.quality }
            )
        }

        return newHomePageResponse(
            request.name,
            list.map { it.toItem() },
            hasNext = false
        )
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return channels()
            .filter { ArText.contains(it.name, query) || ArText.contains(it.tvgId, query) }
            .let { ArQuality.sortDesc(it, { c -> c.quality }) }
            .map { it.toItem() }
    }

    override suspend fun load(url: String): LoadResponse {
        val ch = known[url] ?: channels().firstOrNull { it.url == url }
        val data = ch?.let { listOf(it.url, it.name, it.referrer ?: "", it.userAgent ?: "", it.quality.toString()).joinToString(SEP) }
            ?: listOf(url, "قناة", "", "", "0").joinToString(SEP)
        return newLiveStreamLoadResponse(ch?.name ?: "بث مباشر", url, data)
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val parts = data.split(SEP)
        val streamUrl = parts.getOrNull(0)?.takeIf { it.startsWith("http") } ?: return false
        val title = parts.getOrNull(1) ?: "قناة"
        val referrer = parts.getOrNull(2).orEmpty()
        val userAgent = parts.getOrNull(3).orEmpty()
        val quality = parts.getOrNull(4)?.toIntOrNull() ?: 0

        val headers = if (userAgent.isNotBlank()) mapOf("User-Agent" to userAgent) else emptyMap()

        callback.invoke(
            arLink(
                source = this.name,
                name = "$title • ${ArQuality.label(quality)}",
                url = streamUrl,
                referer = referrer,
                quality = quality,
                headers = headers
            )
        )
        return true
    }

    private fun ArLive.Channel.toItem(): SearchResponse {
        known[url] = this
        return newLiveSearchResponse(name, url, TvType.Live) {
            this.posterUrl = logo
        }
    }
}
