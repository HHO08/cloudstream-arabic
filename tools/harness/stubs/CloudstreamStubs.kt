// ستَب (بديل مصغّر) لواجهة CloudStream — مطابق للتوقيعات الرسمية من مكتبة المشروع،
// هدفه الوحيد: تشغيل كود المزوّدين فعلياً على JVM بلا Android SDK، لكشف الأخطاء الحقيقية.
// لا يُستخدم في البناء النهائي للإضافات.
@file:Suppress("UNUSED_PARAMETER", "unused")

package com.lagradost.cloudstream3

import com.lagradost.cloudstream3.utils.ExtractorLink

enum class TvType {
    Movie, AnimeMovie, TvSeries, Cartoon, Anime, OVA, Torrent, Documentary,
    AsianDrama, Live, NSFW, Others, Music, AudioBook, CustomMedia, Audio, Podcast
}

// ---------------------------------------------------------------- نتائج البحث

open class SearchResponse(
    var name: String? = null,
    var url: String = "",
    var apiName: String? = null,
    var type: TvType = TvType.Movie
) {
    var posterUrl: String? = null
    var year: Int? = null
    var id: Int? = null
}

class MovieSearchResponse(name: String?, url: String, apiName: String?, type: TvType) :
    SearchResponse(name, url, apiName, type)

class LiveSearchResponse(name: String?, url: String, apiName: String?, type: TvType) :
    SearchResponse(name, url, apiName, type)

// ---------------------------------------------------------------- التحميل

open class LoadResponse(
    var name: String? = null,
    var url: String = "",
    var apiName: String? = null,
    var type: TvType = TvType.Movie
) {
    var posterUrl: String? = null
    var year: Int? = null
    var plot: String? = null
    var tags: List<String>? = null
    var duration: Int? = null
    var comingSoon: Boolean = false
    var episodes: MutableList<Episode> = mutableListOf()
}

class MovieLoadResponse(name: String?, url: String, apiName: String?, type: TvType, var dataUrl: String?) :
    LoadResponse(name, url, apiName, type)

class LiveStreamLoadResponse(name: String?, url: String, apiName: String?, var dataUrl: String?) :
    LoadResponse(name, url, apiName, TvType.Live)

class TvSeriesLoadResponse(name: String?, url: String, apiName: String?, type: TvType, episodes: List<Episode>) :
    LoadResponse(name, url, apiName, type) {
    init {
        this.episodes = episodes.toMutableList()
    }
}

class Episode(var data: String) {
    var name: String? = null
    var season: Int? = null
    var episode: Int? = null
    var posterUrl: String? = null
    var description: String? = null
    var runTime: Int? = null
    var date: Long? = null
}

// ---------------------------------------------------------------- الصفحة الرئيسية

data class HomePageList(val name: String, var list: List<SearchResponse>)
data class HomePageResponse(val items: List<HomePageList>, val hasNext: Boolean = false)
data class MainPageRequest(val name: String, val data: String) {
    val horizontalImages: Boolean = false
}

fun mainPageOf(vararg pages: Pair<String, String>): List<MainPageRequest> =
    pages.map { MainPageRequest(it.first, it.second) }

// ---------------------------------------------------------------- الترجمات

data class SubtitleFile(var lang: String, var url: String) {
    var headers: Map<String, String>? = null
}

suspend fun newSubtitleFile(lang: String, url: String, init: suspend SubtitleFile.() -> Unit = {}): SubtitleFile =
    SubtitleFile(lang, url).apply { init() }

// ---------------------------------------------------------------- MainAPI

abstract class MainAPI {
    open var name: String = "NONE"
    open var mainUrl: String = "NONE"
    open var lang: String = "en"
    open val hasMainPage: Boolean = false
    open val hasQuickSearch: Boolean = false
    open val supportedTypes: Set<TvType> = setOf(TvType.Movie)
    open val mainPage: List<MainPageRequest> = listOf(MainPageRequest("", ""))

    open suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse =
        HomePageResponse(emptyList())

    open suspend fun search(query: String): List<SearchResponse> = emptyList()

    open suspend fun load(url: String): LoadResponse = throw NotImplementedError()

    open suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean = throw NotImplementedError()

    open fun fixUrl(url: String): String =
        if (url.startsWith("http")) url
        else mainUrl.trimEnd('/') + "/" + url.trimStart('/')
}

// ---------------------------------------------------------------- البانيات

fun newHomePageResponse(name: String, list: List<SearchResponse>, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(listOf(HomePageList(name, list)), hasNext ?: list.isNotEmpty())

fun newHomePageResponse(list: List<HomePageList>, hasNext: Boolean? = null): HomePageResponse =
    HomePageResponse(list, hasNext ?: list.any { it.list.isNotEmpty() })

fun MainAPI.newMovieSearchResponse(
    name: String, url: String, type: TvType = TvType.Movie, init: MovieSearchResponse.() -> Unit = {}
): MovieSearchResponse = MovieSearchResponse(name, fixUrl(url), this.name, type).apply(init)

fun MainAPI.newLiveSearchResponse(
    name: String, url: String, type: TvType = TvType.Live, init: LiveSearchResponse.() -> Unit = {}
): LiveSearchResponse = LiveSearchResponse(name, fixUrl(url), this.name, type).apply(init)

suspend fun MainAPI.newMovieLoadResponse(
    name: String, url: String, type: TvType, dataUrl: String, init: suspend MovieLoadResponse.() -> Unit = {}
): MovieLoadResponse = MovieLoadResponse(name, url, this.name, type, dataUrl).apply { init() }

suspend fun MainAPI.newLiveStreamLoadResponse(
    name: String, url: String, dataUrl: String, init: suspend LiveStreamLoadResponse.() -> Unit = {}
): LiveStreamLoadResponse = LiveStreamLoadResponse(name, url, this.name, dataUrl).apply { init() }

suspend fun MainAPI.newTvSeriesLoadResponse(
    name: String, url: String, type: TvType, episodes: List<Episode>,
    init: suspend TvSeriesLoadResponse.() -> Unit = {}
): TvSeriesLoadResponse = TvSeriesLoadResponse(name, url, this.name, type, episodes).apply { init() }

fun MainAPI.newEpisode(url: String, init: Episode.() -> Unit = {}): Episode = Episode(url).apply(init)
