rootProject.name = "cloudstream-arabic"

// إضافة مزوّد جديد = إنشاء مجلد فيه build.gradle.kts فقط. لا حاجة لتعديل هذا الملف.
val disabled = listOf<String>()

fun File.eachDir(block: (File) -> Unit) {
    listFiles()?.filter { it.isDirectory }?.forEach(block)
}

File(rootDir, ".").eachDir { dir ->
    if (dir.name !in disabled && File(dir, "build.gradle.kts").exists()) {
        include(dir.name)
    }
}
