# Caldash

A family calendar dashboard inspired by the Skylight Calendar. Caldash is fully native on both platforms: [SwiftUI for iPad and iPhone](ios/README.md) and Kotlin with Jetpack Compose for Android.

The sections below cover Android. See the [iOS guide](ios/README.md) for Apple platform setup, features, and limitations.

## Features

- **Calendars**: Caldash shows the calendars that are already on the device (CalendarContract). You choose which calendars to show. Each calendar keeps its device colour, and you can set a different colour in the settings. Settings lists every calendar on the device, including calendars that are not synced. If you select a calendar that is not synced, Caldash turns on its sync (this needs `WRITE_CALENDAR`) and asks Android to download its events. The dashboard updates as soon as the events arrive. Holiday calendars (named Holidays, Feiertage, Feestdagen, Jours fériés, Festivos or Feriados) are always listed last, also in the calendar labels.
- **Tasks**: Caldash shows Google Tasks (REST API with Google sign-in). It also shows any OpenTasks-compatible provider on the device (OpenTasks, Tasks.org). You choose which task lists to show. When a newly connected Google account has only one task list, it is selected automatically.
- **Views**: Caldash (the default view: month on the left, the next 5 days on the right, with Schedule/Tasks tabs when the tasks panel is on), Month, Next days (a 5-day timeline, or 3 days on narrow screens), Schedule (a list of the next 45 days) and Per calendar (one column per calendar). Tap the view button next to the settings button to choose a view. Swipe or use the arrows to move between periods.
- **Calendar labels** (optional, off by default): coloured name tags for each calendar shown, including task lists when tasks are on the calendar, appear next to the date navigator in the Month, Next days and Caldash views. They use the same tint as events, which helps match each colour to a person. Tap a tag to hide or show that calendar in those views. Turning labels off shows all calendars again.
- **Rolling over to tomorrow**: Next days, Schedule and Per calendar switch to tomorrow when today has no events left.
  - Today ends when its last timed event ends.
  - If today has all-day events, today ends at 21:00 at the earliest.
  - If today has no events at all, the views show tomorrow straight away.
  - When tasks are shown on the calendar, an open task that is overdue or due today keeps the views on today. Tasks with no due date don't count.
  - The month grid still marks the real date.
- **Task display**:
  - Tasks with no due date come first, then tasks ordered by due date. Completed tasks come last.
  - Tasks due more than _N_ days ahead are hidden. The default is 30 days, and you can change it in the settings.
  - Overdue tasks show a small clock badge with the number of days they are overdue.
  - Optionally, tasks can appear in the calendar views as all-day entries instead of in the separate panel. Tasks with no due date, and overdue tasks, then appear on the current dashboard day.
  - **Auto-delete** is optional and off by default. When it is on, Caldash permanently deletes completed tasks that have no due date once they were completed more than _N_ days ago (the default is 30).
    - The tasks are deleted in Google Tasks or in the task app on the device, not only in Caldash.
    - It applies only to the task lists selected in Caldash, and runs at most once an hour.
    - A task is not deleted while it has subtasks that would be kept.
- **Details popup**: Tap an event or task to see its full details.
- **View-only by default**:
  - When "Allow editing events" is on, the event popup shows an **Edit** button. The button opens the device calendar app.
  - When "Allow completing tasks" is on, you can mark a task as done or not done.
