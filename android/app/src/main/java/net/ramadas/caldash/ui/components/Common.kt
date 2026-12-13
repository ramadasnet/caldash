package net.ramadas.caldash.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.glass.ContinuousRoundedCornerShape
import net.ramadas.caldash.R
import net.ramadas.caldash.data.CalendarEvent
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.ui.DashboardRules
import net.ramadas.caldash.ui.theme.Caldash
import net.ramadas.caldash.ui.theme.dialog
import net.ramadas.caldash.ui.theme.spaced
import net.ramadas.caldash.ui.theme.chip
import net.ramadas.caldash.ui.theme.extraRoom
import net.ramadas.caldash.ui.theme.motion
import net.ramadas.caldash.ui.theme.onColor
import net.ramadas.caldash.ui.theme.overdueBadge
import net.ramadas.caldash.ui.theme.springy
import java.time.LocalDate

/** Clickable with a subtle press-scale, disabled when effects are off. */
fun Modifier.pressable(onClick: () -> Unit): Modifier = pressableWithSource(onClick = onClick)

/** Clickable whose interaction source can also drive a glass press response. */
fun Modifier.pressableWithSource(
    interactionSource: MutableInteractionSource? = null,
    scaleOnPress: Boolean = true,
    onClick: () -> Unit,
): Modifier = composed {
    val rememberedSource = remember { MutableInteractionSource() }
    val source = interactionSource ?: rememberedSource
    val pressed by source.collectIsPressedAsState()
    val animate = Caldash.animate
    val scale by animateFloatAsState(if (pressed && animate && scaleOnPress) 0.96f else 1f, springy(), label = "press")
    this.scale(scale).clickable(interactionSource = source, indication = if (animate) androidx.compose.material3.ripple() else null, onClick = onClick)
}

/** Themed card. [opaque] uses the solid [dialog] colour, for popups that must not show the dashboard through. */
fun Modifier.card(radius: Dp? = null, elevation: Dp? = null, opaque: Boolean = false): Modifier = composed {
    val c = Caldash.colors
    if (LocalGlassBackdrop.current != null) {
        return@composed glassSurface(ContinuousRoundedCornerShape(radius ?: c.radius), c.dialog, panel = opaque, frosted = !opaque)
    }
    val shape = RoundedCornerShape(radius ?: c.radius)
    // Styles without shadows (e.g. Paper) ignore requested elevation.
    val shadow = if (c.cardElevation == 0.dp || (c.isDark && c.cardBorder == null)) 0.dp else elevation ?: c.cardElevation
    val base = this.shadow(shadow, shape, clip = false, ambientColor = Color(0x22000000), spotColor = Color(0x22000000))
    base.clip(shape)
        .background(if (opaque) c.dialog else c.card)
        .then(if (c.cardBorder != null) Modifier.border(1.dp, c.cardBorder, shape) else Modifier)
}

