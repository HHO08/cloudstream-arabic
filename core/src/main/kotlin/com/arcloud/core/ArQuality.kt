package com.arcloud.core

/**
 * استخراج وترتيب الجودة. المستودعات الضعيفة تعرض السيرفرات بترتيب عشوائي،
 * فيضغط المستخدم على 360p وهو يملك 1080p. هنا الترتيب محسوب.
 */
object ArQuality {

    private val HEIGHT = Regex("(?<![0-9])(2160|1440|1080|900|720|576|540|480|360|288|240)(?![0-9])")

    private val LABELS = mapOf(
        "4k" to 2160, "uhd" to 2160, "2160p" to 2160,
        "fhd" to 1080, "fullhd" to 1080, "full hd" to 1080, "1080p" to 1080, "hd+" to 1080,
        "hd" to 720, "720p" to 720, "hq" to 720,
        "sd" to 480, "480p" to 480,
        "low" to 360, "360p" to 360, "cam" to 240, "camrip" to 240, "ts" to 240,
        "عالي" to 720, "عالية" to 720, "متوسط" to 480, "متوسطة" to 480,
        "منخفض" to 360, "منخفضة" to 360, "جيد" to 720, "ممتاز" to 1080
    )

    /** يُرجع الارتفاع بالبكسل، أو 0 إذا كانت الجودة غير معروفة. */
    fun parse(raw: String?): Int {
        if (raw.isNullOrBlank()) return 0
        val s = ArText.digits(raw.lowercase())
        HEIGHT.find(s)?.value?.toIntOrNull()?.let { return it }
        for ((label, height) in LABELS) {
            if (s.contains(label)) return height
        }
        return 0
    }

    fun label(height: Int): String = when {
        height >= 2160 -> "4K"
        height >= 1440 -> "1440p"
        height >= 1080 -> "1080p"
        height >= 720 -> "720p"
        height >= 480 -> "480p"
        height >= 360 -> "360p"
        height > 0 -> "${height}p"
        else -> "تلقائي"
    }

    /** ترتيب تنازلي: الأعلى جودة أولاً، وغير المعروف في الآخر. */
    fun <T> sortDesc(items: List<T>, qualityOf: (T) -> Int): List<T> =
        items.sortedWith(compareByDescending<T> { qualityOf(it).let { q -> if (q <= 0) Int.MIN_VALUE else q } })

    /**
     * تفضيل السيرفر: جودة أعلى، ثم تجنّب المدى المنخفض (cam/ts)،
     * ثم الاسم الأقصر (عادةً السيرفر الأساسي الأسرع).
     */
    fun score(name: String?, url: String?, height: Int): Int {
        var score = height
        val n = (name ?: "").lowercase()
        if (n.contains("cam") || n.contains("ts ") || n.contains("حملة")) score -= 5000
        if (url != null && (url.contains(".m3u8") || url.contains(".mp4"))) score += 50
        if (n.contains("direct") || n.contains("مباشر")) score += 25
        return score
    }
}
