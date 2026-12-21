package net.ramadas.caldash.ui.components

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import net.ramadas.caldash.R
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.settings.Settings
import net.ramadas.caldash.system.ReminderPlanner
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.dialog
import net.ramadas.caldash.ui.theme.filled
import net.ramadas.caldash.ui.theme.legibleOn
import java.text.Collator
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ceil

@Composable
private fun PopupCard(
    accent: Color,
    onClose: () -> Unit,
    maxWidth: Int = 560,
    scrollBody: Boolean = true,
    header: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = Caldash.colors
    Column(Modifier.widthIn(max = maxWidth.dp).fillMaxWidth().card(radius = 28.dp, elevation = 12.dp, opaque = true)) {
        Box(Modifier.fillMaxWidth().background(c.filled(accent).background).padding(start = 28.dp, end = 12.dp, top = 22.dp, bottom = 22.dp)) {
            Box(Modifier.padding(end = 52.dp)) { header() }
            Box(
                Modifier.align(Alignment.TopEnd).size(40.dp).clip(CircleShape).background(c.filled(accent).content.copy(alpha = 0.18f)).pressable(onClose),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Close, stringResource(R.string.close), tint = c.filled(accent).content) }
        }
        val scroll = if (scrollBody) Modifier.verticalScroll(rememberScrollState()) else Modifier
        Column(Modifier.heightIn(max = 520.dp).then(scroll).padding(28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
/** [defaultReminders] are the Caldash reminder times, empty when reminders are off; they apply when the event has no notifications. */
fun EventDetails(event: CalendarEvent, defaultReminders: List<Int>, canEdit: Boolean, onEdit: () -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val accent = Color(event.color)
    PopupCard(
        accent, onClose,
        header = {
            Column {
                Text(event.calendarName.uppercase(f.locale), style = MaterialTheme.typography.labelMedium, color = c.filled(accent).content, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(event.title.ifBlank { stringResource(R.string.untitled_event) }, style = MaterialTheme.typography.headlineMedium, color = c.filled(accent).content)
            }
        },
    ) {
        DetailLine(Icons.Filled.DateRange, f.eventDetailsTime(event))
        event.location?.let { DetailLine(Icons.Filled.LocationOn, it) }
        event.organizer?.let { DetailLine(Icons.Filled.Person, it, 1) }
        if (!event.allDay) EventReminders(event.alertMinutes, defaultReminders)
        event.description?.let {
            Text(
                it, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.cardMuted).padding(16.dp),
            )
        }
        if (canEdit) {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = c.filled(accent).background, contentColor = c.filled(accent).content),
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
private fun EventReminders(own: List<Int>, defaults: List<Int>) {
    val minutes = own.ifEmpty { defaults }
    if (minutes.isEmpty()) return
    val c = Caldash.colors
    Row(verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Notifications, stringResource(R.string.event_reminders), tint = c.textSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            minutes.forEach { Text(reminderText(it), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary) }
            if (own.isEmpty()) Text(stringResource(R.string.default_reminder_times), style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        }
    }
}

@Composable
private fun reminderText(minutes: Int): String = when {
    minutes == 0 -> stringResource(R.string.reminder_at_start)
    minutes % 1440 == 0 -> pluralStringResource(R.plurals.reminder_days_before, minutes / 1440, minutes / 1440)
    minutes % 60 == 0 -> pluralStringResource(R.plurals.reminder_hours_before, minutes / 60, minutes / 60)
    else -> pluralStringResource(R.plurals.reminder_minutes_before, minutes, minutes)
}

@Composable
/** [onToggle] flips the task and reports whether the change was saved. */
fun TaskDetails(task: TaskItem, canComplete: Boolean, onToggle: (onSaved: (Boolean) -> Unit) -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val accent = task.color?.let { Color(it) } ?: c.accent
    // Once completing the task here is saved, the popup shows the done state for a moment, then fades out.
    // Undoing it, or a failed save, keeps the popup open; results of earlier toggles are ignored.
    var savedDone by remember(task.key) { mutableStateOf(false) }
    var toggles by remember(task.key) { mutableIntStateOf(0) }
    val closeSoon = savedDone && task.completed
    LaunchedEffect(task.key, closeSoon) {
        if (closeSoon) {
            delay(TASK_DONE_CLOSE_MS)
            onClose()
        }
    }
    val toggle = {
        val completing = !task.completed
        val attempt = ++toggles
        savedDone = false
        onToggle { ok -> if (ok && completing && attempt == toggles) savedDone = true }
    }
    PopupCard(
        accent, onClose,
        header = {
            Column {
                Text(task.listTitle.uppercase(f.locale), style = MaterialTheme.typography.labelMedium, color = c.filled(accent).content, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(task.title, style = MaterialTheme.typography.headlineMedium, color = c.filled(accent).content)
            }
        },
    ) {
        task.due?.let { DetailLine(Icons.Filled.DateRange, stringResource(R.string.due_date, f.format(f.dayMonthLong, it))) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TaskCheck(task.completed, accent, enabled = canComplete, onToggle = toggle, size = 24)
            Spacer(Modifier.width(14.dp))
            Text(stringResource(if (task.completed) R.string.task_completed else R.string.task_open), style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
        }
        task.notes?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.cardMuted).padding(16.dp))
        }
        if (canComplete) {
            Button(
                onClick = toggle,
                colors = ButtonDefaults.buttonColors(containerColor = c.filled(accent).background, contentColor = c.filled(accent).content),
                modifier = Modifier.align(Alignment.End).height(48.dp),
            ) {
                Icon(Icons.Filled.Check, null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (task.completed) R.string.mark_not_done else R.string.mark_done))
            }
        }
    }
}

/** How long a task completed in its popup stays visible before the popup closes. */
private const val TASK_DONE_CLOSE_MS = 2_000L

@Composable
fun DayDetails(date: LocalDate, today: LocalDate, events: List<CalendarEvent>, onEvent: (CalendarEvent) -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val f = LocalFormats.current
    PopupCard(
        c.accent, onClose,
        header = {
            Column {
                Text(f.relativeDay(date, today), style = MaterialTheme.typography.headlineMedium, color = c.filled(c.accent).content)
                Text(pluralStringResource(R.plurals.event_count, events.size, events.size), style = MaterialTheme.typography.titleSmall, color = c.filled(c.accent).content)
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
    ReminderCard {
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
        ReminderDismissButton(accent, onDismiss)
    }
}

@Composable
fun OverdueTasksPopup(tasks: List<TaskItem>, onDismiss: () -> Unit) {
    val c = Caldash.colors
    ReminderCard {
        Icon(Icons.Filled.Notifications, null, tint = c.accent.legibleOn(c.dialog), modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.overdue_tasks_reminder),
            style = MaterialTheme.typography.headlineLarge, color = c.textPrimary, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(tasks, key = { it.key }) { task ->
                Text(task.title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(28.dp))
        ReminderDismissButton(c.accent, onDismiss)
    }
}

@Composable
private fun ReminderCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth()
            .dropShadow(RoundedCornerShape(36.dp), Shadow(radius = 48.dp, spread = 2.dp, offset = DpOffset(0.dp, 18.dp), color = Color.Black, alpha = 0.5f))
            .card(radius = 36.dp, elevation = 0.dp, opaque = true).padding(36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun ReminderDismissButton(accent: Color, onDismiss: () -> Unit) {
    val colors = Caldash.colors.filled(accent)
    Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = colors.background, contentColor = colors.content),
        modifier = Modifier.height(56.dp).widthIn(min = 200.dp),
        shape = RoundedCornerShape(28.dp),
    ) { Text(stringResource(R.string.got_it), style = MaterialTheme.typography.titleMedium) }
}

@Composable
fun UpgradeDialog(entitlement: Entitlement, price: String?, billingAvailable: Boolean, onBuy: () -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    PopupCard(
        c.accent, onClose,
        header = {
            Column {
                Text(stringResource(R.string.pro_title), style = MaterialTheme.typography.headlineMedium, color = c.filled(c.accent).content)
                Text(
                    when {
                        entitlement.purchased -> stringResource(R.string.pro_owned)
                        entitlement.trialActive -> pluralStringResource(R.plurals.trial_days_left, entitlement.trialDaysLeft, entitlement.trialDaysLeft)
                        else -> stringResource(R.string.trial_ended)
                    },
                    style = MaterialTheme.typography.titleSmall, color = c.filled(c.accent).content,
                )
            }
        },
    ) {
        listOf(R.string.pro_feature_calendars, R.string.pro_feature_tasks, R.string.pro_feature_weather, R.string.call_auto_answer).forEach {
            DetailLine(Icons.Filled.Star, stringResource(it))
        }
        if (!entitlement.purchased) {
            Button(
                onClick = onBuy,
                enabled = billingAvailable && price != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(28.dp),
            ) { Text(if (price != null) stringResource(R.string.buy_pro_price, price) else stringResource(R.string.buy_pro_unavailable), style = MaterialTheme.typography.titleMedium) }
            Text(stringResource(R.string.pro_one_time), style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

private data class AppEntry(val component: ComponentName, val label: String, val icon: Drawable) {
    val id: String = component.flattenToString()
}

/** Launchable [apps] to show, plus every [installed] launcher component id (disabled included) used for pruning. */
private data class AppCatalog(val apps: List<AppEntry>, val installed: Set<String>)

@Composable
fun AppsDrawer(selected: Set<String>, updateSettings: ((Settings) -> Settings) -> Unit, onClose: () -> Unit) {
    val c = Caldash.colors
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var refresh by remember { mutableIntStateOf(0) }
    var hadResume by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (hadResume) refresh++ else hadResume = true }
    val catalog by produceState<AppCatalog?>(null, refresh, locale) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val labels = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
            fun query(flags: Int) = pm.queryIntentActivities(main, flags)
                .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
            val apps = query(0)
                .map {
                    AppEntry(ComponentName(it.activityInfo.packageName, it.activityInfo.name), it.loadLabel(pm).toString(), it.loadIcon(pm))
                }
                .distinctBy { it.id }
                .sortedWith(compareBy(labels) { it.label })
            // Disabled apps are hidden but still installed: keep their shortcuts so re-enabling restores them.
            val installed = query(PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_DISABLED_UNTIL_USED_COMPONENTS)
                .mapTo(apps.mapTo(mutableSetOf()) { it.id }) { ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString() }
            AppCatalog(apps, installed)
        }
    }
    val available = catalog?.apps
    LaunchedEffect(catalog, selected) {
        val installed = catalog?.installed ?: return@LaunchedEffect
        if (!installed.containsAll(selected)) updateSettings { it.withAvailableLauncherApps(installed) }
    }

    var picking by remember { mutableStateOf(false) }
    val drawerScroll = rememberLazyGridState()
    val pickerScroll = rememberLazyGridState()
    BackHandler(picking) { picking = false }
    val close: () -> Unit = { if (picking) picking = false else onClose() }
    val addApps = stringResource(R.string.add_apps)
    PopupCard(c.accent, close, maxWidth = 820, scrollBody = false, header = {
        Text(if (picking) addApps else stringResource(R.string.apps), style = MaterialTheme.typography.headlineMedium, color = c.filled(c.accent).content)
    }) {
        if (available == null) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            return@PopupCard
        }
        val apps = available.filter { (it.id in selected) != picking }
        if (picking && apps.isEmpty()) {
            Text(stringResource(R.string.no_apps_to_add), color = c.textSecondary, style = MaterialTheme.typography.bodyMedium)
            return@PopupCard
        }
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.heightIn(max = 440.dp), state = if (picking) pickerScroll else drawerScroll) {
            items(apps, key = { it.id }) { app ->
                var menuOpen by remember { mutableStateOf(false) }
                val remove = stringResource(R.string.remove)
                Box {
                    AppTile(
                        app.label,
                        onClick = {
                            if (picking) {
                                updateSettings { it.copy(selectedLauncherApps = it.selectedLauncherApps + app.id) }
                                picking = false
                            } else {
                                val intent = Intent.makeMainActivity(app.component)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                if (runCatching { context.startActivity(intent) }.isSuccess) onClose() else refresh++
                            }
                        },
                        onLongClick = if (picking) null else ({ menuOpen = true }),
                        onLongClickLabel = if (picking) null else remove,
                    ) {
                        val bitmap = remember(app) { app.icon.toBitmap(96, 96).asImageBitmap() }
                        Image(bitmap, null, Modifier.size(52.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text(remove) }, onClick = {
                            menuOpen = false
                            updateSettings { it.copy(selectedLauncherApps = it.selectedLauncherApps - app.id) }
                        })
                    }
                }
            }
            if (!picking) {
                item(key = "add") {
                    AppTile(addApps, onClick = { picking = true }) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(c.cardMuted), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, null, tint = c.textPrimary, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    label: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = null,
                indication = if (Caldash.animate) ripple() else null,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Caldash.colors.textPrimary, minLines = 2, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(48.dp)) { Text(text) }
}
