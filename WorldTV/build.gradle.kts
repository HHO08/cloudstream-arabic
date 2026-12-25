import com.android.build.api.dsl.LibraryExtension

version = 3

cloudstream {
    description = "تلفزيون العالم: 11,484 قناة مجانية من 250 دولة + راديو عربي وعالمي (آلاف المحطات) + القرآن الكريم"
    authors = listOf("cloudstream-arabic")
    status = 1
    language = "ar"
    tvTypes = listOf("Live")
    iconUrl = "https://www.google.com/s2/favicons?domain=iptv-org.github.io&sz=%size%"
}

extensions.configure<LibraryExtension> {
    namespace = "com.arcloud.worldtv"
    sourceSets.getByName("main").kotlin.srcDir(rootProject.file("core/src/main/kotlin"))
}
