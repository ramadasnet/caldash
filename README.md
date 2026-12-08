# Caldash

A family calendar dashboard for Android tablets. The design takes inspiration from the Skylight Calendar. Caldash is fully native: Kotlin, Jetpack Compose and the Android SDK.

## Features

- **Calendars**: Caldash shows the calendars that are already on the device (CalendarContract). You choose which calendars to show. Each calendar keeps its device colour, and you can set a different colour in the settings. Settings lists every calendar on the device, including calendars that are not synced. If you select a calendar that is not synced, Caldash turns on its sync (this needs `WRITE_CALENDAR`) and asks Android to download its events. The dashboard updates as soon as the events arrive.
- **Tasks**: Caldash shows Google Tasks (REST API with Google sign-in). It also shows any OpenTasks-compatible provider on the device (OpenTasks, Tasks.org). You choose which task lists to show.
- **Views**: Month, Next days (a 5-day timeline, or 3 days on narrow screens), Schedule (a list of the next 45 days) and Per calendar (one column per calendar). Swipe or use the arrows to move between periods.
- **Calendar labels** (optional, off by default): coloured name tags for each calendar shown, including task lists when tasks are on the calendar, appear next to the date navigator in the Month and Next days views. They use the same tint as events, which helps match each colour to a person.
- **Rolling over to tomorrow**: Next days, Schedule and Per calendar switch to tomorrow when today has no events left.
  - Today ends when its last timed event ends.
  - If today has all-day events, today ends at 21:00 at the earliest.
  - If today has no events at all, the views show tomorrow straight away.
  - The month grid still marks the real date.
- **Task display**:
  - Tasks with no due date come first, then tasks ordered by due date. Completed tasks come last.
  - Tasks due more than *N* days ahead are hidden. The default is 30 days, and you can change it in the settings.
  - Optionally, tasks can appear in the calendar views as all-day entries instead of in the separate panel. Tasks with no due date, and overdue tasks, then appear on the current dashboard day.
  - **Auto-delete** is optional and off by default. When it is on, Caldash permanently deletes completed tasks that have no due date once they were completed more than *N* days ago (the default is 30).
    - The tasks are deleted in Google Tasks or in the task app on the device, not only in Caldash.
    - It applies only to the task lists selected in Caldash, and runs at most once an hour.
    - A task is not deleted while it has subtasks that would be kept.
- **Details popup**: Tap an event or task to see its full details.
- **View-only by default**:
  - When "Allow editing events" is on, the event popup shows an **Edit** button. The button opens the device calendar app.
  - When "Allow completing tasks" is on, you can mark a task as done or not done.
