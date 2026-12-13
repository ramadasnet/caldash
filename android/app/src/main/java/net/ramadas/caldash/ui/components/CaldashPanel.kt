package net.ramadas.caldash.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.DailyForecast
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.settings.TemperatureUnit
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.ScaledText
import net.ramadas.caldash.ui.theme.motionOf
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.views.ScheduleView
import java.time.Instant
import java.time.LocalDate

/** Side panel of the Caldash view: five-day schedule, optionally tabbed with the tasks panel. */
@Composable
fun CaldashPanel(
    today: LocalDate,
    startDay: LocalDate,
    now: Instant,
    events: List<CalendarEvent>,
    forecast: Map<LocalDate, DailyForecast>,
    unit: TemperatureUnit,
    onEntry: (CalendarEvent) -> Unit,
    tasks: List<TaskItem>,
    allowTaskCompletion: Boolean,
    onTask: (TaskItem) -> Unit,
    onToggle: (TaskItem) -> Unit,
    showTasksTab: Boolean,
    scheduleListState: LazyListState,
    expandedOverdueDate: String?,
    onExpandedOverdueDateChange: (String?) -> Unit,
    textScale: Float = 1f,
    modifier: Modifier = Modifier,
    compactSchedule: Boolean = false,
) {
    val c = Caldash.colors
    val animate = Caldash.animate
    var tasksSelected by rememberSaveable { mutableStateOf(false) }
    val showTasks = showTasksTab && tasksSelected
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(if (compactSchedule && !showTasksTab) 32.dp else 44.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showTasksTab) {
                Row(
                    Modifier.fillMaxWidth().height(44.dp).glassSurface(RoundedCornerShape(50), c.cardMuted).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PanelTab(
                        stringResource(R.string.view_schedule), CaldashIcons.Schedule, !showTasks,
                        { tasksSelected = false }, Modifier.weight(1f),
                    )
                    PanelTab(
                        stringResource(R.string.tasks), CaldashIcons.Tasks, showTasks,
                        { tasksSelected = true }, Modifier.weight(1f),
                        count = tasks.count { !it.completed },
                    )
                }
            } else {
                Text(stringResource(R.string.view_schedule), style = if (compactSchedule) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height((if (compactSchedule) 6.dp else 12.dp).spaced()))
        AnimatedContent(
            targetState = showTasks,
            transitionSpec = { fadeIn(motionOf(animate, 220)) togetherWith fadeOut(motionOf(animate, 160)) },
            label = "caldashPanel",
            modifier = Modifier.weight(1f),
        ) { taskTab ->
            ScaledText(textScale) {
                if (taskTab) {
                    TasksPanel(tasks, today, allowTaskCompletion, onTask, onToggle, Modifier.fillMaxSize(), showHeader = false)
                } else {
                    ScheduleView(
                        today, startDay, now, 5, events, forecast, unit, onEntry, Modifier.fillMaxSize(),
                        compact = compactSchedule,
                        collapseOverdue = true,
                        listState = scheduleListState,
                        expandedOverdueDate = expandedOverdueDate,
                        onExpandedOverdueDateChange = onExpandedOverdueDateChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int = 0,
) {
    val c = Caldash.colors
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxHeight().clip(RoundedCornerShape(50))
            .background(if (selected) c.accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
            .semantics { role = Role.Tab; this.selected = selected }
            .pressableWithSource(source, scaleOnPress = false, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (selected) c.accent else c.textSecondary
        Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
        Text(
            label,
            modifier = Modifier.weight(1f, fill = false).padding(start = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            color = color,
            fontWeight = if (selected) FontWeight.SemiBold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count > 0) Pill(count.toString(), c.accent, Modifier.padding(start = 6.dp))
    }
}
