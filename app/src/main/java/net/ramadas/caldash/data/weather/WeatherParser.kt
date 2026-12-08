package net.ramadas.caldash.data.weather

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.WeatherCondition
import java.time.Instant
import java.time.LocalDate

/**
 * Parses the weather service response. Accepts the Caldash schema
 * (`current{temperature,code|condition,isDay}`, `daily[{date,min,max,code|condition,precipitationChance}]`)
 * and the Open-Meteo forecast schema. Temperatures are expected in Celsius.
 */
object WeatherParser {

    fun parse(body: String, now: Instant = Instant.now()): Weather {
        val root = Json.parseToJsonElement(body).jsonObject
        val current = root["current"] as? JsonObject ?: error("Missing 'current'")
        val temperature = current.num("temperature", "temperature_2m", "temp") ?: error("Missing current temperature")
        val condition = conditionOf(current)
        val isDay = current.bool("isDay", "is_day") ?: true

        val daily = when (val d = root["daily"]) {
            is JsonArray -> d.mapNotNull { (it as? JsonObject)?.toDaily() }
            is JsonObject -> openMeteoDaily(d)
            else -> emptyList()
        }
        return Weather(temperature, condition, isDay, daily.sortedBy { it.date }, now)
    }

    private fun JsonObject.toDaily(): DailyForecast? {
        val date = str("date", "time")?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return null
        return DailyForecast(
            date = date,
            min = num("min", "temperature_2m_min", "tempMin") ?: return null,
            max = num("max", "temperature_2m_max", "tempMax") ?: return null,
            condition = conditionOf(this),
            precipitationChance = num("precipitationChance", "precipitation_probability_max", "pop")?.toInt(),
        )
    }

    private fun openMeteoDaily(d: JsonObject): List<DailyForecast> {
        val dates = (d["time"] as? JsonArray) ?: return emptyList()
        fun arr(name: String) = d[name] as? JsonArray
        val max = arr("temperature_2m_max"); val min = arr("temperature_2m_min")
        val codes = arr("weather_code") ?: arr("weathercode"); val pop = arr("precipitation_probability_max")
        return dates.indices.mapNotNull { i ->
            val date = (dates[i] as? JsonPrimitive)?.content?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
            DailyForecast(
                date = date,
                min = (min?.getOrNull(i) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null,
                max = (max?.getOrNull(i) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null,
                condition = fromWmo((codes?.getOrNull(i) as? JsonPrimitive)?.intOrNull ?: 0),
                precipitationChance = (pop?.getOrNull(i) as? JsonPrimitive)?.intOrNull,
            )
        }
    }

    private fun conditionOf(o: JsonObject): WeatherCondition {
        o.num("code", "weather_code", "weathercode")?.let { return fromWmo(it.toInt()) }
        val name = o.str("condition", "icon")?.lowercase()?.replace('-', '_') ?: return WeatherCondition.CLEAR
        return when {
            "thunder" in name || "storm" in name -> WeatherCondition.THUNDER
            "snow" in name || "sleet" in name -> WeatherCondition.SNOW
            "drizzle" in name -> WeatherCondition.DRIZZLE
            "rain" in name || "shower" in name -> WeatherCondition.RAIN
            "fog" in name || "mist" in name || "haze" in name -> WeatherCondition.FOG
            "partly" in name || "few" in name || "scattered" in name -> WeatherCondition.PARTLY_CLOUDY
            "cloud" in name || "overcast" in name -> WeatherCondition.CLOUDY
            else -> WeatherCondition.CLEAR
        }
    }

    /** WMO weather interpretation codes. */
    fun fromWmo(code: Int): WeatherCondition = when (code) {
        0 -> WeatherCondition.CLEAR
        1, 2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOG
        in 51..57 -> WeatherCondition.DRIZZLE
        in 61..67, in 80..82 -> WeatherCondition.RAIN
        in 71..77, 85, 86 -> WeatherCondition.SNOW
        in 95..99 -> WeatherCondition.THUNDER
        else -> WeatherCondition.CLOUDY
    }

    private fun JsonObject.prim(vararg names: String): JsonPrimitive? =
        names.firstNotNullOfOrNull { this[it] as? JsonPrimitive }

    private fun JsonObject.num(vararg names: String) = names.firstNotNullOfOrNull { (this[it] as? JsonPrimitive)?.doubleOrNull }
    private fun JsonObject.str(vararg names: String) = prim(*names)?.content
    private fun JsonObject.bool(vararg names: String): Boolean? = prim(*names)?.let { it.booleanOrNull ?: it.intOrNull?.let { n -> n != 0 } }

    @Suppress("unused")
    private fun JsonElement.asObject() = this as? JsonObject
}
