package net.ramadas.caldash.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.data.Weather
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.theme.Caldash
import java.time.Instant
import java.time.LocalDate

/** Date-first variant of the clock, with the same two-line footprint as [ClockBlock]. */
@Composable
fun DateFirstClock(now: Instant, modifier: Modifier = Modifier, weather: Weather? = null, unit: TemperatureUnit = TemperatureUnit.CELSIUS) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val today = LocalDate.now()
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                f.format(f.dayMonth, today),
                style = MaterialTheme.typography.displayMedium,
                color = c.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (weather != null) {
                Spacer(Modifier.width(16.dp))
                CurrentWeather(weather, unit, iconSize = 40.dp, style = MaterialTheme.typography.headlineSmall)
            }
        }
        Text(
            listOfNotNull(f.format(f.weekdayLong, today), listOfNotNull(f.clock(now), f.amPm(now)).joinToString(" ")).joinToString("  ·  "),
            style = MaterialTheme.typography.titleMedium, color = c.accent, fontWeight = FontWeight.Bold,
        )
    }
}