- **Screen control**: Always on, Smart (the default) or Battery saver. See [Screen control](#screen-control).
- **Event reminder popup**: A large popup that says "XXX starts in N minutes". The defaults are 60, 30 and 5 minutes before an event. You can turn on a sound and choose one of 10 sounds: Chime, Marimba, Bell, Bubbles, Harp, Kalimba, Doorbell, Twinkle, Singing bowl or Pizzicato. The sounds are synthesized and stored in `res/raw`.
- **Do not disturb** (optional, off by default): choose a daily time range, for example 22:00 to 07:00 (a range may cross midnight). During that time, reminders don't pop up, play a sound or wake the screen. The **Show a test reminder** button still works.
- **Per calendar reminders**: under **Per calendar** in the reminder settings, tap a selected calendar to override the global settings for it. The reminder popup can be Default, On or Off (On works even when the global popup is off). The sound can be Default, Off or any of the 10 sounds. Do not disturb can be Default, Off (reminders of that calendar always come through) or its own hours.
- **Themes** (dashboard only; Settings always uses Material). Each theme has a light and a dark version that follow the Light / Dark / System setting:
  - **Material** (default): the native Android look.
  - **Glass**: follows Apple's Liquid Glass. Buttons, menus and popups float as Liquid Glass (blur, refraction and light edges) above the calendar, which sits on lighter frosted cards over a soft colour gradient. Uses [Haze](https://github.com/chrisbanes/haze) (Apache License 2.0).
  - **Starlight**: inspired by Skylight. It shows the date first, fills events with solid colour, rules the month grid with lines, and uses a lavender background with the Lora serif font (similar to Paper's serif, but softer). Lora is bundled under the SIL Open Font License, which is in `assets/licenses/OFL-Lora.txt`.
  - Themes change only the look. Layout, navigation and behaviour are the same in every theme.
  - **Paper**: imitates e-ink, with a paper-grain background, ink outlines, a serif font, near-greyscale calendar colours with only a faint hint of hue, and instant transitions.
- **Font size**: Small, Default or Large. It scales the text of the calendar views, tasks panel, clock, date and weather, together with the rows and columns sized to that text. The view button, the date navigator and popups keep the standard size.
- **Density**: Default or Compact. Default leaves more space around and between items in the calendar views, tasks panel and page layout, and pads event chips and task rows a bit more. Compact uses tighter spacing, so more fits on the screen.
- **Clock position**: Above date (the default) or Before date. Before date puts the time before the date on one line in the same font, at a fixed width so the date doesn't move. It applies to every theme.
- **Transitions and effects**: You can turn them off in the settings. Caldash then uses instant changes and stops all animations, which is better for old, slow devices.
- **Auto-hide buttons** (optional, off by default): the view, settings and apps buttons at the top right hide 5 seconds after the last touch. Touch the calendar anywhere to show them again; taps on events and days still work as usual. The buttons fade in and out when transitions are on, and appear and disappear instantly when they are off.
- **Weather**: The weather right now (icon and temperature) next to the date at the top left, and the daily forecast (icon and temperatures) on each day of the calendar views, up to 5 days ahead, from your weather service (PRO only). The Per calendar view shows the weather of the selected day next to the date.
- **Auto-answer calls** (PRO only, off by default): Turn it on in Settings and choose a delay of 1, 3 (default), or 5 seconds. Calls can connect without anyone touching the device. An empty caller list allows any supported caller. To limit which app calls are answered, enter exact names or phone numbers. Names are matched against the incoming-call notification, so another account that copies a listed name can be answered too. Telegram lets any account choose its name, so Telegram calls are only answered for a listed phone number. Phone numbers match only when the app attaches the caller's number to the notification, never a name that looks like a number.
  - For WhatsApp (including Business), Signal, Google Meet/Duo and Telegram, grant Caldash **notification access** in Android settings. This works only when the app exposes a recognizable incoming-call notification with an Answer action. Support can vary by app version, device, or language. Caldash uses the notification locally and does not transmit call details.
  - For regular phone calls, grant the **Phone** permissions (`READ_PHONE_STATE` and `ANSWER_PHONE_CALLS`). Regular calls are skipped when the caller list is not empty because Caldash cannot verify caller ID through these permissions.
- **Launcher**: Turn on **Use as home screen** in Settings to show the **Apps** button to the right of Settings on the calendar. Tap **+** to add launchable apps to your list, tap an app to open it, or press and hold an app and choose **Remove**. The list is saved and sorted alphabetically. You can also choose Caldash as Android's default home app. Full-screen immersive mode is available either way.
- **Orientation**: Caldash supports landscape and portrait. In portrait, the Caldash view gives two thirds of its content area to the month and one third to the schedule or tasks. The schedule shows two entries per row when there is room.
- **Free and PRO**:
  - The free version shows 1 calendar and 1 task list, and has no weather.
  - PRO is a one-time Google Play purchase of 2.99 EUR. PRO has no calendar or task list limits and adds weather and auto-answer.
  - Every install gets a 14-day PRO trial. The trial starts at the `firstInstallTime` of the package, so clearing the app data does not restart it.
- **Languages**: English, German, Dutch, French, Spanish and Portuguese (pt-PT). Dates and times use the device locale and its 12-hour or 24-hour setting.

## Requirements

- Android 12 (API 31) or later
- JDK 17 or later to build (JDK 21 is recommended)
- Android SDK platform `android-37.2`

## Build and run

Open `android/` in Android Studio, or run these commands from the repository root:

```sh
cd android
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew :app:installDebug           # build and install on a connected device
./gradlew :app:testDebugUnitTest      # unit tests (screen policy, reminders, layout, weather parsing, trial)
./gradlew :app:assembleRelease        # release build with R8 minification and resource shrinking
./gradlew :app:bundleRelease          # app bundle (signed when the upload key is configured)
```

Debug builds have a **Simulate PRO** switch at the bottom of the settings screen.

## Configuration

Keep secrets out of source control. Caldash reads its configuration from `android/local.properties` (git-ignored), from Gradle properties, or from environment variables. If you configured a checkout before the Android project moved, move your root `local.properties` into `android/`.

```properties
caldash.weatherUrl=https://your-weather-service.example
caldash.weatherClientId=YOUR_CLIENT_ID
caldash.weatherKey=YOUR_SECRET_KEY
```

### Weather service

For weather, Caldash needs to connect to a service that runs the [multiweather](https://npmjs.com/package/multiweather) library. `caldash.weatherUrl` is the address of that service. `caldash.weatherClientId` and `caldash.weatherKey` are a client ID and its token, as defined under `multiweather.auth` on the service; the token is the signing key. If any of these three values is missing, the weather settings say that weather is not configured. Caldash sends two requests in parallel:

- `GET {weatherUrl}/now?lat=…&lon=…`
- `GET {weatherUrl}/forecast?lat=…&lon=…&days=6` (today plus the next 5 days)

Both requests are signed: they send `X-Client-Id`, `X-Timestamp` (Unix seconds) and `X-Signature`, the hex HMAC-SHA256 of `timestamp\nGET\npath?query` with the token as the key, so the token itself never leaves the device. They identify the app with `User-Agent: Ramadas.net / Caldash <version>`. If the device clock is off by more than 30 seconds, Caldash corrects it from the server's `Date` header and retries once. The location comes from the device's coarse location, rounded to 2 decimals (about 1 km).

Caldash reads the standard multiweather response schema. It maps `condition` onto its icons, and `windy` falls back to the cloud cover.

Refreshing:

- At most once per hour. After a failure, Caldash tries again after 15 minutes.
- Only while the screen is on. When the screen turns off the refresh pauses, and when it comes back on Caldash fetches straight away if the weather is older than an hour.
- The last response is cached on the device, so restarting the app doesn't cause an extra request. Cached weather older than 6 hours isn't shown.

Release signing and Play publishing are in [Release and publishing](#release-and-publishing).

### Google Tasks (OAuth)

Caldash uses Google Identity Services (`AuthorizationClient`) with the scope `https://www.googleapis.com/auth/tasks`. To set it up:

1. In Google Cloud Console, enable the **Google Tasks API**.
2. Configure the OAuth consent screen and add the `.../auth/tasks` scope.
3. Create an OAuth client of type **Android**. Use the package `net.ramadas.caldash` and the SHA-1 of your signing key. You need one client for the debug key and one for the release key. For Play App Signing, use the SHA-1 of the Play app signing key.

The app needs no client ID or secret in its code.

### Google Play Billing

Create a one-time in-app product with the ID **`caldash_pro`** and the price 2.99 EUR. The app acknowledges purchases and saves the ownership state, so PRO keeps working offline. A refund appears on the next purchase query.

> Note: Caldash checks purchases on the device. To check them on a server, send the purchase token to a backend. That backend calls the Google Play Developer API and confirms the purchase before PRO is granted.

## Screen control

| Mode            | Screen on                                                                                                |
| --------------- | -------------------------------------------------------------------------------------------------------- |
| Always on       | The whole time Caldash is in the foreground (`FLAG_KEEP_SCREEN_ON`).                                     |
| Smart (default) | From 30 minutes before an event until 30 minutes after it ends, and for 30 minutes after the last touch. |
| Battery saver   | From 1 minute before an event until 1 minute after it ends, and for 2 minutes after the last touch.      |

All-day events are ignored. Otherwise the screen would stay on all day.

To turn the screen on, Caldash sets an exact alarm (`USE_EXACT_ALARM`) for the next wake-up time. The alarm uses a wake lock with `ACQUIRE_CAUSES_WAKEUP`, and the activity is set to `turnScreenOn` and `showWhenLocked`. On Android 14 and later, the user may need to allow **Turn screen on** under _Settings → Apps → Special app access_.

To turn the screen off, Android needs device admin permission. Turn on **Let Caldash turn the screen off** in the settings to call `DevicePolicyManager.lockNow()`. Without device admin permission, Caldash only releases keep-screen-on, and the system screen timeout turns the screen off.

## Android automation

An Android automation app can send a broadcast intent to the `net.ramadas.caldash`
package with one of these actions. No extras or HTTP endpoint are needed. The
receiver is exported, so other apps installed on the device can also send these actions.
Caldash ignores them (and only logs them) until **Allow automation (Home / Away)** is
turned on under Screen control in the settings. It is off by default. Away can only be
left with `ACTION_HOME`, so turning the setting off also leaves Away.

| Action | Effect |
| --- | --- |
| `net.ramadas.caldash.ACTION_AWAY` | Turns off the screen (subject to the device admin permission above) and pauses scheduled wake-ups and event reminders until Home. |
| `net.ramadas.caldash.ACTION_HOME` | Resumes the normal screen schedule and event reminders. Wakes the screen if the schedule says it should be on. |
| `net.ramadas.caldash.ACTION_TASK_REMINDERS` | Shows overdue incomplete tasks from the selected task lists, wakes the screen, and plays the selected reminder sound once. The popup closes after 30 minutes, when the next event reminder appears, or when dismissed. The action does nothing while away or during Do Not Disturb. |

For example, in a Home Assistant automation targeting the tablet's Android companion app:

```yaml
action: notify.mobile_app_your_tablet
data:
  message: command_broadcast_intent
  data:
    intent_package_name: net.ramadas.caldash
    intent_action: net.ramadas.caldash.ACTION_AWAY
```

To test from a connected Android development machine:

```sh
adb shell am broadcast -n net.ramadas.caldash/.system.IntegrationReceiver -a net.ramadas.caldash.ACTION_AWAY
```

## Project layout

```text
android/app/src/main/java/net/ramadas/caldash/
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

## Release and publishing

Google Play uses Play App Signing. Caldash is signed with a PKCS#12 upload key (alias `upload`), and Google re-signs the app with the app signing key. The same lookup as the weather settings applies: `android/local.properties` (git-ignored), a Gradle property (`-P` or `android/gradle.properties`), or an environment variable. Dots become underscores, and a capital letter inside a word gains an underscore (`caldash.signing.storeFile` is `CALDASH_SIGNING_STORE_FILE`, `caldash.play.serviceAccountFile` is `CALDASH_PLAY_SERVICE_ACCOUNT_FILE`). The older name without those extra underscores is still accepted.

```properties
caldash.signing.storeFile=/path/to/upload-key.p12
caldash.signing.storePassword=YOUR_STORE_PASSWORD
caldash.signing.keyAlias=upload
caldash.signing.keyPassword=YOUR_KEY_PASSWORD
caldash.play.serviceAccountFile=/path/to/play-service-account.json
```

Relative paths for the keystore and Play service-account file are resolved from the Gradle app module, now `android/app/`, not from the directory containing `local.properties`. When migrating an existing checkout, update the relative paths, move the credential files to match them, or use absolute paths.

If the four signing properties are absent, `bundleRelease` still assembles an unsigned bundle, so a development machine can build a release without the upload key. Do not commit the keystore or the service-account JSON. `*.p12` and `*.jks` are git-ignored.

[Gradle Play Publisher](https://github.com/Triple-T/gradle-play-publisher) 4.1.2 publishes the app. It supports Android Gradle Plugin 9 and Gradle 9. A local `publishBundle` uses the `internal` track unless you pass `--track`. The publish workflow uploads to open testing (`beta`). Publishing uploads an Android App Bundle. Store listing text lives in `android/app/src/main/play/` (default language `en-GB`, matching the listing already on Play). Graphics folders are intentionally absent. Release notes for each upload are `en-GB/default.txt` and `de-DE/default.txt` under `android/app/src/main/play/release-notes/` (Play's limit is 500 characters). Replace those files for a release, or add `<track>.txt` (for example `beta.txt`) when one track needs different notes. Open testing uses `beta.txt` when that file exists, and `default.txt` otherwise.

When `caldash.play.serviceAccountFile` is set, `resolutionStrategy` is `AUTO`. Publishing then sets `versionCode` to one higher than the highest code already on any track, so each upload is newer than what Play has. That replaces the git `versionCode` for the upload. Without the service account, `bundleRelease` keeps the git `versionCode` (the first-parent commit count, or `caldash.versionCode`) and does not call Play. The publish workflow checks out full history, because a shallow clone cannot compute that count, and it sets the service-account secret, so a master publish uses `AUTO`.

R8 minification is on for release. AGP packs `mapping.txt` into the bundle, and Play reads that mapping when the bundle is published. GPP does not upload a separate mapping file for an app bundle.

From the repository root:

```sh
cd android
./gradlew :app:bundleRelease     # build the AAB (app/build/outputs/bundle/release)
./gradlew :app:publishBundle     # local upload to internal; CI uses --track beta
./gradlew :app:publishListing    # upload the text listing under app/src/main/play
./gradlew :app:promoteArtifact   # e.g. --from-track internal --promote-track beta
```

For a new app, the first AAB has to be uploaded manually in Play Console. The Play Developer API cannot register an app that has never had an artifact. After that, Gradle can publish once a service account with access to the app is invited in Play Console.

A push to `master` that changes `android/**` or `.github/workflows/publish.yml` runs `.github/workflows/publish.yml` on JDK 21. Doc-only and iOS-only pushes do not. The workflow runs `:app:testDebugUnitTest`, then publishes a signed bundle to open testing (`beta`). After an open-testing upload succeeds, it pushes an annotated tag `v<versionName>-<versionCode>`, for example `v1.3.26346-21` (`versionName` `1.<featureCount>.<YY><DDD>` from the HEAD commit date, `versionCode` the first-parent commit count). The tag job's token has `contents: write` so that push is allowed. The tag names the commit. Play's uploaded `versionCode` may be higher because of `AUTO`. The tag is not created when the upload fails, and an existing tag is not moved. A manual upload to `internal`, `alpha` or `production` does not create this tag, so it does not block the open-testing upload. `v1.0.26344` is the previous tag and is left as it is.

Pushing a tag does not run the workflow, so the tag push does not publish again. Master publishes run one at a time. An in-progress run finishes; if several pushes are waiting, the newest one runs after it and the skipped commits are not uploaded. A manual run from another branch does not join that queue. Re-running an older master push is skipped when a newer master commit already has an open-testing tag.

`workflow_dispatch` runs the same publish and can target `internal`, `alpha`, `beta` or `production`. It defaults to `beta`. It only runs from `master`: a run from another branch fails before building, because that branch's commit count could give a master commit's tag. A manual run of a commit that already has its tag publishes again and does not move the tag. The workflow reads these repository secrets, and none of them belong in the repo:

| Secret | Use |
| --- | --- |
| `CALDASH_UPLOAD_KEYSTORE_BASE64` | Base64 of the PKCS#12 upload key |
| `CALDASH_UPLOAD_STORE_PASSWORD` | Keystore password |
| `CALDASH_UPLOAD_KEY_PASSWORD` | Key password (alias `upload`) |
| `CALDASH_PLAY_SERVICE_ACCOUNT_JSON` | Play Developer API service-account JSON |
| `CALDASH_WEATHER_URL` | Weather service URL baked into the release |
| `CALDASH_WEATHER_CLIENT_ID` | Weather client id |
| `CALDASH_WEATHER_KEY` | Weather signing key |

## Known limitations

- Google Tasks supports one connected Google account.

## License

Caldash is licensed under the [GNU Affero General Public License, version 3](LICENSE).
