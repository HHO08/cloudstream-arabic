import com.android.build.api.dsl.LibraryExtension

version = 2

cloudstream {
    description = "محتوى حرّ وقانوني: بودكاست عربي بحلقاته، كتب صوتية (LibriVox)، القرآن الكريم (246 قارئاً)، فيديوهات ويكيميديا، وأرشيف ناسا"
    authors = listOf("cloudstream-arabic")
    status = 1
    language = "ar"
    tvTypes = listOf("Podcast", "AudioBook", "Audio", "Documentary", "Movie")
    iconUrl = "https://www.google.com/s2/favicons?domain=librivox.org&sz=%size%"
}

extensions.configure<LibraryExtension> {
    namespace = "com.arcloud.open"
    sourceSets.getByName("main").kotlin.srcDir(rootProject.file("core/src/main/kotlin"))
}
