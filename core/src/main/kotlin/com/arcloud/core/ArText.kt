package com.arcloud.core

/**
 * تطبيع النص العربي للبحث والمطابقة.
 * المشكلة الحقيقية في المستودعات العربية: البحث عن "الحلقة" لا يجد "الحلقه"،
 * و"إسماعيل" لا يجد "اسماعيل"، والهمزات والتشكيل تكسر كل مطابقة.
 */
object ArText {

    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")

    private val DIGIT_MAP = mapOf(
        '٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4',
        '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9',
        '۰' to '0', '۱' to '1', '۲' to '2', '۳' to '3', '۴' to '4',
        '۵' to '5', '۶' to '6', '۷' to '7', '۸' to '8', '۹' to '9'
    )

    private val STOP_WORDS = setOf(
        "في", "من", "على", "عن", "الى", "إلى", "ال", "و", "او", "أو",
        "الذي", "التي", "هذا", "هذه", "مع", "كان", "كانت", "the", "a", "of", "and"
    )

    /** يحوّل الأرقام العربية-الهندية إلى لاتينية. */
    fun digits(input: String): String {
        val out = StringBuilder(input.length)
        for (c in input) out.append(DIGIT_MAP[c] ?: c)
        return out.toString()
    }

    /** تطبيع كامل: تشكيل + همزات + تاء مربوطة + ألف مقصورة + أرقام + ترقيم. */
    fun normalize(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var s = input.lowercase()
        s = DIACRITICS.replace(s, "")
        s = digits(s)
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    'أ', 'إ', 'آ', 'ٱ', 'ٲ', 'ٳ' -> 'ا'
                    'ى', 'ئ' -> 'ي'
                    'ة' -> 'ه'
                    'ؤ' -> 'و'
                    'گ' -> 'ك'
                    'پ' -> 'ب'
                    'ڤ' -> 'ف'
                    'چ' -> 'ج'
                    else -> c
                }
            )
        }
        s = NON_WORD.replace(sb.toString(), " ")
        return SPACES.replace(s, " ").trim()
    }

    /** كلمات مفتاحية بعد إزالة أدوات الربط. */
    fun tokens(input: String?): Set<String> =
        normalize(input).split(' ').filter { it.isNotBlank() && it !in STOP_WORDS && it.length > 1 }.toSet()

    /**
     * تشابه 0.0 .. 1.0 بين نصين — يُستعمل لكشف التكرار بين المصادر
     * (نفس الفيلم مرفوع باسم مختلف) ولمطابقة نتائج البحث.
     */
    fun similarity(a: String?, b: String?): Double {
        val ta = tokens(a)
        val tb = tokens(b)
        if (ta.isEmpty() || tb.isEmpty()) return 0.0
        if (ta == tb) return 1.0
        val inter = ta.count { t -> tb.any { it == t || it.startsWith(t) || t.startsWith(it) } }
        val union = ta.size + tb.size - inter
        return if (union <= 0) 0.0 else inter.toDouble() / union
    }

    /** بحث متسامح: يتجاهل التشكيل والهمزات. */
    fun contains(haystack: String?, needle: String?): Boolean {
        val n = normalize(needle)
        if (n.isBlank()) return true
        return normalize(haystack).contains(n)
    }

    /** يستخرج سنة الإنتاج من نص العنوان إن وُجدت. */
    fun yearOf(input: String?): Int? {
        val m = Regex("(?<![0-9])(19[2-9][0-9]|20[0-4][0-9])(?![0-9])").find(digits(input ?: ""))
        return m?.value?.toIntOrNull()
    }

    /** ينظّف اسم الملف/العنوان من الجودة والوسوم الزائدة. */
    fun cleanTitle(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = raw
        s = Regex("(?i)\\.(mp4|mkv|avi|mov|m3u8|webm)$").replace(s, "")
        s = Regex("(?i)[\\._\\-]\\s*(1080p|720p|480p|360p|2160p|4k|fhd|hd|sd|x264|x265|hevc|aac|web[- ]?dl|bluray|hdrip|webrip)\\b").replace(s, "")
        s = Regex("(?i)\\b(1080p|720p|480p|360p|2160p|4k|fhd|x264|x265|hevc)\\b").replace(s, "")
        s = s.replace('.', ' ').replace('_', ' ')
        // أقواس فارغة متبقية بعد حذف الجودة: "beIN ()" ← "beIN"
        s = Regex("\\(\\s*\\)|\\[\\s*]|\\{\\s*}").replace(s, " ")
        s = SPACES.replace(s, " ")
        return s.trim(' ', '-', '.', '|', '(', ')', '[', ']')
    }
}
