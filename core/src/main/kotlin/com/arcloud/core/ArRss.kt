package com.arcloud.core

/**
 * محلّل RSS/Atom خفيف بلا اعتمادات خارجية — يُستعمل لقوائم البودكاست.
 * يستخرج: العنوان، رابط الصوت (enclosure)، الصورة، الوصف، والمدة.
 */
object ArRss {

    data class Item(
        val title: String,
        val enclosure: String?,
        val pubDate: String?,
        val durationSeconds: Int?,
        val description: String?
    )

    data class Feed(
        val title: String?,
        val description: String?,
        val image: String?,
        val items: List<Item>
    )

    private val ITEM = Regex("<item[^>]*>(.*?)</item>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val ENTRY = Regex("<entry[^>]*>(.*?)</entry>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG_TITLE = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG_DESC = Regex("<(?:description|summary|content)[^>]*>(.*?)</(?:description|summary|content)>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val ENCLOSURE = Regex("<enclosure[^>]*url=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val ITUNES_DURATION = Regex("<itunes:duration>([^<]+)</itunes:duration>", RegexOption.IGNORE_CASE)
    private val PUBDATE = Regex("<pubDate>([^<]+)</pubDate>", RegexOption.IGNORE_CASE)
    private val IMAGE_HREF = Regex("<itunes:image[^>]*href=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
    private val IMAGE_URL = Regex("<url>([^<]+)</url>", RegexOption.IGNORE_CASE)

    fun parse(xml: String): Feed {
        if (xml.isBlank()) return Feed(null, null, null, emptyList())
        val head = xml.substringBefore("<item", xml)
        val feedTitle = clean(TAG_TITLE.find(head)?.groupValues?.getOrNull(1))
        val feedDesc = clean(TAG_DESC.find(head)?.groupValues?.getOrNull(1))
        val image = IMAGE_HREF.find(head)?.groupValues?.getOrNull(1)
            ?: IMAGE_URL.find(head)?.groupValues?.getOrNull(1)

        val blocks = ITEM.findAll(xml).map { it.groupValues[1] }.toList()
            .ifEmpty { ENTRY.findAll(xml).map { it.groupValues[1] }.toList() }

        val items = blocks.mapNotNull { block ->
            val title = clean(TAG_TITLE.find(block)?.groupValues?.getOrNull(1)) ?: return@mapNotNull null
            Item(
                title = title,
                enclosure = ENCLOSURE.find(block)?.groupValues?.getOrNull(1),
                pubDate = PUBDATE.find(block)?.groupValues?.getOrNull(1)?.trim(),
                durationSeconds = parseDuration(ITUNES_DURATION.find(block)?.groupValues?.getOrNull(1)),
                description = clean(TAG_DESC.find(block)?.groupValues?.getOrNull(1))
            )
        }
        return Feed(feedTitle, feedDesc, image, items)
    }

    /** "12:34" أو "1:02:03" أو "560" → ثوانٍ. */
    fun parseDuration(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(':').mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }

    private fun clean(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var s = raw.trim()
        s = s.removePrefix("<![CDATA[").removeSuffix("]]>")
        s = s.replace(Regex("<[^>]+>"), " ")
        s = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")
        s = Regex("\\s+").replace(s, " ").trim()
        return s.ifBlank { null }
    }
}
