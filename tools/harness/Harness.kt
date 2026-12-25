// مشغّل اختبار حقيقي للمزوّدين: يستدعي getMainPage / search / load / loadLinks فعلياً
// على الشبكة، ويطبع ما يحدث بالضبط — بلا Android وبلا تخمين.
@file:Suppress("UNUSED_PARAMETER")

import com.arcloud.cinema.ArchiveArabic
import com.arcloud.cinema.PublicDomain
import com.arcloud.live.ArabicNews
import com.arcloud.live.IptvArabic
import com.arcloud.open.Audiobooks
import com.arcloud.open.NasaVideos
import com.arcloud.open.Podcasts
import com.arcloud.open.QuranRecitations
import com.arcloud.open.WikimediaVideos
import com.arcloud.worldtv.ArabicRadio
import com.arcloud.worldtv.WorldLive
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.system.exitProcess

private var current = ""
private var passed = 0
private var failed = 0
private val failures = ArrayList<String>()

private fun ok(msg: String) { passed++; println("   [PASS] $msg") }
private fun bad(msg: String) { failed++; failures.add(msg); println("   [FAIL] $msg") }

private suspend fun <T> step(label: String, block: suspend () -> T): T? = try {
    val started = System.currentTimeMillis()
    val result = withTimeout(120_000) { block() }
    val ms = System.currentTimeMillis() - started
    println("   · $label (${ms}ms)")
    result
} catch (e: Throwable) {
    bad("[$current] $label -> ${e::class.simpleName}: ${e.message?.take(120)}")
    null
}

private suspend fun runProvider(api: MainAPI, vararg queries: String) {
    current = api.javaClass.simpleName
    println("\n▶ ${api.name}  (${api.javaClass.simpleName})  lang=${api.lang}  types=${api.supportedTypes}")

    var firstItem: SearchResponse? = null

    if (api.mainPage.isNotEmpty()) {
        val req = api.mainPage.first()
        val home = step("getMainPage(\"${req.name}\")") { api.getMainPage(0, req) }
        if (home == null) {
            // فشل القسم الأول؛ جرّب القسم الثاني قبل الحكم
            api.mainPage.getOrNull(1)?.let { alt ->
                val h2 = step("getMainPage(\"${alt.name}\") [بديل]") { api.getMainPage(0, alt) }
                if (h2 != null) {
                    val n = h2.items.sumOf { it.list.size }
                    if (n > 0) ok("mainPage(alt): $n items") else bad("mainPage(alt) EMPTY")
                    firstItem = h2.items.firstOrNull { it.list.isNotEmpty() }?.list?.first()
                }
            }
        } else {
            val n = home.items.sumOf { it.list.size }
            if (n > 0) {
                ok("mainPage: $n items in ${home.items.size} sections")
                firstItem = home.items.firstOrNull { it.list.isNotEmpty() }?.list?.first()
            } else bad("mainPage EMPTY")
        }
    }

    var searchOk = false
    for (q in queries) {
        val found = step("search(\"$q\")") { api.search(q) }
        if (found != null && found.isNotEmpty()) {
            ok("search(\"$q\"): ${found.size} results")
            searchOk = true
            if (firstItem == null) firstItem = found.first()
            break
        }
    }
    if (!searchOk) bad("search returned 0 for all queries")

    val item = firstItem
    if (item == null) {
        bad("no item to test load()")
        return
    }

    val loaded = step("load()") { api.load(item.url) }
    if (loaded == null) return
    val label = loaded.name ?: "(بلا عنوان)"
    val eps = loaded.episodes.size
    ok("load: type=${loaded.type} | episodes=$eps | poster=${loaded.posterUrl != null}")

    val dataForLinks = loaded.episodes.firstOrNull()?.data
        ?: (loaded as? com.lagradost.cloudstream3.MovieLoadResponse)?.dataUrl
        ?: (loaded as? com.lagradost.cloudstream3.LiveStreamLoadResponse)?.dataUrl

    if (dataForLinks.isNullOrBlank()) {
        println("   ⚠ لا بيانات تشغيل (dataUrl فارغ)")
        return
    }

    val links = ArrayList<ExtractorLink>()
    val subs = ArrayList<SubtitleFile>()
    val okLinks = step("loadLinks()") {
        api.loadLinks(dataForLinks, false, { subs.add(it) }, { links.add(it) })
    }
    if (okLinks != null) {
        if (links.isNotEmpty()) {
            val l = links.first()
            ok("links: ${links.size} | q=${l.quality} | ${l.url.take(60)}")
            if (l.url.isBlank()) bad("empty link url")
        } else bad("loadLinks returned no link")
        if (subs.isNotEmpty()) ok("subtitles: ${subs.size}")
    }
}

fun main(): Unit = runBlocking {
    println("══════ اختبار حقيقي للمزوّدين على الشبكة ══════")

    runProvider(IptvArabic(), "الجزيرة", "beIN", "MBC")
    runProvider(ArabicNews(), "سكاي", "الجزيرة")
    runProvider(WorldLive(), "beIN", "news")
    runProvider(ArabicRadio(), "القرآن", "quran")
    runProvider(QuranRecitations(), "العفاسي", "الحصري")
    runProvider(Podcasts(), "قصص", "quran")
    runProvider(Audiobooks(), "Dumas", "Monte")
    runProvider(WikimediaVideos(), "space", "nature")
    runProvider(NasaVideos(), "apollo", "mars")
    runProvider(ArchiveArabic(), "الرسالة", "cinema")
    runProvider(PublicDomain(), "cartoon", "popeye")

    println("\n══════ النتيجة: $passed ناجح / $failed فاشل ══════")
    if (failures.isNotEmpty()) {
        println("الفشل:")
        failures.forEach { println("  • $it") }
    }
    exitProcess(if (failed > 0) 1 else 0)
}
