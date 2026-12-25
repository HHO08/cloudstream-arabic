package com.arcloud.core

import com.lagradost.cloudstream3.app
import kotlinx.coroutines.delay
import java.util.concurrent.ConcurrentHashMap

/**
 * كاش في الذاكرة مع صلاحية زمنية.
 * كل طلب لملف قنوات حجمه 1MB عند كل تنقل هو سبب البطء في أغلب المستودعات.
 */
object ArCache {
    private class Entry(val value: Any, val expiresAt: Long)

    private val store = ConcurrentHashMap<String, Entry>()

    suspend fun <T : Any> get(key: String, ttlMs: Long, loader: suspend () -> T?): T? {
        val now = System.currentTimeMillis()
        store[key]?.let { e -> if (e.expiresAt > now) @Suppress("UNCHECKED_CAST") return e.value as T }
        val value = loader() ?: return null
        store[key] = Entry(value, now + ttlMs)
        return value
    }

    fun clear() = store.clear()

    fun invalidate(key: String) {
        store.remove(key)
    }
}

/**
 * طبقة HTTP: إعادة محاولة عند الفشل + ترويسات متصفح كاملة.
 * بدون User-Agent متصفح حقيقي، كثير من السيرفرات ترجع 403 للتطبيق و200 للمتصفح.
 */
object ArHttp {

    private val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /** ترويسة تعريفية للمنصات التي ترفض المتصفح المجهول (ويكيميديا، بعض الـ APIs). */
    const val APP_UA = "ArabicCloudstream/1.0 (+https://github.com/HHO08/cloudstream-arabic)"

    fun browserHeaders(referer: String? = null, extra: Map<String, String> = emptyMap()): Map<String, String> {
        val h = mutableMapOf(
            "User-Agent" to DESKTOP_UA,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "ar,fr;q=0.9,en;q=0.8",
            "Sec-Fetch-Mode" to "navigate"
        )
        if (referer != null) h["Referer"] = referer
        h.putAll(extra)
        return h
    }

    suspend fun text(
        url: String,
        referer: String? = null,
        headers: Map<String, String> = emptyMap(),
        retries: Int = 2
    ): String {
        var lastError: Exception? = null
        repeat(retries + 1) { attempt ->
            try {
                val res = app.get(url, headers = browserHeaders(referer, headers), timeout = 25_000L)
                if (res.code in 200..299) return res.text
                lastError = IllegalStateException("HTTP ${res.code} لـ $url")
                // 429/503 = حجب مؤقت: ننتظر أطول قبل المحاولة التالية
                if (res.code == 429 || res.code == 503) delay(2_500L * (attempt + 1))
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < retries) delay(700L * (attempt + 1))
        }
        throw lastError ?: IllegalStateException("فشل الطلب: $url")
    }

    /** جلب JSON وتحويله إلى كائن — reified كما تتطلب NiceHttp. */
    suspend inline fun <reified T : Any> json(
        url: String,
        headers: Map<String, String> = emptyMap(),
        retries: Int = 2
    ): T? {
        var lastError: Exception? = null
        var result: T? = null
        repeat(retries + 1) { attempt ->
            try {
                val res = app.get(url, headers = browserHeaders(null, headers), timeout = 30_000L)
                if (res.code in 200..299) {
                    result = res.parsedSafe<T>()
                    return result
                }
                lastError = IllegalStateException("HTTP ${res.code} لـ $url")
            } catch (e: Exception) {
                lastError = e
            }
            if (attempt < retries) delay(600L * (attempt + 1))
        }
        lastError?.let { throw it }
        return result
    }
}
