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
 * القرآن الكريم — تلاوات كاملة لـ 246 قارئاً من واجهة mp3quran العامة.
 * كل قارئ يُعرض كـ 114 سورة قابلة للتشغيل مباشرة (نطاق MP3 من CDN سريع).
 */
class QuranRecitations : MainAPI() {
    override var mainUrl = "https://mp3quran.net"
    override var name = "القرآن الكريم"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Audio)

    companion object {
        private const val API = "https://mp3quran.net/api/v3/reciters?language=ar"
        private const val TTL = 24L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        /** أسماء السور الـ114 — تُعرض كحلقات مرتّبة. */
        private val SURAHS = listOf(
            "الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال",
            "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء",
            "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء",
            "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر",
            "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية",
            "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر",
            "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة",
            "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج",
            "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ",
            "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق",
            "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين",
            "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر",
            "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد",
            "الإخلاص", "الفلق", "الناس"
        )
    }

    private data class Reciter(val id: String, val name: String, val server: String, val count: Int)

    private suspend fun reciters(): List<Reciter> {
        val raw = ArCache.get("quran:reciters", TTL) {
            try { ArHttp.text(API, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        } ?: return emptyList()

        val arr = try {
            JSONObject(raw).optJSONArray("reciters") ?: return emptyList()
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<Reciter>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val moshaf = o.optJSONArray("moshaf") ?: continue
            // بعض القرّاء لهم أكثر من مصحف (مرتل/مجوّد) — نأخذ الأول
            val m = moshaf.optJSONObject(0) ?: continue
            val server = m.optString("server")
            if (!server.startsWith("http")) continue
            out.add(
                Reciter(
                    id = o.optString("id"),
                    name = o.optString("name").ifBlank { "قارئ" },
                    server = server,
                    count = m.optInt("surah_total", 114)
                )
            )
        }
        return out
    }

    override val mainPage = mainPageOf(
        "جميع القرّاء" to "all",
        "القرّاء المشهورون" to "top"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val all = reciters()
        if (all.isEmpty()) return newHomePageResponse(request.name, emptyList())
        val list = if (request.data == "top") all.take(40) else all
        return newHomePageResponse(request.name, list.map { it.toItem() }, hasNext = false)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return reciters()
            .filter { ArText.contains(it.name, query) }
            .map { it.toItem() }
    }

    override suspend fun load(url: String): LoadResponse {
        val id = url.substringAfterLast("/").substringBefore('?')
        val reciter = reciters().firstOrNull { it.id == id }
            ?: throw IllegalStateException("القارئ غير موجود")

        val episodes = (1..reciter.count.coerceAtMost(SURAHS.size)).map { n ->
            newEpisode("${reciter.server}${"%03d".format(n)}.mp3") {
                this.name = "سورة ${SURAHS[n - 1]}"
                this.episode = n
                this.season = 1
            }
        }

        return newTvSeriesLoadResponse(reciter.name, url, TvType.Audio, episodes) {
            this.plot = "تلاوة كاملة — ${reciter.count} سورة"
            this.tags = listOf("القرآن الكريم", "تلاوة")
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
        callback.invoke(arLink(this.name, "تلاوة", src))
        return true
    }

    private fun Reciter.toItem(): SearchResponse =
        newMovieSearchResponse(name, "$mainUrl/reciter/$id", TvType.Audio) {
            this.posterUrl = "https://www.mp3quran.net/api/v3/images/reciters/$id.webp"
        }
}
