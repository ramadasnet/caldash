package net.ramadas.caldash.data.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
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

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isConfigured(): Boolean = BuildConfig.WEATHER_KEY.isNotBlank()

    suspend fun fetch(): Weather {
        if (!isConfigured()) throw IOException("Weather key not configured")
        val location = location() ?: throw IOException("Location unavailable")
        val url = BuildConfig.WEATHER_URL.toHttpUrl().newBuilder()
            .addQueryParameter("key", BuildConfig.WEATHER_KEY)
            // Two decimals (~1 km) is plenty for a forecast and limits shared precision.
            .addQueryParameter("lat", String.format(Locale.US, "%.2f", location.latitude))
            .addQueryParameter("lon", String.format(Locale.US, "%.2f", location.longitude))
            .build()
        return withContext(Dispatchers.IO) {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("Weather request failed: ${r.code}")
                WeatherParser.parse(r.body.string())
            }
        }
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
