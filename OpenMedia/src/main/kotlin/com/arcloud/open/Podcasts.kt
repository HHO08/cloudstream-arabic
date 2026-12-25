package com.arcloud.open

import com.arcloud.core.ArCache
import com.arcloud.core.ArHttp
import com.arcloud.core.ArRss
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
 * بودكاست — بحث iTunes العام (واجهة مجانية بلا مفتاح) + قراءة RSS الحقيقي للحلقات.
 * كل برنامج بودكاست يُعرض كمسلسل بحلقاته، والصوت يُشغَّل مباشرة.
 */
class Podcasts : MainAPI() {
    override var mainUrl = "https://itunes.apple.com"
    override var name = "بودكاست"
    override var lang = "ar"
    override val hasMainPage = true
    override val hasQuickSearch = true
    override val supportedTypes = setOf(TvType.Podcast, TvType.AudioBook)

    companion object {
        private const val TTL = 6L * 60L * 60L * 1000L
        private const val SEP = "\u0001"

        private val SECTIONS = linkedMapOf(
            "أخبار" to "أخبار اليوم",
            "قرآن وتلاوات" to "القرآن الكريم",
            "ثقافة وتاريخ" to "تاريخ عربي",
            "تقنية" to "تقنية",
            "رياضة" to "رياضة",
            "اقتصاد" to "اقتصاد",
            "صحة" to "صحة",
            "علوم" to "علوم",
            "قصص أطفال" to "قصص أطفال",
            "كوميديا" to "كوميديا"
        )
    }

    override val mainPage = mainPageOf(*SECTIONS.keys.map { it to SECTIONS.getValue(it) }.toTypedArray())

    private data class Show(val title: String, val feed: String, val art: String?, val author: String?)

    private suspend fun searchShows(term: String, limit: Int = 40): List<Show> {
        val url = "$mainUrl/search?term=${enc(term)}&media=podcast&limit=$limit&country=SA"
        val raw = ArCache.get("pods:$url", TTL) {
            try { ArHttp.text(url, headers = mapOf("Accept" to "application/json")) } catch (e: Exception) { null }
        } ?: return emptyList()

        val results = try {
            JSONObject(raw).optJSONArray("results") ?: return emptyList()
        } catch (e: Exception) { return emptyList() }

        val out = ArrayList<Show>(results.length())
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            val feed = o.optString("feedUrl")
            if (!feed.startsWith("http")) continue
            out.add(
                Show(
                    title = o.optString("collectionName").ifBlank { o.optString("trackName") },
                    feed = feed,
                    art = o.optString("artworkUrl600").takeIf { it.startsWith("http") },
                    author = o.optString("artistName").takeIf { it.isNotBlank() }
                )
            )
        }
        return out
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = searchShows(request.data).map { it.toSearch() }
        return newHomePageResponse(request.name, items, hasNext = false)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        return searchShows(query, 50).map { it.toSearch() }
    }

    override suspend fun load(url: String): LoadResponse {
        val xml = ArCache.get("rss:$url", 30L * 60L * 1000L) {
            try { ArHttp.text(url, headers = mapOf("Accept" to "application/rss+xml, application/xml, */*")) }
            catch (e: Exception) { null }
        }

        val feed = ArRss.parse(xml.orEmpty())
        val episodes = feed.items.mapNotNull { item ->
            val src = item.enclosure ?: return@mapNotNull null
            newEpisode(src) {
                this.name = item.title
                this.description = item.description
                this.runTime = item.durationSeconds?.let { it / 60 }
            }
        }

        if (episodes.isEmpty()) {
            throw IllegalStateException("تعذّر قراءة حلقات هذا البودكاست")
        }

        return newTvSeriesLoadResponse(
            feed.title ?: url.substringAfterLast('/'),
            url,
            TvType.Podcast,
            episodes
        ) {
            this.posterUrl = feed.image
            this.plot = feed.description
            this.tags = listOf("بودكاست")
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

    private fun Show.toSearch(): SearchResponse =
        newMovieSearchResponse(title, feed, TvType.Podcast) { this.posterUrl = art }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
}
