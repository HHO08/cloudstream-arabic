package com.arcloud.core

/**
 * محلّل ملفات M3U/M3U8 للقنوات المباشرة، بما فيه خصائص Referer وUser-Agent
 * التي بدونها تفشل غالبية بثوث القنوات العربية (تعمل في المتصفح ولا تعمل في التطبيق).
 */
object ArLive {

    data class Channel(
        val name: String,
        val url: String,
        val logo: String? = null,
        val group: String = "عام",
        val tvgId: String? = null,
        val userAgent: String? = null,
        val referrer: String? = null,
        val quality: Int = 0
    )

    private val ATTR = Regex("([a-zA-Z0-9\\-]+)=\"([^\"]*)\"")

    fun parseM3u(content: String): List<Channel> {
        if (content.isBlank()) return emptyList()
        val lines = content.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val out = ArrayList<Channel>(lines.size / 3)
        var pending: Map<String, String>? = null
        var title: String? = null
        var ua: String? = null
        var ref: String? = null

        for (raw in lines) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF") -> {
                    pending = ATTR.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                    title = line.substringAfterLast(',', "").trim().ifBlank { null }
                    ua = null
                    ref = null
                }

                line.startsWith("#EXTVLCOPT:http-user-agent=") -> ua = line.substringAfter('=').trim()
                line.startsWith("#EXTVLCOPT:http-referrer=") -> ref = line.substringAfter('=').trim()
                line.startsWith("#EXTVLCOPT:http-referer=") -> ref = line.substringAfter('=').trim()

                line.startsWith("#") || line.isBlank() -> Unit

                else -> {
                    val attrs = pending
                    if (isPlayable(attrs, title)) {
                        val name = ArText.cleanTitle(title!!)
                        out.add(
                            Channel(
                                name = name,
                                url = line,
                                logo = attrs?.get("tvg-logo")?.takeIf { it.isNotBlank() },
                                group = attrs?.get("group-title")?.takeIf { it.isNotBlank() } ?: "عام",
                                tvgId = attrs?.get("tvg-id"),
                                userAgent = ua ?: attrs?.get("http-user-agent"),
                                referrer = ref ?: attrs?.get("http-referrer"),
                                quality = ArQuality.parse(title)
                            )
                        )
                    }
                    pending = null
                    title = null
                    ua = null
                    ref = null
                }
            }
        }
        return out
    }

    private fun isPlayable(attrs: Map<String, String>?, title: String?) = attrs != null && !title.isNullOrBlank()

    /**
     * إزالة التكرار: نفس القناة بعدة روابط → نبقي الأفضل جودة.
     * المفتاح يتجاهل لاحقة الجودة "(576p)" لأن القناة نفسها تظهر بجودات مختلفة.
     */
    fun dedupe(channels: List<Channel>): List<Channel> =
        channels.groupBy { dedupeKey(it.name) }
            .map { (_, list) ->
                list.maxWithOrNull(
                    compareBy<Channel> { it.quality }
                        .thenByDescending { it.url.length }
                ) ?: list.first()
            }
            .sortedBy { ArText.normalize(it.name) }

    private val QUALITY_SUFFIX = Regex("\\(\\s*\\d{3,4}\\s*p\\s*\\)", RegexOption.IGNORE_CASE)
    private val QUALITY_TOKEN = Regex("(?i)\\b(4k|fhd|uhd|hd|sd|hq)\\b")

    private fun dedupeKey(name: String): String =
        ArText.normalize(QUALITY_SUFFIX.replace(name, " "))
            .let { QUALITY_TOKEN.replace(it, " ") }
            .replace(" ", "")

    /** تجميع حسب group-title لبناء أقسام الصفحة الرئيسية. */
    fun groupByCategory(channels: List<Channel>, limitPerGroup: Int = 40): Map<String, List<Channel>> =
        channels.groupBy { it.group }
            .mapValues { (_, v) -> ArQuality.sortDesc(v, { it.quality }).take(limitPerGroup) }
}
