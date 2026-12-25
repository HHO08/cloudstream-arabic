package com.arcloud.core

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink

/**
 * بناء روابط التشغيل — يغلّف [newExtractorLink] الرسمي (الطريقة غير المهجورة):
 *  - يستنتج النوع تلقائياً من الرابط (M3U8 / DASH / ملف مباشر)
 *  - يمرّر Referer وUser-Agent ومعدل/ارتفاع الجودة
 *  - مكان واحد للتعديل لو تغيّر API المكتبة مستقبلاً
 */
suspend fun arLink(
    source: String,
    name: String,
    url: String,
    referer: String = "",
    quality: Int = 0,
    headers: Map<String, String> = emptyMap()
): ExtractorLink = newExtractorLink(
    source = source,
    name = name,
    url = url,
    type = when {
        url.contains(".m3u8", true) -> ExtractorLinkType.M3U8
        url.contains(".mpd", true) -> ExtractorLinkType.DASH
        else -> ExtractorLinkType.VIDEO
    }
) {
    this.referer = referer
    this.quality = quality
    this.headers = headers
}

/** ترجمة جاهزة بالترتيب الصحيح: (اللغة، الرابط). */
suspend fun arSubtitle(lang: String, url: String): SubtitleFile = newSubtitleFile(lang, url)
