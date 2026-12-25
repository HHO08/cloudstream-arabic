// بديل NiceHttp: تنفيذ HTTP حقيقي عبر HttpURLConnection حتى يلمس الاختبار الشبكة فعلاً.
@file:Suppress("UNUSED_PARAMETER", "unused")

package com.lagradost.nicehttp

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

class NiceResponse(val code: Int, val text: String) {
    inline fun <reified T : Any> parsedSafe(): T? = null
}

open class Requests {
    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        referer: String? = null,
        params: Map<String, String> = emptyMap(),
        cookies: Map<String, String> = emptyMap(),
        allowRedirects: Boolean = true,
        cacheTime: Int = 0,
        timeout: Long = 30_000L
    ): NiceResponse = fetch(url, headers, referer, timeout)

    suspend fun post(
        url: String,
        headers: Map<String, String> = emptyMap(),
        data: Map<String, String> = emptyMap(),
        timeout: Long = 30_000L
    ): NiceResponse = fetch(url, headers, null, timeout)

    private fun fetch(url: String, headers: Map<String, String>, referer: String?, timeout: Long): NiceResponse {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeout.toInt().coerceAtLeast(1000)
            readTimeout = timeout.toInt().coerceAtLeast(1000)
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept-Encoding", "gzip")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (referer != null && referer.isNotBlank()) setRequestProperty("Referer", referer)
        }

        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val raw = stream?.use { input ->
            val buf = ByteArrayOutputStream()
            val wrapped = if (conn.contentEncoding?.contains("gzip") == true) GZIPInputStream(input) else input
            wrapped.copyTo(buf)
            buf.toByteArray()
        } ?: ByteArray(0)
        return NiceResponse(code, String(raw, Charsets.UTF_8))
    }
}

object app : Requests()

/** العنوان الذي يستورده المحرّك فعلياً: com.lagradost.cloudstream3.app */
