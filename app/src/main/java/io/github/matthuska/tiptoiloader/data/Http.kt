package io.github.matthuska.tiptoiloader.data

import io.github.matthuska.tiptoiloader.core.USER_AGENT
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** One shared HTTP client. All calls are blocking: call them from a background dispatcher. */
object Http {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun get(url: String): Response =
        client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute()

    /** The size of the file at [url], from a HEAD request. */
    fun contentLength(url: String): Long =
        client.newCall(Request.Builder().url(url).head().header("User-Agent", USER_AGENT).build()).execute().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.header("Content-Length")?.toLongOrNull() ?: throw IOException("No size reported")
        }
}
