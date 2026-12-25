package com.arcloud.cinema

/**
 * ملكية عامة — أفلام ورسوم متحركة منتهية الحقوق أو مرخّصة للنشر الحر.
 * كل الأقسام هنا مختارة لتكون نظيفة الحقوق (لا محتوى محمياً)، وهي الأكثر استقراراً
 * لأن الملفات مستضافة رسمياً على archive.org ولا تحتاج سكرابينغ.
 *
 * الأرقام مقيسة لحظة البناء:
 *   classic_cartoons   81 عنواناً
 *   prelinger       10,605 عنواناً (أرشيف أفلام تعليمية/إعلانية/وثائقية)
 *   opensource_movies  ملايين (محتوى حرّ رفعه أصحابه)
 */
class PublicDomain : ArchiveArabic() {
    override var name = "ملكية عامة"
    override var lang = "ar"

    override val sections: LinkedHashMap<String, String> = linkedMapOf(
        "كرتون كلاسيكي (81)" to "collection:(classic_cartoons) AND mediatype:(movies)",
        "أرشيف Prelinger (10,605)" to "collection:(prelinger) AND mediatype:(movies)",
        "أفلام مفتوحة المصدر" to "collection:(opensource_movies) AND mediatype:(movies) AND format:(MPEG4)",
        "رسوم متحركة قصيرة" to "(collection:(opensource_movies) OR collection:(classic_cartoons)) AND subject:(animation) AND mediatype:(movies)",
        "خيال علمي كلاسيكي" to "collection:(scifi) AND mediatype:(movies)"
    )
}
