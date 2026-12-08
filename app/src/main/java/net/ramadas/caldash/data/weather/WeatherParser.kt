package net.ramadas.caldash.data.weather

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.WeatherCondition
import java.time.Instant
import java.time.LocalDate

/**
 * Parses the responses of the multiweather service (`GET /now` and `GET /forecast`).
 * All values are metric; optional values may be null. See the multiweather README for the schema.
 */
object WeatherParser {

    fun parse(nowBody: String, forecastBody: String, fetchedAt: Instant = Instant.now()): Weather {
        val now = Json.parseToJsonElement(nowBody).jsonObject
        val temperature = now.num("temperature") ?: error("Missing current temperature")
        val days = (Json.parseToJsonElement(forecastBody).jsonObject["days"] as? JsonArray).orEmpty()
        return Weather(
            temperature = temperature,
            condition = conditionOf(now),
            isDay = now.bool("isDay") ?: true,
            daily = days.mapNotNull { (it as? JsonObject)?.toDaily() }.sortedBy { it.date },
            fetchedAt = fetchedAt,
        )
    }

    private fun JsonObject.toDaily(): DailyForecast? {
        val date = str("date")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return null
        return DailyForecast(
            date = date,
            min = num("temperatureMin") ?: return null,
            max = num("temperatureMax") ?: return null,
            condition = conditionOf(this),
            precipitationChance = num("precipitationProbability")?.toInt(),
        )
    }

    /**
     * Maps the multiweather `condition` onto Caldash's icon set. "windy" says nothing about the sky,
     * so the cloud cover decides; unknown values fall back to the cloud cover too.
     */
    fun conditionOf(o: JsonObject): WeatherCondition = when (o.str("condition")) {
        "clear" -> WeatherCondition.CLEAR
        "mostly-clear", "partly-cloudy" -> WeatherCondition.PARTLY_CLOUDY
        "cloudy" -> WeatherCondition.CLOUDY
        "fog" -> WeatherCondition.FOG
        "drizzle" -> WeatherCondition.DRIZZLE
        "rain", "heavy-rain" -> WeatherCondition.RAIN
        "sleet", "snow", "heavy-snow" -> WeatherCondition.SNOW
        "thunderstorm" -> WeatherCondition.THUNDER
        else -> when (val cover = o.num("cloudCover")) {
            null -> WeatherCondition.CLOUDY
            in 0.0..<30.0 -> WeatherCondition.CLEAR
            in 30.0..<70.0 -> WeatherCondition.PARTLY_CLOUDY
            else -> WeatherCondition.CLOUDY
        }
    }

    private fun JsonObject.num(name: String) = (this[name] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.str(name: String) = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.bool(name: String) = (this[name] as? JsonPrimitive)?.booleanOrNull
}
