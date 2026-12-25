import com.arcloud.core.*
import java.io.File

var pass = 0
var fail = 0
fun check(name: String, cond: Boolean, info: String = "") {
    if (cond) { pass++; println("  PASS $name") } else { fail++; println("  FAIL $name  $info") }
}

fun main() {
    println("== ArText ==")
    check("همزات: إسماعيل == اسماعيل", ArText.normalize("إسماعيل") == ArText.normalize("اسماعيل"))
    check("تاء مربوطة: حلقة == حلقه", ArText.normalize("حلقة") == ArText.normalize("حلقه"))
    check("تشكيل يُحذف", ArText.normalize("الحَلَقَةُ") == "الحلقه", ArText.normalize("الحَلَقَةُ"))
    check("أرقام عربية", ArText.digits("١٢٣") == "123")
    check("contains متسامح", ArText.contains("مسلسل الأصدقاء", "الاصدقاء"))
    val s1 = ArText.similarity("فيلم الرسالة 1976", "الرسالة 1976 فيلم")
    check("تشابه عالٍ (${"%.2f".format(s1)})", s1 > 0.9)
    check("تشابه منخفض", ArText.similarity("فيلم الرسالة", "مسلسل باب الحارة") < 0.2)
    check("سنة", ArText.yearOf("Night 1969 remastered") == 1969)
    check("cleanTitle", ArText.cleanTitle("Movie.Name.2024.1080p.WEB-DL.x264") == "Movie Name 2024")

    println("== ArQuality ==")
    check("1080p", ArQuality.parse("1080p") == 1080)
    check("FHD", ArQuality.parse("FHD") == 1080)
    check("4K", ArQuality.parse("4K HDR") == 2160)
    check("عالي", ArQuality.parse("جودة عالية") == 720)
    check("720 داخل نص عربي", ArQuality.parse("قناة 720 بث") == 720)
    check("مجهول = 0", ArQuality.parse("قناة") == 0)
    val sorted = ArQuality.sortDesc(listOf("360p","1080p","مجهول"), { ArQuality.parse(it) })
    check("ترتيب تنازلي $sorted", sorted == listOf("1080p","360p","مجهول"))

    println("== ArEpisodes ==")
    check("الحلقة 12", ArEpisodes.episode("الحلقة 12") == 12)
    check("حلقة ١٢", ArEpisodes.episode("الحلقه ١٢") == 12)
    check("E07", ArEpisodes.episode("Show.E07.720p") == 7)
    check("S02E12", ArEpisodes.episode("S02E12") == 12 && ArEpisodes.season("S02E12") == 2)
    check("الموسم الثالث", ArEpisodes.season("الموسم الثالث") == 3)
    check("موسم 4", ArEpisodes.season("موسم 4") == 4)
    val eps = listOf("الحلقة 10","الحلقة 2","الحلقة 1")
    check("ترتيب طبيعي ${ArEpisodes.sortNaturally(eps){it}}", ArEpisodes.sortNaturally(eps){it} == listOf("الحلقة 1","الحلقة 2","الحلقة 10"))
    check("نطاق 1-5", ArEpisodes.expandRange("1-5") == listOf(1,2,3,4,5))

    println("== ArSubs ==")
    val srt = File("ar.srt").readText()
    val vtt = ArSubs.srtToVtt(srt)
    check("SRT→VTT يبدأ بـ WEBVTT", vtt.startsWith("WEBVTT"))
    check("فواصل النقاط", vtt.contains(" --> ") && !Regex("\\d{2}:\\d{2}:\\d{2},\\d{3}").containsMatchIn(vtt))
    check("langOf .ar.srt", ArSubs.langOf("movie.ar.srt") == "ar")
    check("langOf en", ArSubs.langOf("x.en.srt") == "en")
    val ass = "[Events]\nDialogue: 0,0:00:05.00,0:00:07.50,Default,,0,0,0,,{\\i1}مرحبا بك\n"
    check("ASS→VTT", ArSubs.assToVtt(ass).contains("مرحبا بك") && ArSubs.assToVtt(ass).contains("00:00:05.000"))

    println("== ArLive (ملف حقيقي) ==")
    val chans = ArLive.parseM3u(File("ara.m3u").readText())
    check("عدد القنوات > 400 (${chans.size})", chans.size > 400)
    check("لوغو مأخوذ", chans.count { it.logo != null } > 300)
    check("Referer مأخوذ", chans.count { !it.referrer.isNullOrBlank() } > 0)
    check("جودة مستخرجة", chans.count { it.quality > 0 } > 100)
    val dedup = ArLive.dedupe(chans)
    check("إزالة تكرار (${chans.size} → ${dedup.size})", dedup.size < chans.size)
    val groups = ArLive.groupByCategory(dedup)
    check("تصنيفات: ${groups.keys.take(6)}", groups.containsKey("News") && groups.containsKey("Sports"))
    val sample = dedup.first { it.name.contains("الجزيرة", true) || it.name.contains("2M", true) }
    println("  مثال: ${sample.name} | ${sample.group} | ${ArQuality.label(sample.quality)} | ref=${sample.referrer}")

    println("== ArRss (تغذية حقيقية) ==")
    val feedFile = File("feed.xml")
    if (feedFile.exists()) {
        val feed = ArRss.parse(feedFile.readText())
        check("عنوان التغذية موجود", !feed.title.isNullOrBlank(), "${feed.title}")
        check("عدد الحلقات > 0 (${feed.items.size})", feed.items.size > 0)
        val withAudio = feed.items.count { it.enclosure?.startsWith("http") == true }
        check("حلقات لها رابط صوت ($withAudio)", withAudio > 0)
        println("  مثال: ${feed.items.firstOrNull()?.title?.take(60)}")
    } else println("  (تخطّي: لا يوجد feed.xml)")

    check("مدة \"12:34\" = 754", ArRss.parseDuration("12:34") == 754)
    check("مدة \"1:02:03\" = 3723", ArRss.parseDuration("1:02:03") == 3723)

    println("\nالنتيجة: $pass ناجح / $fail فاشل")
    if (fail > 0) System.exit(1)
}
