package net.ramadas.caldash.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import net.ramadas.caldash.ui.theme.Caldash
import java.time.Instant
import java.time.LocalDate

/** Date-first variant of the clock, with the same two-line footprint as [ClockBlock]. */
@Composable
fun DateFirstClock(now: Instant, modifier: Modifier = Modifier) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val today = LocalDate.now()
    Column(modifier) {
        Text(f.format(f.dayMonth, today), style = MaterialTheme.typography.displayMedium, color = c.textPrimary, fontWeight = FontWeight.ExtraBold)
        Text(
            listOfNotNull(f.format(f.weekdayLong, today), listOfNotNull(f.clock(now), f.amPm(now)).joinToString(" ")).joinToString("  ·  "),
            style = MaterialTheme.typography.titleMedium, color = c.accent, fontWeight = FontWeight.Bold,
        )
    }
}
