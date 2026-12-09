package net.ramadas.caldash.ui.components

import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import net.ramadas.caldash.R
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.system.ReminderPlanner
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.dialog
import net.ramadas.caldash.ui.theme.legibleContent
import net.ramadas.caldash.ui.theme.legibleOn
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ceil

@Composable
private fun PopupCard(accent: Color, onClose: () -> Unit, maxWidth: Int = 560, header: @Composable () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = maxWidth.dp).fillMaxWidth().card(radius = 28.dp, elevation = 12.dp, opaque = true)) {
        Box(Modifier.fillMaxWidth().background(accent).padding(start = 28.dp, end = 12.dp, top = 22.dp, bottom = 22.dp)) {
            Box(Modifier.padding(end = 52.dp)) { header() }
            Box(
                Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).background(accent.legibleContent().copy(alpha = 0.18f)).pressable(onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, stringResource(R.string.close), tint = accent.legibleContent()) }
        }
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            body()
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DetailLine(icon: ImageVector, text: String, maxLines: Int = 3) {
    val c = Caldash.colors
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = c.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun EventDetails(event: CalendarEvent, canEdit: Boolean, onEdit: () -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val accent = Color(event.color)
    PopupCard(
        accent, onClose,
        header = {
            Column {
                Text(event.calendarName.uppercase(f.locale), style = MaterialTheme.typography.labelMedium, color = accent.legibleContent().copy(alpha = 0.8f), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(event.title.ifBlank { stringResource(R.string.untitled_event) }, style = MaterialTheme.typography.headlineMedium, color = accent.legibleContent())
            }
        },
    ) {
        DetailLine(Icons.Filled.DateRange, f.eventDetailsTime(event))
        event.location?.let { DetailLine(Icons.Filled.LocationOn, it) }
        event.organizer?.let { DetailLine(Icons.Filled.Person, it, 1) }
        event.description?.let {
            Text(
                it, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.cardMuted).padding(16.dp),
            )
        }
        if (canEdit) {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accent.legibleContent()),
                modifier = Modifier.align(Alignment.End).height(48.dp),
            ) {
                Icon(Icons.Filled.Edit, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.edit_event))
            }
        }
    }
}

@Composable
fun TaskDetails(task: TaskItem, canComplete: Boolean, onToggle: () -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val accent = task.color?.let { Color(it) } ?: c.accent
    PopupCard(
        accent, onClose,
        header = {
            Column {
                Text(task.listTitle.uppercase(f.locale), style = MaterialTheme.typography.labelMedium, color = accent.legibleContent().copy(alpha = 0.8f), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(task.title, style = MaterialTheme.typography.headlineMedium, color = accent.legibleContent())
            }
        },
    ) {
        task.due?.let { DetailLine(Icons.Filled.DateRange, stringResource(R.string.due_date, f.format(f.dayMonthLong, it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TaskCheck(task.completed, accent, enabled = canComplete, onToggle = onToggle, size = 24)
            Spacer(Modifier.width(14.dp))
            Text(stringResource(if (task.completed) R.string.task_completed else R.string.task_open), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
        }
        task.notes?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.cardMuted).padding(16.dp))
        }
        if (canComplete) {
            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accent.legibleContent()),
                modifier = Modifier.align(Alignment.End).height(48.dp),
            ) {
                Icon(Icons.Filled.Check, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (task.completed) R.string.mark_not_done else R.string.mark_done))
            }
        }
    }
}

