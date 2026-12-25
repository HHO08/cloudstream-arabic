@file:Suppress("UNUSED_PARAMETER", "unused")

package com.lagradost.cloudstream3.utils

enum class ExtractorLinkType { VIDEO, M3U8, DASH, TORRENT }

open class ExtractorLink(
    val source: String,
    val name: String,
    val url: String,
    var referer: String = "",
    var quality: Int = 0,
    var headers: Map<String, String> = emptyMap(),
    var type: ExtractorLinkType? = null
)

suspend fun newExtractorLink(
    source: String,
    name: String,
    url: String,
    type: ExtractorLinkType? = null,
    init: suspend ExtractorLink.() -> Unit = {}
): ExtractorLink = ExtractorLink(source, name, url, type = type).apply { init() }
