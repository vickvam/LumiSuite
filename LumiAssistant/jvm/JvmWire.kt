package lumi.assistant.inti

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** For Windows and for the cloud machine */
object JvmWire : Wire {
    private val client: HttpClient by lazy { HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(20)).proxy(java.net.ProxySelector.getDefault()).build() }
    override fun send(r: Req): Res {
        val b = HttpRequest.newBuilder(try { URI(r.url) } catch (e: Exception) { throw Trouble("Alamat tidak dikenali") }).timeout(Duration.ofMillis(r.timeoutMs.toLong()))
        r.headers.forEach { (k, v) -> if (k.lowercase() !in setOf("host", "content-length", "connection")) b.setHeader(k, v.filter { it >= ' ' }) }
        b.method(r.method, if (r.body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofByteArray(r.body))
        val a = client.send(b.build(), HttpResponse.BodyHandlers.ofInputStream())
        return Res(a.statusCode(), a.headers().map().entries.associate { it.key.lowercase() to it.value.joinToString(", ") }, a.body())
    }
}
