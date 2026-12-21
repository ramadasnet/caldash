package net.ramadas.caldash.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.async
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import java.io.File
import java.time.Duration
import java.time.Instant
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.ramadas.caldash.BuildConfig
import net.ramadas.caldash.data.Weather
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

class WeatherRepository(private val context: Context, private val http: OkHttpClient) {
    companion object {
        const val FORECAST_DAYS = 6
    }


    /** Sample weather of the debug demo mode, returned instead of asking the weather service. */
    @Volatile private var demo: Weather? = null

    fun startDemo(weather: Weather) {
        demo = weather
    }

    fun hasLocationPermission(): Boolean = demo != null ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isConfigured(): Boolean = demo != null || listOf(BuildConfig.WEATHER_URL, BuildConfig.WEATHER_CLIENT_ID, BuildConfig.WEATHER_KEY).none { it.isBlank() }

    private val cacheFile = File(context.cacheDir, "weather.json")
    private val userAgent = "Ramadas.net / Caldash ${BuildConfig.VERSION_NAME}"

    /** The last weather saved on disk, if it is recent enough to show (see [WeatherSchedule.MAX_AGE]). */
    suspend fun cached(now: Instant = Instant.now()): Weather? = withContext(Dispatchers.IO) {
        demo?.let { return@withContext it }
        runCatching {
            if (!cacheFile.exists()) return@runCatching null
            val o = Json.parseToJsonElement(cacheFile.readText()).jsonObject
            val fetchedAt = Instant.parse(o["fetchedAt"]!!.jsonPrimitive.content)
            if (Duration.between(fetchedAt, now) > WeatherSchedule.MAX_AGE) return@runCatching null
            WeatherParser.parse(o["now"].toString(), o["forecast"].toString(), fetchedAt)
        }.getOrNull()
    }

    /**
     * Fetches the current weather and the forecast from the multiweather service, in parallel.
     * Requests are signed with the client token, which is never sent.
     */
    suspend fun fetch(): Weather {
        demo?.let { return it }
        if (!isConfigured()) throw IOException("Weather service not configured")
        val location = location() ?: throw IOException("Location unavailable")
        // Two decimals (~1 km) is plenty for a forecast, limits shared precision and improves server cache hits.
        val lat = String.format(Locale.US, "%.2f", location.latitude)
        val lon = String.format(Locale.US, "%.2f", location.longitude)
        val base = BuildConfig.WEATHER_URL.toHttpUrl()
        fun url(endpoint: String, days: Int? = null) = base.newBuilder().addPathSegment(endpoint)
            .addQueryParameter("lat", lat).addQueryParameter("lon", lon)
            .apply { if (days != null) addQueryParameter("days", days.toString()) }
            .build()
        return withContext(Dispatchers.IO) {
            val now = async { get(url("now")) }
            // Today plus the next 5 days.
            val forecast = async { get(url("forecast", FORECAST_DAYS)) }
            val nowBody = now.await()
            val forecastBody = forecast.await()
            val fetchedAt = Instant.now()
            val weather = WeatherParser.parse(nowBody, forecastBody, fetchedAt)
            runCatching { cacheFile.writeText("""{"fetchedAt":"$fetchedAt","now":$nowBody,"forecast":$forecastBody}""") }
            weather
        }
    }

    @Volatile
    private var clockOffsetSeconds = 0L

    private fun get(url: HttpUrl): String {
        repeat(2) { attempt ->
            val timestamp = Instant.now().epochSecond + clockOffsetSeconds
            val target = WeatherSigner.pathAndQuery(url)
            val request = Request.Builder().url(url)
                .header("X-Client-Id", BuildConfig.WEATHER_CLIENT_ID)
                .header("X-Timestamp", timestamp.toString())
                .header("X-Signature", WeatherSigner.sign(BuildConfig.WEATHER_KEY, timestamp, "GET", target))
                .header("User-Agent", userAgent)
                .build()
            http.newCall(request).execute().use { r ->
                if (r.isSuccessful) return r.body.string()
                val serverEpoch = r.headers.getDate("Date")?.time?.div(1000)
                if (r.code == 401 && attempt == 0 && serverEpoch != null) {
                    val offset = serverEpoch - Instant.now().epochSecond
                    // Compare with the correction in use, so a stale one is replaced once the device clock is fixed.
                    if (kotlin.math.abs(offset - clockOffsetSeconds) > 30) {
                        clockOffsetSeconds = offset
                        return@repeat
                    }
                }
                throw IOException("Weather request failed: ${r.code} ${url.encodedPath}")
            }
        }
        throw IOException("Weather request failed after clock correction ${url.encodedPath}")
    }

    @SuppressLint("MissingPermission")
    private suspend fun location(): Location? {
        if (!hasLocationPermission()) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) || it == LocationManager.PASSIVE_PROVIDER }
        val lastKnown = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val fresh = lastKnown != null && System.currentTimeMillis() - lastKnown.time < 6 * 3600_000L
        if (fresh) return lastKnown
        val provider = providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER } ?: return lastKnown
        val current = withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine { cont ->
                val signal = android.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc -> cont.resume(loc) }
                }.onFailure { cont.resume(null) }
            }
        }
        return current ?: lastKnown
    }
}