@Composable
fun DayDetails(date: LocalDate, today: LocalDate, events: List<CalendarEvent>, onEvent: (CalendarEvent) -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    PopupCard(
        c.accent, onClose,
        header = {
            Column {
                Text(f.relativeDay(date, today), style = MaterialTheme.typography.headlineMedium, color = c.accent.legibleContent())
                Text(pluralStringResource(R.plurals.event_count, events.size, events.size), style = MaterialTheme.typography.titleSmall, color = c.accent.legibleContent().copy(alpha = 0.8f))
            }
        },
    ) {
        if (events.isEmpty()) Text(stringResource(R.string.nothing_planned), style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
        events.forEach { e ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(f.eventTime(e, date), style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                EventChip(e, today = today, onClick = { onEvent(e) })
            }
        }
    }
}

/** Large, friendly "starts in N minutes" reminder with a pulsing ring. */
@Composable
fun ReminderPopup(reminder: ReminderPlanner.Reminder, now: Instant, onDismiss: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val e = reminder.event
    val accent = Color(e.color)
    // The raw calendar colour can be unreadable on the dialog (e.g. yellow on white): adjust it for text and the ring.
    val accentText = accent.legibleOn(c.dialog)
    val accentRing = accent.legibleOn(c.dialog, minContrast = 3f)
    val minutes = ceil(Duration.between(now, e.start).seconds / 60.0).toInt().coerceAtLeast(0)
    val pulse = if (Caldash.animate) rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "p",
    ).value else 1f
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth()
            // Soft, blurred drop shadow that lifts the popup off the dimmed dashboard (in every style).
            .dropShadow(RoundedCornerShape(36.dp), Shadow(radius = 48.dp, spread = 2.dp, offset = DpOffset(0.dp, 18.dp), color = Color.Black, alpha = 0.5f))
            .card(radius = 36.dp, elevation = 0.dp, opaque = true).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(150.dp).scale(pulse), contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp).drawBehind {
                drawCircle(accent.copy(alpha = 0.15f))
                drawCircle(accentRing, style = Stroke(width = 8.dp.toPx()), radius = size.minDimension / 2 - 4.dp.toPx())
                val frac = (minutes / reminder.minutesBefore.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
                drawArc(accentRing.copy(alpha = 0.35f), -90f, 360f * (1 - frac), true, topLeft = Offset(16.dp.toPx(), 16.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 32.dp.toPx(), size.height - 32.dp.toPx()))
            })
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (minutes > 0) minutes.toString() else stringResource(R.string.now), style = MaterialTheme.typography.displayMedium, color = c.textPrimary, fontWeight = FontWeight.SemiBold)
                if (minutes > 0) Text(stringResource(R.string.min_short), style = MaterialTheme.typography.titleMedium, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            e.title.ifBlank { stringResource(R.string.untitled_event) },
            style = MaterialTheme.typography.headlineLarge, color = c.textPrimary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (minutes > 0) pluralStringResource(R.plurals.starts_in_minutes_short, minutes, minutes) else stringResource(R.string.starting_now),
            style = MaterialTheme.typography.headlineSmall, color = accentText, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            listOfNotNull(f.time(e.start), e.location, e.calendarName).joinToString("  ·  "),
            style = MaterialTheme.typography.bodyLarge, color = c.textSecondary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onDismiss,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = accent.legibleContent()),
            modifier = Modifier.height(56.dp).widthIn(min = 200.dp),
            shape = RoundedCornerShape(28.dp),
        ) { Text(stringResource(R.string.got_it), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
fun UpgradeDialog(entitlement: Entitlement, price: String?, billingAvailable: Boolean, onBuy: () -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    PopupCard(
        c.accent, onClose,
        header = {
            Column {
                Text(stringResource(R.string.pro_title), style = MaterialTheme.typography.headlineMedium, color = c.accent.legibleContent())
                Text(
                    when {
                        entitlement.purchased -> stringResource(R.string.pro_owned)
                        entitlement.trialActive -> pluralStringResource(R.plurals.trial_days_left, entitlement.trialDaysLeft, entitlement.trialDaysLeft)
                        else -> stringResource(R.string.trial_ended)
                    },
                    style = MaterialTheme.typography.titleSmall, color = c.accent.legibleContent().copy(alpha = 0.85f),
                )
            }
        },
    ) {
        listOf(R.string.pro_feature_calendars, R.string.pro_feature_tasks, R.string.pro_feature_weather).forEach {
            DetailLine(Icons.Filled.Star, stringResource(it))
        }
        if (!entitlement.purchased) {
            Button(
                onClick = onBuy,
                enabled = billingAvailable && price != null,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(28.dp),
            ) { Text(if (price != null) stringResource(R.string.buy_pro_price, price) else stringResource(R.string.buy_pro_unavailable), style = MaterialTheme.typography.titleMedium) }
            Text(stringResource(R.string.pro_one_time), style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** Portrait fallback notice for devices where Android no longer honours the landscape lock. */
@Composable
fun PortraitNotice(onClose: () -> Unit) {
    val c = Caldash.colors
    PopupCard(
        c.accent, onClose, maxWidth = 520,
        header = { Text(stringResource(R.string.portrait_notice_title), style = MaterialTheme.typography.headlineMedium, color = c.accent.legibleContent()) },
    ) {
        Text(stringResource(R.string.portrait_notice_body), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
        Button(
            onClick = onClose,
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accent.legibleContent()),
            modifier = Modifier.align(Alignment.CenterHorizontally).height(52.dp).widthIn(min = 180.dp),
        ) { Text(stringResource(R.string.got_it), style = MaterialTheme.typography.titleMedium) }
    }
}

private data class AppEntry(val label: String, val intent: Intent, val icon: Drawable)

/** Minimal app drawer, so Caldash can be used as the home screen. */
@Composable
fun AppsDrawer(onClose: () -> Unit) {
    val c = Caldash.colors
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { ri: ResolveInfo ->
                AppEntry(
                    ri.loadLabel(pm).toString(),
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                    ri.loadIcon(pm),
                )
            }.sortedBy { it.label.lowercase() }
    }
    PopupCard(c.accent, onClose, maxWidth = 820, header = {
        Text(stringResource(R.string.apps), style = MaterialTheme.typography.headlineMedium, color = c.accent.legibleContent())
    }) {
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.heightIn(max = 440.dp)) {
            items(apps, key = { it.intent.component.toString() }) { app ->
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).pressable { runCatching { context.startActivity(app.intent) }; onClose() }.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val bmp = remember(app) { app.icon.toBitmap(96, 96).asImageBitmap() }
                    Image(bmp, null, Modifier.size(52.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(app.label, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(48.dp)) { Text(text) }
}
