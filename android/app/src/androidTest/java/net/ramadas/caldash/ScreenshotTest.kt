package net.ramadas.caldash

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import net.ramadas.caldash.data.settings.DashboardView
import net.ramadas.caldash.data.settings.ThemeMode
import net.ramadas.caldash.data.settings.ThemeStyle
import net.ramadas.caldash.demo.DemoOptions
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName
import org.junit.runner.RunWith

/**
 * Store screenshots of the demo dashboard ([DemoOptions], debug builds only). Each PNG is written to the
 * test storage, which `connectedDebugAndroidTest` copies to
 * `app/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/<device>/`.
 * Names start with "tablet" or "phone" by the device's smallest width. Images have no alpha channel, as Play requires.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val kind = if (context.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"

    @get:Rule
    val testName = TestName()

    @Before
    fun setUp() {
        device.setOrientationNatural()
    }

    @Test
    fun dashboard() = capture("01-caldash", DemoOptions())

    @Test
    fun monthPaper() = capture("02-month", DemoOptions(view = DashboardView.MONTH, style = ThemeStyle.PAPER))

    @Test
    fun nextDaysGlass() = capture("03-next-days", DemoOptions(view = DashboardView.FIVE_DAYS, style = ThemeStyle.GLASS))

    @Test
    fun scheduleDark() = capture("04-schedule-dark", DemoOptions(view = DashboardView.SCHEDULE, mode = ThemeMode.DARK))

    /** Today's events are over, and the overdue task keeps the Caldash panel on today. */
    @Test
    fun overdueTaskKeepsToday() = capture("05-overdue-today", DemoOptions(overdueToday = true)) {
        waitForText(OVERDUE_TASK)
    }

    /** A task completed in its popup shows as done, then the popup closes by itself. */
    @Test
    fun completedTaskPopupCloses() = launch(DemoOptions(overdueToday = true)) {
        waitForText(OVERDUE_TASK).click()
        waitForText(MARK_DONE).click()
        // The popup stays for two seconds after the task is saved as done; capture it before it fades.
        val deadline = SystemClock.uptimeMillis() + 1_500
        while (device.findObject(By.text(COMPLETED)) == null) {
            check(SystemClock.uptimeMillis() < deadline) { "The task popup didn't show the task as completed" }
            SystemClock.sleep(50)
        }
        save("06-task-completed")
        assertTrue("The task popup didn't close after the task was completed", device.wait(Until.gone(By.text(MARK_NOT_DONE)), 8_000))
    }

    private fun capture(name: String, options: DemoOptions, check: () -> Unit = {}) = launch(options) {
        check()
        save(name)
    }

    private fun launch(options: DemoOptions, block: () -> Unit) {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(DemoOptions.EXTRA, true)
            .putExtra(DemoOptions.EXTRA_VIEW, options.view.name)
            .putExtra(DemoOptions.EXTRA_STYLE, options.style.name)
            .putExtra(DemoOptions.EXTRA_MODE, options.mode.name)
            .putExtra(DemoOptions.EXTRA_OVERDUE_TODAY, options.overdueToday)
        ActivityScenario.launch<MainActivity>(intent).use {
            // Every view shows the calendar labels once the sample calendars are loaded.
            waitForText(CALENDAR_LABEL)
            // Lets the sample weather, the layout and the entry animations settle.
            device.waitForIdle()
            SystemClock.sleep(2_500)
            block()
        }
    }

    private fun waitForText(text: String): UiObject2 =
        device.wait(Until.findObject(By.textContains(text)), 30_000) ?: run {
            // What was on screen instead, next to the screenshots.
            save("failed-${testName.methodName}")
            TestStorage().openOutputFile("$kind-failed-${testName.methodName}.xml").use { device.dumpWindowHierarchy(it) }
            throw AssertionError("\"$text\" is not on screen")
        }

    private fun save(name: String) {
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: throw AssertionError("No screenshot for $name")
        // A software copy can drop the alpha channel; the screenshot itself may be a hardware bitmap.
        val bitmap = shot.copy(Bitmap.Config.ARGB_8888, true).apply { setHasAlpha(false) }
        TestStorage().openOutputFile("$kind-$name.png").use { out ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Could not encode $name" }
        }
    }

    private companion object {
        const val CALENDAR_LABEL = "Family"
        const val OVERDUE_TASK = "Water the plants"
        const val MARK_DONE = "Mark as done"
        const val MARK_NOT_DONE = "Mark as not done"
        const val COMPLETED = "Completed"
    }
}
