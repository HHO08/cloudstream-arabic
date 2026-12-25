import com.android.build.api.dsl.LibraryExtension

version = 8

cloudstream {
    description = "بث مباشر عربي: 480+ قناة مصنّفة + إخبارية عالمية بالعربية، مع دعم Referer وUser-Agent"
    authors = listOf("cloudstream-arabic")
    status = 1
    language = "ar"
    tvTypes = listOf("Live")
    iconUrl = "https://www.google.com/s2/favicons?domain=iptv-org.github.io&sz=%size%"
}

extensions.configure<LibraryExtension> {
    namespace = "com.arcloud.live"
    // المحرّك المشترك يُترجم داخل كل إضافة (لا اعتماد وقت التشغيل)
    sourceSets.getByName("main").kotlin.srcDir(rootProject.file("core/src/main/kotlin"))
}