- **Screen control**: Always on, Smart (the default) or Battery saver. See [Screen control](#screen-control).
- **Event reminder popup**: A large popup that says "XXX starts in N minutes". The defaults are 60, 30 and 5 minutes before an event. You can turn on a sound and choose one of 5 sounds: Chime, Marimba, Bell, Bubbles or Harp. The sounds are synthesized and stored in `res/raw`.
- **Themes** (dashboard only; Settings always uses Material). Each theme has a light and a dark version that follow the Light / Dark / System setting:
  - **Material** (default): the native Android look.
  - **Glass**: frosted, see-through cards over a soft, blurred colour gradient, in an iOS style.
  - **Starlight**: inspired by Skylight. It shows the date first, fills events with solid colour, rules the month grid with lines, and uses a lavender background with the rounded Nunito font. Nunito is bundled under the SIL Open Font License, which is in `assets/licenses/OFL-Nunito.txt`.
  - Themes change only the look. Layout, navigation and behaviour are the same in every theme.
  - **Paper**: imitates e-ink, with a paper-grain background, ink outlines, a serif font, muted colours and instant transitions.
- **Transitions and effects**: You can turn them off in the settings. Caldash then uses instant changes and stops all animations, which is better for old, slow devices.
- **Weather**: The current weather and a 5-day forecast, from your weather service (Pro only).
- **Launcher**: You can set Caldash as the home app. It then has a simple app drawer. Full-screen immersive mode is available whether or not Caldash is the home app.
- **Free and Pro**:
  - The free version shows 1 calendar and 1 task list, and has no weather.
  - Pro is a one-time Google Play purchase of 4.99 EUR. Pro has no calendar or task list limits and adds weather.
  - Every install gets a 7-day Pro trial. The trial starts at the `firstInstallTime` of the package, so clearing the app data does not restart it.
- **Languages**: English, German, Dutch, French, Spanish and Portuguese (pt-PT). Dates and times use the device locale and its 12-hour or 24-hour setting.

## Requirements

- Android 12 (API 31) or later
- JDK 17 or later to build (JDK 21 is recommended)
- Android SDK platform `android-37.2`

## Build and run

```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew :app:installDebug           # build and install on a connected device
./gradlew :app:testDebugUnitTest      # unit tests (screen policy, reminders, layout, weather parsing, trial)
./gradlew :app:assembleRelease        # release build with R8 minification and resource shrinking
```

Debug builds have a **Simulate Pro** switch at the bottom of the settings screen.

## Configuration

Keep secrets out of source control. Caldash reads its configuration from `local.properties` (git-ignored), from Gradle properties, or from environment variables:

```properties
caldash.weatherKey=YOUR_SECRET_KEY
# Optional. The default is https://weather.ramadas.net
caldash.weatherUrl=https://weather.ramadas.net
```

Caldash sends `GET {weatherUrl}?key=…&lat=…&lon=…`. It takes the location from the device's coarse location and rounds it to 2 decimals (about 1 km).

### Weather response format

The parser accepts this Caldash schema. Temperatures are in °C, and `code` is a [WMO weather code](https://open-meteo.com/en/docs#weathervariables):

```json
{
  "current": { "temperature": 12.4, "code": 3, "isDay": true },
  "daily": [
    { "date": "2026-12-08", "min": 3.0, "max": 9.5, "code": 61, "precipitationChance": 80 }
  ]
}
```

- Instead of `code`, you can send `condition` as a string: `clear`, `partly-cloudy`, `cloudy`, `fog`, `drizzle`, `rain`, `snow` or `thunder`.
- The parser also accepts an unchanged **Open-Meteo** forecast response. That response must use `current=temperature_2m,weather_code,is_day` and `daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max`.

If no weather key is set, the weather settings say that weather is not configured.

### Google Tasks (OAuth)

Caldash uses Google Identity Services (`AuthorizationClient`) with the scope `https://www.googleapis.com/auth/tasks`. To set it up:

1. In Google Cloud Console, enable the **Google Tasks API**.
2. Configure the OAuth consent screen and add the `.../auth/tasks` scope.
3. Create an OAuth client of type **Android**. Use the package `net.ramadas.caldash` and the SHA-1 of your signing key. You need one client for the debug key and one for the release key. For Play App Signing, use the SHA-1 of the Play app signing key.

The app needs no client ID or secret in its code.

### Google Play Billing

Create a one-time in-app product with the ID **`caldash_pro`** and the price 4.99 EUR. The app acknowledges purchases and saves the ownership state, so Pro keeps working offline. A refund appears on the next purchase query.

> Note: Caldash checks purchases on the device. To check them on a server, send the purchase token to a backend. That backend calls the Google Play Developer API and confirms the purchase before Pro is granted.

## Screen control

| Mode | Screen on |
| --- | --- |
| Always on | The whole time Caldash is in the foreground (`FLAG_KEEP_SCREEN_ON`). |
| Smart (default) | From 30 minutes before an event until 30 minutes after it ends, and for 30 minutes after the last touch. |
| Battery saver | From 1 minute before an event until 1 minute after it ends, and for 2 minutes after the last touch. |

All-day events are ignored. Otherwise the screen would stay on all day.

To turn the screen on, Caldash sets an exact alarm (`USE_EXACT_ALARM`) for the next wake-up time. The alarm uses a wake lock with `ACQUIRE_CAUSES_WAKEUP`, and the activity is set to `turnScreenOn` and `showWhenLocked`. On Android 14 and later, the user may need to allow **Turn screen on** under *Settings → Apps → Special app access*.

To turn the screen off, Android needs device admin permission. Turn on **Let Caldash turn the screen off** in the settings to call `DevicePolicyManager.lockNow()`. Without device admin permission, Caldash only releases keep-screen-on, and the system screen timeout turns the screen off.

## Project layout

```text
app/src/main/java/net/ramadas/caldash/
  CaldashApp.kt            Manual dependency container (repositories, clock, entitlement, coordinator)
  MainActivity.kt          Permissions, Google consent, billing, device admin, immersive mode, keep-screen-on
  billing/                 Play Billing and the trial/entitlement rules
  data/calendar/           Calendars and event instances from CalendarContract
  data/tasks/              Google Tasks REST, the OpenTasks provider, TasksRepository
  data/weather/            Location, HTTP client and the lenient weather parser
  data/settings/           DataStore-backed settings
  system/                  Screen and reminder policies, alarms, wake/lock, sounds, launcher alias
  ui/                      Compose UI: theme, header, four views, popups, settings
```

## Known limitations

- Google Tasks supports one connected Google account.
- The release build needs a signing config.
- The weather service is not online yet. The parser follows the schema described above.
