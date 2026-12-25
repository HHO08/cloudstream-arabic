# إضافة مزوّد جديد في ~40 سطراً

## ١) أنشئ المجلد
```
MyProvider/
├── build.gradle.kts
└── src/main/
    ├── AndroidManifest.xml
    └── kotlin/com/arcloud/myprovider/
        ├── MyProvider.kt
        └── MyProviderPlugin.kt
```
`settings.gradle.kts` يكتشف المجلد تلقائياً — لا حاجة لتعديله.

## ٢) `build.gradle.kts`
```kotlin
import com.android.build.api.dsl.LibraryExtension

version = 1   // ارفع الرقم عند كل تعديل، وإلا CloudStream لا يحدّث الإضافة

cloudstream {
    description = "وصف قصير"
    authors = listOf("اسمك")
    status = 1              // 0 معطّل · 1 يعمل · 2 بطيء · 3 تجريبي
    language = "ar"
    tvTypes = listOf("Movie", "TvSeries", "Live")
    iconUrl = "https://www.google.com/s2/favicons?domain=mysite.com&sz=%size%"
}

extensions.configure<LibraryExtension> {
    namespace = "com.arcloud.myprovider"
    sourceSets.getByName("main").java.srcDir(rootProject.file("core/src/main/kotlin"))
}
```

## ٣) `AndroidManifest.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

## ٤) المزوّد — المحرّك يتكفّل بالباقي
```kotlin
package com.arcloud.myprovider

import com.arcloud.core.*
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.ExtractorLink
import org.jsoup.nodes.Element

class MyProvider : MainAPI() {
    override var mainUrl = "https://mysite.example"
    override var name = "اسم الموقع"
    override var lang = "ar"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val mainPage = mainPageOf("أحدث" to "/latest", "أفلام" to "/movies")

    private data class Item(val title: String, val href: String, val poster: String?)

    private suspend fun list(path: String): List<Item> {
        val doc = ArHttp.text("$mainUrl$path").let { org.jsoup.Jsoup.parse(it) }
        return doc.select("div.movie-item").mapNotNull { el: Element ->
            val a = el.selectFirst("a[href]") ?: return@mapNotNull null
            Item(
                title = ArText.cleanTitle(a.text()),
                href = a.attr("href"),
                poster = el.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } }
            )
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = list("${request.data}/page/$page").map { it.toSearch() }
        return newHomePageResponse(request.name, items, hasNext = items.isNotEmpty())
    }

    override suspend fun search(query: String): List<SearchResponse> =
        list("/?s=${ArText.normalize(query).replace(" ", "+")}")
            .filter { ArText.similarity(it.title, query) > 0.3 }   // ← مطابقة عربية متسامحة
            .map { it.toSearch() }

    override suspend fun load(url: String): LoadResponse {
        val doc = ArHttp.text(url).let { org.jsoup.Jsoup.parse(it) }
        val title = ArText.cleanTitle(doc.selectFirst("h1")?.text())
        val eps = doc.select("a.episode").map { el ->
            val t = el.text()
            val info = ArEpisodes.parse(t)          // ← يفهم "الحلقة ١٢" و"S02E12"
            newEpisode(el.attr("href")) {
                this.name = t
                this.season = info.season
                this.episode = info.episode
            }
        }
        val alt = doc.select("a.server").map { it.attr("data-url") }
        return if (eps.isNotEmpty())
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, eps) { this.posterUrl = "" }
        else
            newMovieLoadResponse(title, url, TvType.Movie, alt.joinToString(",")) { this.posterUrl = "" }
    }

    override suspend fun loadLinks(
        data: String, isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit
    ): Boolean {
        var found = false
        val page = ArHttp.text(if (data.startsWith("http")) data else "$mainUrl$data")
        org.jsoup.Jsoup.parse(page).select("video source, a.serve").forEach { el ->
            val link = el.attr("abs:src").ifBlank { el.attr("href") }
            if (!link.startsWith("http")) return@forEach
            val q = ArQuality.parse(link + " " + el.attr("title"))   // ← ترتيب الجودة
            callback.invoke(ExtractorLink(name, ArQuality.label(q), link, referer = mainUrl, quality = q, isM3U8 = link.contains(".m3u8")))
            found = true
        }
        return found
    }

    private fun Item.toSearch(): SearchResponse =
        newMovieSearchResponse(title, fixUrl(href), TvType.Movie) { this.posterUrl = poster }
}
```

## ٥) الإضافة
```kotlin
package com.arcloud.myprovider

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class MyProviderPlugin : Plugin() {
    override fun load(context: Context) { registerMainAPI(MyProvider()) }
}
```

## ٦) بناء وتجربة
```bash
./gradlew MyProvider:make          # → MyProvider/build/MyProvider.cs3
./gradlew make makePluginsJson     # → build/plugins.json (كل الإضافات)
python3 tools/check_sources.py     # تأكد أن روابطك حيّة
```

## قواعد ذهبية (من تجربة إصلاح مزوّدات)
1. **لا تكتب مُحدِّداً (selector) هشاً**: اعتمد على `class` ثابت أو JSON API، لا على ترتيب `div:nth-child`.
2. **مرّر `Referer`** دائماً لروابط الفيديو؛ 80% من الأعطال سببها هذا.
3. **لا تفترض الجودة من الاسم**: استخدم `ArQuality.parse` على النص الكامل (العنوان + الرابط + الخصائص).
4. **افحص 3 صفحات قبل البناء**: الرئيسية، نتيجة بحث، وصفحة مشاهدة. إن اختلفت البنية، عالج كل حالة.
5. **ارفع `version`** في `build.gradle.kts` عند أي تعديل، وإلا لن يصل التحديث للمستخدم.
