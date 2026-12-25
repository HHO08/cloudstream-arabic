package com.arcloud.worldtv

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
 * تلفزيون العالم — قوائم عامة مفتوحة (iptv-org): 11,484 قناة من 250 دولة.
 *
 * لماذا هذا مستقر: لا سكرابينغ صفحات، فقط ملفات M3U ثابتة على GitHub Pages
 * تُحدَّث آلياً من المجتمع. كل قسم يُحمَّل وحده (ملف صغير) فلا تنتظر 2.6MB لكل تصفح.
 */
class WorldLive : MainAPI() {
    override var mainUrl = "https://iptv-org.github.io"
    override var name = "تلفزيون العالم"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Live)

    companion object {
        private const val BASE = "https://iptv-org.github.io/iptv"
        private const val TTL = 12L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        /** أقسام التصنيف — الأرقام مقيسة فعلياً لحظة البناء. */
        private val CATEGORIES = linkedMapOf(
            "أخبار (1087)" to "$BASE/categories/news.m3u",
            "ترفيه (935)" to "$BASE/categories/entertainment.m3u",
            "دينية (837)" to "$BASE/categories/religious.m3u",
            "أفلام (773)" to "$BASE/categories/movies.m3u",
            "موسيقى (772)" to "$BASE/categories/music.m3u",
            "رياضة (547)" to "$BASE/categories/sports.m3u",
            "أطفال (465)" to "$BASE/categories/kids.m3u",
            "وثائقيات (236)" to "$BASE/categories/documentary.m3u",
            "طبخ (60)" to "$BASE/categories/cooking.m3u",
            "عائلة (59)" to "$BASE/categories/family.m3u"
        )

        /** دول عربية + كبرى — كل ملف صغير وسريع. */
        private val COUNTRIES = linkedMapOf(
            "الجزائر" to "dz", "المغرب" to "ma", "تونس" to "tn", "مصر" to "eg",
            "السعودية" to "sa", "الإمارات" to "ae", "قطر" to "qa", "الكويت" to "kw",
            "البحرين" to "bh", "عُمان" to "om", "الأردن" to "jo", "لبنان" to "lb",
            "سوريا" to "sy", "العراق" to "iq", "فلسطين" to "ps", "اليمن" to "ye",
            "السودان" to "sd", "ليبيا" to "ly", "موريتانيا" to "mr",
            "تركيا" to "tr", "فرنسا" to "fr", "بريطانيا" to "uk",
            "ألمانيا" to "de", "أمريكا" to "us"
        )

        private const val ALL = "$BASE/index.m3u"
    }

    override val mainPage = mainPageOf(
        *CATEGORIES.keys.map { it to CATEGORIES.getValue(it) }.toTypedArray(),
        *COUNTRIES.keys.map { it to "$BASE/countries/${COUNTRIES.getValue(it)}.m3u" }.toTypedArray(),
        "كل قنوات العالم (11,484)" to ALL
    )

    /** ذاكرة سريعة: رابط البث → القناة، لأن روابط كثيرة مشتركة بين قنوات. */
    private val known = HashMap<String, ArLive.Channel>()

    private suspend fun loadPlaylist(url: String): List<ArLive.Channel> =
        ArCache.get("wl:$url", TTL) {
            try {
                ArLive.dedupe(ArLive.parseM3u(ArHttp.text(url)))
            } catch (e: Exception) {
                emptyList()
            }
        } ?: emptyList()

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val channels = loadPlaylist(request.data)
        if (channels.isEmpty()) return newHomePageResponse(request.name, emptyList())
        return newHomePageResponse(
            request.name,
            ArQuality.sortDesc(channels, { it.quality }).map { it.toItem() },
            hasNext = false
        )
    }

    /** البحث في الفهرس الكامل — محفوظ 12 ساعة فلا يُحمَّل مع كل حرف. */
    override suspend fun search(query: String): List<SearchResponse> {
        if (query.length < 2) return emptyList()
        val all = ArCache.get("wl:all", TTL) {
            try {
                ArLive.dedupe(ArLive.parseM3u(ArHttp.text(ALL)))
            } catch (e: Exception) {
                emptyList()
            }
        } ?: emptyList()

        return all
            .filter { ArText.contains(it.name, query) || ArText.contains(it.group, query) }
            .let { ArQuality.sortDesc(it, { c -> c.quality }) }
            .take(120)
            .map { it.toItem() }
    }

    override suspend fun load(url: String): LoadResponse {
        val ch = findChannel(url)
        val data = encode(ch, url)
        return newLiveStreamLoadResponse(ch?.name ?: "قناة", ch?.url ?: url, data)
    }

    private suspend fun findChannel(url: String): ArLive.Channel? {
        known[url]?.let { return it }
        val all = ArCache.get("wl:all", TTL) {
            try {
                ArLive.dedupe(ArLive.parseM3u(ArHttp.text(ALL)))
            } catch (e: Exception) {
                emptyList()
            }
        } ?: return null
        return all.firstOrNull { it.url == url }
    }

    private fun encode(ch: ArLive.Channel?, url: String): String = listOf(
        ch?.url ?: url,
        ch?.name ?: "قناة",
        ch?.referrer ?: "",
        ch?.userAgent ?: "",
        (ch?.quality ?: 0).toString()
    ).joinToString(SEP)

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

        callback.invoke(
            arLink(
                source = this.name,
                name = "$title • ${ArQuality.label(quality)}",
                url = streamUrl,
                referer = referrer,
                quality = quality,
                headers = if (userAgent.isBlank()) emptyMap() else mapOf("User-Agent" to userAgent)
            )
        )
        return true
    }

    private fun ArLive.Channel.toItem(): SearchResponse {
        known[url] = this
        return newLiveSearchResponse(name, url, TvType.Live) { this.posterUrl = logo }
    }
}