@Composable
fun ColorDot(color: Color, size: Dp = 10.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

/** Small clock badge with the number of whole days an open task is overdue. */
@Composable
fun OverdueBadge(
    task: TaskItem,
    today: LocalDate,
    compact: Boolean = false,
    onSolid: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val days = DashboardRules.overdueDays(task, today)
    if (days == 0) return
    val badge = Caldash.colors.overdueBadge(onSolid)
    val description = pluralStringResource(R.plurals.overdue_days, days, days)
    Row(
        modifier
            .clearAndSetSemantics { contentDescription = description }
            .clip(RoundedCornerShape(50))
            .background(badge.background)
            .padding(horizontal = if (compact) 4.dp else 6.dp, vertical = if (compact) 0.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(CaldashIcons.Overdue, null, tint = badge.content, modifier = Modifier.size(if (compact) 10.dp else 12.dp))
        Spacer(Modifier.width(if (compact) 2.dp else 3.dp))
        Text(
            days.toString(),
            style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).copy(lineHeight = if (compact) 12.sp else 16.sp),
            color = badge.content,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** Event pill. Solid for all-day / multi-day events, tinted with a leading dot otherwise. */
@Composable
fun EventChip(
    event: CalendarEvent,
    modifier: Modifier = Modifier,
    timeLabel: String? = null,
    compact: Boolean = false,
    today: LocalDate? = null,
    maxTitleLines: Int = 1,
    onClick: () -> Unit,
) {
    val c = Caldash.colors
    val color = Color(event.color)
    val task = event.task
    val solid = task == null && (event.allDay || event.startDate != event.endDate)
    val chip = c.chip(color, solid)
    val bg = chip.background
    val fg = chip.content
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(if (compact) 6.dp else 10.dp))
            .background(bg)
            .then(if (chip.border != null) Modifier.border(1.dp, chip.border, RoundedCornerShape(if (compact) 6.dp else 10.dp)) else Modifier)
            .pressable(onClick)
            // Compact chips sit in fixed-height Month rows, so their vertical padding is not scaled by density.
            // They get extra vertical room only in Default, and MonthView's row height accounts for it.
            .padding(
                horizontal = (if (compact) 5.dp else 8.dp).spaced() + extraRoom(if (compact) 1.5.dp else 2.dp),
                vertical = if (compact) 2.dp + extraRoom(1.5.dp) else 5.dp.spaced() + extraRoom(1.5.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (task != null) {
            TaskRing(task.completed, color, if (compact) 9.dp else 12.dp)
            Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        } else if (!solid || !chip.solid) {
            ColorDot(color, if (compact) 6.dp else 8.dp)
            Spacer(Modifier.width(if (compact) 4.dp else 6.dp))
        }
        if (timeLabel != null) {
            Text(timeLabel, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.8f), maxLines = 1)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            event.title.ifBlank { "—" },
            modifier = Modifier.weight(1f, fill = false),
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (task?.completed == true) fg.copy(alpha = 0.6f) else fg,
            textDecoration = if (task?.completed == true) TextDecoration.LineThrough else null,
            maxLines = maxTitleLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (task != null && today != null && DashboardRules.overdueDays(task, today) > 0) {
            Spacer(Modifier.width(4.dp))
            OverdueBadge(task, today, compact = compact, onSolid = chip.solid)
        }
    }
}

/** Small check ring that marks a calendar entry as a task. */
@Composable
fun TaskRing(done: Boolean, color: Color, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (done) color else Color.Transparent)
            .border(1.5.dp, color, CircleShape),
    )
}

/** "Task" label used where events show their time. */
@Composable
fun TaskMark(event: CalendarEvent, today: LocalDate, stackOverdue: Boolean = false, onSolid: Boolean = false) {
    val color = Color(event.color)
    val task = event.task
    val overdue = task != null && DashboardRules.overdueDays(task, today) > 0
    if (stackOverdue && task != null && overdue) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TaskRing(task.completed, color, 12.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    androidx.compose.ui.res.stringResource(net.ramadas.caldash.R.string.task),
                    style = MaterialTheme.typography.labelMedium, color = Caldash.colors.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            OverdueBadge(task, today, compact = true, onSolid = onSolid)
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TaskRing(task?.completed == true, color, 12.dp)
        Spacer(Modifier.width(6.dp))
        Text(
            androidx.compose.ui.res.stringResource(net.ramadas.caldash.R.string.task),
            style = MaterialTheme.typography.labelMedium, color = Caldash.colors.textSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (task != null && overdue) {
            Spacer(Modifier.width(6.dp))
            OverdueBadge(task, today, compact = true, onSolid = onSolid)
        }
    }
}

@Composable
fun StrikeText(text: String, done: Boolean, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyLarge,
        color = if (done) Caldash.colors.textSecondary else Caldash.colors.textPrimary,
        textDecoration = if (done) TextDecoration.LineThrough else null,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * In-window modal with animated scrim and card. Drawn inside the activity window so it
 * never breaks immersive full-screen mode the way platform dialogs can.
 */
@Composable
fun Overlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    dismissOnScrim: Boolean = true,
    fromBottom: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (visible) BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(visible, enter = fadeIn(motion(220)), exit = fadeOut(motion(180))) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        if (dismissOnScrim) onDismiss()
                    },
            )
        }
        val state = remember { MutableTransitionState(false) }
        state.targetState = visible
        AnimatedVisibility(
            visibleState = state,
            enter = if (fromBottom) slideInVertically(motion(320)) { it / 3 } + fadeIn(motion(220))
            else scaleIn(motion(260), initialScale = 0.9f) + fadeIn(motion(220)),
            exit = if (fromBottom) slideOutVertically(motion(220)) { it / 3 } + fadeOut(motion(180))
            else scaleOut(motion(180), targetScale = 0.94f) + fadeOut(motion(160)),
        ) {
            Box(Modifier.padding(24.dp)) { content() }
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 4.dp),
        color = color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )
}
