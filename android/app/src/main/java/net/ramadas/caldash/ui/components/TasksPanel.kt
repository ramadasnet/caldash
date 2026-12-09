package net.ramadas.caldash.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import net.ramadas.caldash.R
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.extraRoom
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.theme.onColor
import net.ramadas.caldash.ui.theme.motion
import net.ramadas.caldash.ui.theme.springy
import java.time.LocalDate

@Composable
fun TasksPanel(
    tasks: List<TaskItem>,
    today: LocalDate,
    canComplete: Boolean,
    onTask: (TaskItem) -> Unit,
    onToggle: (TaskItem) -> Unit,
    modifier: Modifier = Modifier,
    emptyHint: String? = null,
    showHeader: Boolean = true,
) {
    val c = Caldash.colors
    val f = LocalFormats.current
    // Already ordered by DashboardRules.visibleTasks (undated first, then by due date).
    val groups = tasks.groupBy { it.listTitle }
    Column(modifier.card().padding(top = (if (showHeader) 16.dp else 4.dp).spaced())) {
        if (showHeader) Row(Modifier.padding(horizontal = 18.dp.spaced()), verticalAlignment = Alignment.CenterVertically) {
            Icon(CaldashIcons.Tasks, null, tint = c.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.tasks), style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
            Spacer(Modifier.weight(1f))
            val open = tasks.count { !it.completed }
            if (open > 0) Pill(open.toString(), c.accent)
        }
        if (tasks.isEmpty()) {
            Text(
                emptyHint ?: stringResource(R.string.no_tasks),
                modifier = Modifier.padding(18.dp.spaced()),
                style = MaterialTheme.typography.bodyLarge,
                color = c.textSecondary,
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp.spaced()), verticalArrangement = Arrangement.spacedBy(2.dp.spaced())) {
            groups.forEach { (list, items) ->
                if (groups.size > 1) item(key = "h$list") {
                    Text(
                        list.uppercase(f.locale), style = MaterialTheme.typography.labelMedium, color = c.textSecondary,
                        fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp),
                    )
                }
                items(items, key = { it.key }) { t ->
                    TaskRow(t, today, canComplete, { onTask(t) }, { onToggle(t) }, Modifier.animateItem(fadeInSpec = motion(), placementSpec = springy(), fadeOutSpec = motion()))
                }
            }
        }
    }
}

@Composable
private fun TaskRow(task: TaskItem, today: LocalDate, canComplete: Boolean, onClick: () -> Unit, onToggle: () -> Unit, modifier: Modifier) {
    val c = Caldash.colors
    val f = LocalFormats.current
    val color = task.color?.let { Color(it) } ?: c.accent
    val showOverdue = DashboardRules.overdueDays(task, today) > 0
    Row(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).pressable(onClick).padding(horizontal = 6.dp.spaced() + extraRoom(2.dp), vertical = 8.dp.spaced() + extraRoom(2.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TaskCheck(task.completed, color, enabled = canComplete, onToggle = onToggle)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            StrikeText(task.title, task.completed)
            task.due?.let { due ->
                val overdue = !task.completed && due.isBefore(today)
                Text(
                    f.relativeDay(due, today).let { if (due != today && due != today.plusDays(1) && due != today.minusDays(1)) f.format(f.dayMonth, due) else it },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overdue) c.today else c.textSecondary,
                )
            }
        }
        if (showOverdue) {
            Spacer(Modifier.width(8.dp))
            OverdueBadge(task, today)
        }
    }
}

@Composable
fun TaskCheck(done: Boolean, color: Color, enabled: Boolean, onToggle: () -> Unit, size: Int = 28) {
    val c = Caldash.colors
    val bg by animateColorAsState(if (done) color else Color.Transparent, motion(250), label = "check")
    val scale by animateFloatAsState(if (done) 1f else 0.4f, springy(), label = "checkScale")
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(bg)
            .border(2.dp, if (done) color else c.textSecondary.copy(alpha = 0.5f), CircleShape)
            .then(if (enabled) Modifier.pressable(onToggle) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(Icons.Filled.Check, null, tint = color.onColor(), modifier = Modifier.size((size * 0.65f).dp).scale(scale))
    }
}
