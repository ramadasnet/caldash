package net.ramadas.caldash.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Small hand-drawn icon set for view switching, so we avoid the large extended icon artifact. */
object CaldashIcons {
    private fun icon(name: String, block: PathBuilder.() -> Unit) = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()

    private fun PathBuilder.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        moveTo(l + rad, t); lineTo(r - rad, t); arcTo(rad, rad, 0f, false, true, r, t + rad)
        lineTo(r, b - rad); arcTo(rad, rad, 0f, false, true, r - rad, b)
        lineTo(l + rad, b); arcTo(rad, rad, 0f, false, true, l, b - rad)
        lineTo(l, t + rad); arcTo(rad, rad, 0f, false, true, l + rad, t); close()
    }

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float, reverse: Boolean = false) {
        moveTo(cx - r, cy); arcTo(r, r, 0f, true, !reverse, cx + r, cy); arcTo(r, r, 0f, true, !reverse, cx - r, cy); close()
    }

    val Month: ImageVector = icon("Month") {
        roundRect(3f, 4f, 21f, 7.5f, 1.5f)
        for (row in 0..2) for (col in 0..3) {
            val l = 3f + col * 4.75f; val t = 9f + row * 4f
            roundRect(l, t, l + 3.5f, t + 3f, 0.8f)
        }
    }

    val FiveDays: ImageVector = icon("FiveDays") {
        for (i in 0..4) {
            val l = 2.5f + i * 3.9f
            roundRect(l, 4f, l + 3f, 20f, 1.2f)
        }
    }

    val Schedule: ImageVector = icon("Schedule") {
        for (i in 0..2) {
            val t = 4.5f + i * 5.5f
            circle(4.5f, t + 1.75f, 1.75f)
            roundRect(8f, t, 21f, t + 3.5f, 1.5f)
        }
    }

    val PerCalendar: ImageVector = icon("PerCalendar") {
        for (i in 0..2) {
            val cx = 5f + i * 7f
            circle(cx, 5.5f, 2.5f)
            roundRect(cx - 2.6f, 10f, cx + 2.6f, 20.5f, 1.5f)
        }
    }

    val Caldash: ImageVector = icon("Caldash") {
        roundRect(2.5f, 4f, 13f, 6.8f, 1.2f)
        for (row in 0..2) for (col in 0..2) {
            val l = 2.5f + col * 3.7f; val t = 8.3f + row * 4f
            roundRect(l, t, l + 2.8f, t + 3f, 0.7f)
        }
        roundRect(15f, 4f, 21.5f, 20.3f, 1.5f)
    }

    val Tasks: ImageVector = icon("Tasks") {
        for (i in 0..2) {
            val t = 4f + i * 6f
            roundRect(3f, t, 8f, t + 5f, 1.2f)
            roundRect(10f, t + 1.5f, 21f, t + 3.5f, 1f)
        }
    }

    val Overdue: ImageVector = icon("Overdue") {
        circle(12f, 12f, 9f)
        circle(12f, 12f, 7f, reverse = true)
        roundRect(11.2f, 7.2f, 12.8f, 12.8f, 0.8f)
        roundRect(11.2f, 11.2f, 16f, 12.8f, 0.8f)
    }

    val Apps: ImageVector = icon("Apps") {
        for (r in 0..2) for (c in 0..2) circle(5f + c * 7f, 5f + r * 7f, 2.2f)
    }
}
