package com.vickvam.lumibox

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Said with every request: the servers of Wikimedia and the Internet Archive ask who is calling. */
const val AGENT = "LumiBox/${BuildConfig.VERSION_NAME} (https://github.com/vickvam/LumiSuite)"

/** For the video, the pictures and the downloads */
val http: OkHttpClient by lazy {
    OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor { c -> c.proceed(c.request().let { r -> if (r.header("User-Agent") == null) r.newBuilder().header("User-Agent", AGENT).build() else r }) }.build()
}

/** An address opened with a time limit. Close it with `disconnect()`. */
fun open(url: String, timeoutMs: Int = 15_000, headers: Map<String, String> = emptyMap()): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = timeoutMs; readTimeout = timeoutMs; setRequestProperty("User-Agent", AGENT); headers.forEach(::setRequestProperty) }

fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

/** Why it didn't work, in a sentence for the one who watches. */
fun whyNot(e: Throwable?): String = when {
    !Store.online -> "Tidak ada internet. Yang sudah diunduh tetap bisa ditonton."
    e is java.net.SocketTimeoutException -> "Terlalu lama tidak ada jawaban. Coba lagi."
    e is java.net.UnknownHostException || e is java.net.ConnectException || e is javax.net.ssl.SSLException || e is java.net.SocketException -> "Tidak bisa terhubung. Periksa internet Anda."
    e is IOException && !e.message.isNullOrBlank() && ' ' in e.message!! -> e.message!!
    else -> "Ada yang tidak beres. Coba lagi."
}
