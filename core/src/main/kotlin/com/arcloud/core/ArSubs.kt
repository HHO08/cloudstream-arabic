package com.arcloud.core

/**
 * الترجمات: كشف اللغة من اسم الملف + تحويل SRT وASS إلى VTT
 * (مشغل CloudStream يعرض VTT بشكل موثوق، وSRT يفشل مع بعض الملفات).
 */
object ArSubs {

    private val LANG_HINTS = listOf(
        "ar" to listOf(".ar.", "arabic", "عربي", "العربية", "_ar_", "-ar-", "ara"),
        "en" to listOf(".en.", "english", "انجليزي", "إنجليزي", "eng"),
        "fr" to listOf(".fr.", "french", "فرنسي", "fre"),
        "tr" to listOf(".tr.", "turkish", "تركي", "tur")
    )

    /** يُرجع رمز اللغة ISO-639 إن عُرفت، وإلا "und". */
    fun langOf(fileName: String?): String {
        if (fileName.isNullOrBlank()) return "und"
        val n = fileName.lowercase()
        for ((code, hints) in LANG_HINTS) {
            if (hints.any { n.contains(it) }) return code
        }
        return "und"
    }

    fun isSubtitleFile(name: String?): Boolean {
        val n = name?.lowercase() ?: return false
        return n.endsWith(".srt") || n.endsWith(".vtt") || n.endsWith(".ass") || n.endsWith(".ssa")
    }

    /** SRT → WebVTT. آمن على المدخلات غير المتوقعة. */
    fun srtToVtt(srt: String): String {
        if (srt.isBlank()) return "WEBVTT\n\n"
        val body = srt.replace("\r\n", "\n").replace("\r", "\n")
            .lines()
            .filterNot { it.trim().matches(Regex("^\\d+$")) } // أرقام التسلسل
            .joinToString("\n")
            .replace(Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})"), "$1.$2")
        return if (body.startsWith("WEBVTT")) body else "WEBVTT\n\n$body"
    }

    /** ASS/SSA → VTT (نأخذ النصوص فقط ونحذف التنسيق). */
    fun assToVtt(ass: String): String {
        val sb = StringBuilder("WEBVTT\n\n")
        var inEvents = false
        ass.replace("\r\n", "\n").lines().forEach { line ->
            val t = line.trim()
            when {
                t.startsWith("[Events") -> inEvents = true
                t.startsWith("[") -> inEvents = false
                inEvents && t.startsWith("Dialogue:") -> {
                    val parts = t.removePrefix("Dialogue:").split(',')
                    if (parts.size >= 10) {
                        val start = assTime(parts[1])
                        val end = assTime(parts[2])
                        val text = parts.drop(9).joinToString(",")
                            .replace(Regex("\\{[^}]*}"), "")
                            .trim()
                        if (text.isNotEmpty()) sb.append("$start --> $end\n$text\n\n")
                    }
                }
            }
        }
        return sb.toString()
    }

    private fun assTime(raw: String): String {
        val t = raw.trim().replace(',', '.')
        val parts = t.split(':')
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val s = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0
        return String.format("%02d:%02d:%06.3f", h, m, s)
    }

    /** تسمية عربية للترجمة داخل التطبيق. */
    fun label(code: String): String = when (code) {
        "ar" -> "العربية"
        "en" -> "English"
        "fr" -> "Français"
        "tr" -> "Türkçe"
        else -> code
    }
}
