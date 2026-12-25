package com.arcloud.live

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
 * قنوات إخبارية عربية — روابط بث تم التحقق منها فعلياً (HTTP 200 + محتوى HLS).
 * لا سكرابينغ ولا صفحات وسيطة: الرابط يشغّل مباشرة، لذا هو الأكثر استقراراً.
 */
class ArabicNews : MainAPI() {
    override var mainUrl = "https://www.aljazeera.net"
    override var name = "إخبارية عربية"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Live)

    companion object {
        private const val SEP = "\u0001"

        private data class C(
            val title: String,
            val url: String,
            val logoDomain: String,
            val referrer: String = ""
        )

        /** تم اختبارها: كل رابط هنا ردّ بـ 200 ومحتوى #EXTM3U صالح. */
        private val CHANNELS = listOf(
            C("الجزيرة", "https://live-hls-web-aja.getaj.net/AJA/index.m3u8", "aljazeera.net"),
            C("الجزيرة مباشر", "https://live-hls-web-ajm.getaj.net/AJM/index.m3u8", "aljazeera.net"),
            C("سكاي نيوز عربية", "https://stream.skynewsarabia.com/hls/sna.m3u8", "skynewsarabia.com"),
            C("فرانس 24 عربي", "https://static.france24.com/live/F24_AR_HI_HLS/live_web.m3u8", "france24.com"),
            C("DW عربية", "https://dwamdstream102.akamaized.net/hls/live/2015525/dwstream102/index.m3u8", "dw.com"),
            C("RT عربي", "https://rt-arb.rttv.com/live/rtarab/playlist.m3u8", "arabic.rt.com")
        )
    }

    override val mainPage = mainPageOf("قنوات إخبارية" to "news")

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse =
        newHomePageResponse(request.name, CHANNELS.map { it.toItem() }, hasNext = false)

    override suspend fun search(query: String): List<SearchResponse> =
        CHANNELS.filter { it.title.contains(query, true) }.map { it.toItem() }

    override suspend fun load(url: String): LoadResponse {
        val ch = CHANNELS.firstOrNull { it.url == url }
            ?: return newLiveStreamLoadResponse("بث مباشر", url, url)
        val data = listOf(ch.url, ch.title, ch.referrer, "", "0").joinToString(SEP)
        return newLiveStreamLoadResponse(ch.title, ch.url, data)
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val parts = data.split(SEP)
        val streamUrl = parts.getOrNull(0)?.takeIf { it.startsWith("http") } ?: return false
        val title = parts.getOrNull(1) ?: name
        val referrer = parts.getOrNull(2).orEmpty()

        callback.invoke(
            arLink(
                source = this.name,
                name = title,
                url = streamUrl,
                referer = referrer,
                quality = 0
            )
        )
        return true
    }

    private fun C.toItem(): SearchResponse =
        newLiveSearchResponse(title, url, TvType.Live) {
            this.posterUrl = "https://www.google.com/s2/favicons?domain=$logoDomain&sz=256"
        }
}
