package com.arcloud.worldtv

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
import com.lagradost.cloudstream3.newLiveSearchResponse
import com.lagradost.cloudstream3.newLiveStreamLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import org.json.JSONArray
import org.json.JSONObject

/**
 * راديو عربي — واجهة radio-browser.info العامة (1,545 محطة عربية).
 * كل محطة تحمل: الاسم، الشعار، البلد، الترميز، ومعدل البت الذي نستعمله كـ"جودة".
 */
class ArabicRadio : MainAPI() {
    override var mainUrl = "https://de1.api.radio-browser.info"
    override var name = "راديو عربي وعالمي"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Live)

    companion object {
        private const val API = "https://de1.api.radio-browser.info"
        private const val UA = "ArabicCloudstream/1.0"
        private const val TTL = 6L * 60L * 60L * 1000L
        private const val LIMIT = 250
        private const val SEP = "\u0001"

        private val COUNTRIES = linkedMapOf(
            "الجزائر" to "DZ", "المغرب" to "MA", "تونس" to "TN", "ليبيا" to "LY",
            "مصر" to "EG", "السعودية" to "SA", "الإمارات" to "AE", "قطر" to "QA",
            "الكويت" to "KW", "البحرين" to "BH", "عُمان" to "OM", "الأردن" to "JO",
            "لبنان" to "LB", "سوريا" to "SY", "العراق" to "IQ", "فلسطين" to "PS",
            "اليمن" to "YE", "السودان" to "SD", "موريتانيا" to "MR", "الصومال" to "SO"
        )

        private const val QURAN = "$API/json/stations/bytag/quran?hidebroken=true&limit=$LIMIT&order=clickcount&reverse=true"
        private const val TOP_WORLD = "$API/json/stations/topclick/120"

        /** دول كبرى — محطاتها بالمئات، ونفس المنطق يعمل عليها. */
        private val WORLD = linkedMapOf(
            "الولايات المتحدة" to "US", "بريطانيا" to "GB", "فرنسا" to "FR", "ألمانيا" to "DE",
            "تركيا" to "TR", "إسبانيا" to "ES", "إيطاليا" to "IT", "الهند" to "IN",
            "البرازيل" to "BR", "اليابان" to "JP", "روسيا" to "RU", "كندا" to "CA"
        )
    }

    override val mainPage = mainPageOf(
        "القرآن الكريم" to "QURAN",
        "الأكثر استماعاً عالمياً" to "TOP",
        *COUNTRIES.keys.map { it to COUNTRIES.getValue(it) }.toTypedArray(),
        *WORLD.keys.map { it to WORLD.getValue(it) }.toTypedArray()
    )

    private suspend fun fetch(url: String): List<SearchResponse> {
        val raw = ArCache.get("radio:$url", TTL) {
            try {
                ArHttp.text(url, headers = mapOf("User-Agent" to UA, "Accept" to "application/json"))
            } catch (e: Exception) {
                null
            }
        } ?: return emptyList()

        val arr = try {
            JSONArray(raw)
        } catch (e: Exception) {
            return emptyList()
        }

        val out = ArrayList<SearchResponse>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val stream = o.optString("url_resolved").ifBlank { o.optString("url") }
            if (!stream.startsWith("http")) continue
            // بعض المحطات رابطها صفحة الموقع لا بث — نتجاهلها
            val homepage = o.optString("homepage")
            if (stream.endsWith("/") || (homepage.isNotBlank() && stream.trimEnd('/') == homepage.trimEnd('/'))) continue
            val title = o.optString("name").trim().ifBlank { "محطة" }
            val logo = o.optString("favicon").takeIf { it.startsWith("http") }
            val bitrate = o.optInt("bitrate", 0)
            val tags = o.optString("tags")

            out.add(
                newLiveSearchResponse(title, stream, TvType.Live) {
                    this.posterUrl = logo
                }
            )
            // نحتفظ ببيانات إضافية في خريطة مؤقتة للاستخدام في loadLinks
            meta[stream] = listOf(title, bitrate.toString(), tags)
        }
        return out
    }

    /** بيانات مساعدة: رابط البث → (الاسم، معدل البت، الوسوم). */
    private val meta = HashMap<String, List<String>>()

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = when (request.data) {
            "QURAN" -> QURAN
            "TOP" -> TOP_WORLD
            else -> "$API/json/stations/bycountrycodeexact/${request.data}?hidebroken=true&limit=$LIMIT&order=clickcount&reverse=true"
        }

        val items = fetch(url)
        return newHomePageResponse(request.name, items, hasNext = false)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = ArText.normalize(query)
        if (q.isBlank()) return emptyList()
        val url = "$API/json/stations/search?name=${enc(query)}&hidebroken=true&limit=80&order=clickcount&reverse=true"
        return fetch(url)
    }

    override suspend fun load(url: String): LoadResponse {
        val info = meta[url]
        val title = info?.getOrNull(0) ?: "محطة راديو"
        val bitrate = info?.getOrNull(1)?.toIntOrNull() ?: 0
        val tags = info?.getOrNull(2).orEmpty()
        val data = listOf(url, title, bitrate.toString(), tags).joinToString(SEP)
        return newLiveStreamLoadResponse(title, url, data)
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val parts = data.split(SEP)
        val streamUrl = parts.getOrNull(0)?.takeIf { it.startsWith("http") } ?: return false
        val title = parts.getOrNull(1) ?: "محطة"
        val bitrate = parts.getOrNull(2)?.toIntOrNull() ?: 0

        callback.invoke(
            arLink(
                source = this.name,
                name = if (bitrate > 0) "$title • ${bitrate}kbps" else title,
                url = streamUrl,
                referer = "",
                quality = bitrate,
                headers = mapOf("User-Agent" to UA)
            )
        )
        return true
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
