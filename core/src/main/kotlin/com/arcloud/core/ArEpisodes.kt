package com.arcloud.core

/**
 * تحليل أرقام الحلقات والمواسم من نصوص عربية وإنجليزية:
 * "الحلقة 12" / "حلقه ١٢" / "E12" / "S02E12" / "الموسم الثالث" / "1-12".
 */
object ArEpisodes {

    private val SEASON_EN = Regex("(?i)\\bs(?:eason)?\\s*0*(\\d{1,2})\\b")
    private val SEASON_EN2 = Regex("(?i)\\bseason\\s*(\\d{1,2})\\b")
    private val SEASON_AR = Regex("(?:الموسم|موسم|جزء|الجزء)\\s*(?:الاول|الثاني|الثالث|الرابع|الخامس|السادس|السابع|الثامن|التاسع|العاشر|\\d{1,2})")

    // S02E12 / S2.E12 / s02e12 — الصيغة الأكثر شيوعاً في أسماء الملفات
    private val SXXEXX = Regex("(?i)s(\\d{1,2})\\s*[ ._\\-]*\\s*e(\\d{1,4})")

    private val EP_EN = Regex("(?i)\\b(?:episode|ep|e)\\s*[\\-:]?\\s*0*(\\d{1,4})\\b")
    private val EP_AR = Regex("(?:الحلقة|الحلقه|حلقة|حلقه|ح)\\s*(?:رقم)?\\s*[\\-:]?\\s*0*(\\d{1,4})")

    private val SPECIAL = Regex("(?i)\\b(?:ova|special|film|movie|سبيشل|خاصة)\\b")

    private val AR_ORDINALS = mapOf(
        "الاول" to 1, "الأول" to 1, "الثاني" to 2, "الثالث" to 3, "الرابع" to 4,
        "الخامس" to 5, "السادس" to 6, "السابع" to 7, "الثامن" to 8,
        "التاسع" to 9, "العاشر" to 10, "الحادي عشر" to 11, "الثاني عشر" to 12
    )

    data class EpInfo(val season: Int?, val episode: Int?, val special: Boolean = false) {
        /** تسمية موحّدة تُستخدم لمزامنة المشاهدة في CloudStream. */
        val key: String
            get() = if (season != null && episode != null) "S${season}E$episode"
            else episode?.let { "E$it" } ?: "?"
    }

    fun season(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        val s = ArText.digits(text)
        SXXEXX.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        SEASON_EN.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        SEASON_EN2.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        val ar = SEASON_AR.find(s)?.value ?: return null
        Regex("\\d{1,2}").find(ar)?.value?.toIntOrNull()?.let { return it }
        AR_ORDINALS.entries.firstOrNull { ar.contains(it.key) }?.let { return it.value }
        return null
    }

    fun episode(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        val s = ArText.digits(text)
        SXXEXX.find(s)?.groupValues?.getOrNull(2)?.toIntOrNull()?.let { return it }
        EP_AR.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        EP_EN.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        // احتياط: آخر رقم في العنوان إذا احتوى على كلمة حلقة
        if (s.contains("حلق") || s.contains("episode", true)) {
            Regex("\\d{1,4}").findAll(s).lastOrNull()?.value?.toIntOrNull()?.let { return it }
        }
        return null
    }

    fun parse(text: String?): EpInfo = EpInfo(
        season = season(text),
        episode = episode(text),
        special = text != null && SPECIAL.containsMatchIn(text)
    )

    /** يوسّع نطاقاً مثل "1-12" أو "الحلقات 1 الى 12" إلى قائمة أرقام. */
    fun expandRange(text: String?, max: Int = 2000): List<Int> {
        if (text.isNullOrBlank()) return emptyList()
        val s = ArText.digits(text)
        val m = Regex("(\\d{1,4})\\s*(?:-|–|الى|إلى|to)\\s*(\\d{1,4})").find(s) ?: return emptyList()
        val a = m.groupValues[1].toIntOrNull() ?: return emptyList()
        val b = m.groupValues[2].toIntOrNull() ?: return emptyList()
        if (a > b) return emptyList()
        return (a..b).take(max)
    }

    /**
     * ترتيب الحلقات ترتيباً طبيعياً: الحلقة 2 قبل 10، والمواسم مرتّبة.
     * المشكلة الشائعة: السرد الأبجدي يضع "الحلقة 10" قبل "الحلقة 2".
     */
    fun <T> sortNaturally(items: List<T>, nameOf: (T) -> String?): List<T> =
        items.sortedWith { x, y ->
            val ix = parse(nameOf(x))
            val iy = parse(nameOf(y))
            val cmpSeason = (ix.season ?: 1).compareTo(iy.season ?: 1)
            if (cmpSeason != 0) cmpSeason
            else (ix.episode ?: Int.MAX_VALUE).compareTo(iy.episode ?: Int.MAX_VALUE)
        }
}
