import com.android.build.api.dsl.LibraryExtension

version = 5

cloudstream {
    description = "سينما الأرشيف + ملكية عامة: أفلام عربية كلاسيكية، كرتون كلاسيكي، أرشيف Prelinger، مع ترجمات عربية تلقائية"
    authors = listOf("cloudstream-arabic")
    status = 1
    language = "ar"
    tvTypes = listOf("Movie")
    iconUrl = "https://www.google.com/s2/favicons?domain=archive.org&sz=%size%"
}

extensions.configure<LibraryExtension> {
    namespace = "com.arcloud.cinema"
    sourceSets.getByName("main").kotlin.srcDir(rootProject.file("core/src/main/kotlin"))
}
