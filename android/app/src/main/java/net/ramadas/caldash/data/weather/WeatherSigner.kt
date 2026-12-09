package net.ramadas.caldash.data.weather

import okhttp3.HttpUrl
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.text.Charsets.UTF_8

/** multiweather request signing: HMAC-SHA256 of the timestamp, method and URL, keyed with the client token, which is never sent. */
object WeatherSigner {
    /** The request target as OkHttp sends it: encoded path plus "?query" when present. */
    fun pathAndQuery(url: HttpUrl): String = url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")

    /** Lowercase hex HMAC-SHA256 of "$timestamp\n$method\n$pathAndQuery". */
    fun sign(token: String, timestamp: Long, method: String, pathAndQuery: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(token.toByteArray(UTF_8), "HmacSHA256"))
        val message = "$timestamp\n${method.uppercase()}\n$pathAndQuery"
        return mac.doFinal(message.toByteArray(UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
