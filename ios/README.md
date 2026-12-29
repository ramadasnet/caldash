# Caldash for iPad and iPhone

Caldash is one native SwiftUI app for iPadOS and iOS 26 or newer. The large layout pairs a month grid with an agenda or tasks. Narrow windows and iPhone use a panel switcher. Glass is the default dashboard theme and always styles Caldash Settings.

## Build and run

On a Mac with the current stable Xcode (26 or newer) and an iOS simulator runtime installed:

```sh
cd ios
brew install xcodegen
xcodegen generate
open Caldash.xcodeproj
```

Select the Caldash scheme and an iPad or iPhone simulator in Xcode. Select a development team in **Signing & Capabilities** (or set `DEVELOPMENT_TEAM`) to run on a device. The generated project is intentionally not tracked; run XcodeGen again when the file layout or project settings change.

To run the same unit tests on macOS or Linux without Apple frameworks, install Swift 6.2 or newer and run `swift test` from `ios/`. The **iOS Simulator** GitHub Actions workflow generates the project, builds the app and runs the tests with Xcode, including the UI tests in `LifecycleTests/`: cold launches through `caldash://` links, links opened while a sheet is up, and trips to the background. They use the demo mode described under [App Store screenshots](#app-store-screenshots).

## Device setup

Add accounts in Apple Settings and enable Calendars or Reminders sync there. Then grant Caldash full access to the relevant store and choose sources in Caldash Settings. Caldash lists available calendars and Reminders lists in Settings, reads events and reminders only from the sources selected in Settings, and does not ask for direct access to your Google account. Calendar editing and Reminders completion are disabled by default and require a writable source.

Weather uses Apple WeatherKit, so there is no service URL or key to configure. The app ID needs the WeatherKit capability, which requires a paid Apple Developer Program membership: `project.yml` adds the entitlement and Xcode's automatic signing enables it, and the WeatherKit app service must also be checked for the app ID under **Certificates, Identifiers & Profiles → Identifiers** (it can take about 30 minutes to start working). Caldash sends WeatherKit coordinates rounded to two decimal places and shows the Apple Weather mark and data sources link in the Weather settings, as WeatherKit requires.

## Caldash PRO and the free trial

The free tier shows one calendar and one Reminders list, without weather. PRO unlocks every calendar and list, plus weather. App Store Review Guideline 3.1.1 lets an app without subscriptions offer a time-based free trial only as a free non-consumable in-app purchase, so create both of these in App Store Connect under **Monetization → In-App Purchases**:

| Product ID | Type | Reference name | Display name | Price |
| --- | --- | --- | --- | --- |
| `caldash_pro` | Non-Consumable | Caldash PRO | Caldash PRO | Paid, one-time (2.99 EUR on Android) |
| `caldash_trial` | Non-Consumable | 30-day Trial | 30-day Trial | Free (price 0) |

Leave Family Sharing off for `caldash_trial`. Submit both purchases for review with the first app version.

The user starts the trial by "buying" `caldash_trial` on the Caldash PRO screen, which is opened from Settings. Before it starts, that screen states the 30-day length, that the trial costs nothing and ends on its own, what stops working when it ends (back to one calendar and one Reminders list, without weather) and the local price of the one-time PRO purchase. The trial runs for 30 days from the verified purchase date of that transaction, so restoring purchases on another device keeps the original end date. PRO is unlocked while the user owns `caldash_pro`, or owns `caldash_trial` and those 30 days have not passed. StoreKit verifies both transactions, and **Restore purchases** restores both. The rules live in `Caldash/Core/ProStatus.swift`.

`Caldash.storekit` holds both products for local testing: the Caldash scheme's Run action uses it, so purchases in the simulator go through Xcode's StoreKit test environment, not the App Store. Debug builds also have a **Simulate PRO** switch in Settings.

## TestFlight upload

The **Upload to TestFlight** workflow (`.github/workflows/testflight.yml`) archives the app and uploads it to App Store Connect. Run it manually from the Actions tab on `master`; it refuses other branches. The version is `1.<ISO year>.<ISO week><weekday>` of the HEAD commit date and the build number is the first-parent commit count, so a rerun of the same commit is rejected by App Store Connect as a duplicate build.

One-time setup:

1. In App Store Connect, create the app with the bundle ID `net.ramadas.caldash` (register the ID with the WeatherKit capability under **Certificates, Identifiers & Profiles** first) and the two in-app purchases above.
2. Under **Users and Access → Integrations → App Store Connect API**, create a team key with the **Admin** role, which automatic signing needs to create certificates and profiles. Download the `.p8` file; it can be downloaded only once.
3. Add these repository secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
| --- | --- |
| `APPLE_TEAM_ID` | The 10-character Team ID from the Apple Developer membership page |
| `APP_STORE_CONNECT_KEY_ID` | The API key's key ID |
| `APP_STORE_CONNECT_ISSUER_ID` | The issuer ID shown above the API keys |
| `APP_STORE_CONNECT_KEY_P8` | The full text of `AuthKey_<KEY_ID>.p8`, including the BEGIN and END lines |

The workflow writes the key to a temporary file and deletes it when the job ends. The app declares `ITSAppUsesNonExemptEncryption` = NO and ships a privacy manifest (`Caldash/PrivacyInfo.xcprivacy`) with no tracking and no collected data, so the App Privacy answer in App Store Connect is **Data Not Collected**.

## App Store screenshots

The **App Store screenshots** workflow (`.github/workflows/screenshots.yml`) runs the `CaldashScreenshots` scheme's UI tests on a 6.9-inch iPhone (portrait, 1320 × 2868) and a 13-inch iPad (landscape, 2752 × 2064) and uploads the PNGs as artifacts. Run it from the Actions tab; it also runs when `UITests/` or the workflow change.

The tests launch debug builds with `-CaldashDemo`, which shows sample calendars, reminders and weather instead of the device's data and doesn't save settings. `-CaldashDemoPage`, `-CaldashDemoTheme` and `-CaldashDemoAppearance` pick the view, theme and appearance (for example `-CaldashDemoPage schedule`), `-CaldashDemoAutomation YES` allows Home and Away links, and `-CaldashDemoPaywall` opens the Caldash PRO screen on the free tier with a sample price, because UI tests can't serve StoreKit test products to the app. Add the same arguments to the scheme in Xcode to try them in the simulator.

## Apple Shortcuts and URL automation

In Shortcuts on the iPad or iPhone running Caldash, look for the Caldash actions below.
You can use them in a personal automation or call the matching URL with Shortcuts'
**Open URLs** action. There is no HTTP endpoint.

| Caldash action | URL | Effect |
| --- | --- | --- |
| **No One Is Home** | `caldash://away` | Clears reminder popups, pauses Caldash event notifications, and lets iOS Auto-Lock turn off the display. Away is remembered across launches. |
| **Someone Arrived Home** | `caldash://home` | Restores the normal screen and notification schedules without replaying reminders missed while away. |
| **Show Overdue Tasks** | `caldash://task-reminders` | Opens Caldash and shows incomplete overdue tasks from the selected Reminders lists. It plays the selected sound once and closes after 30 minutes, at the next event reminder, or when dismissed. Does nothing if away, during Caldash quiet hours, or when nothing is overdue. |

Any app or website can open these URLs, so Caldash ignores `caldash://away` and
`caldash://home` until **Allow automation (Home / Away)** is turned on under
Appearance & display in the settings. It is off by default. The Shortcuts actions
and `caldash://task-reminders` work without it.

These actions run on the iPad or iPhone with Caldash installed, not directly on a
HomeKit hub. The Away and Home Shortcuts actions don't need to open Caldash; the
URLs and Show Overdue Tasks do. iOS controls when the display locks and whether
an automation may open the app while locked. Caldash cannot force the screen
off, wake it, or unlock it. Choose an Auto-Lock interval other than **Never**
in Apple Settings if you want the display to turn off while away.

## Platform parity

| Android feature | iOS/iPadOS equivalent |
| --- | --- |
| Device calendars, colours and filters | EventKit calendars for device-configured accounts; colour overrides, holiday ordering and dashboard label toggles |
| Split Caldash, Month, Next days, Schedule, Per calendar | All five views, an adaptive compact layout, period navigation and rollover after the final event |
| Google Tasks and OpenTasks | Apple Reminders lists through EventKit, including due-date horizon, overdue markers, optional calendar placement, and completion on writable lists |
| Event and task detail popups and editing | SwiftUI detail sheets and Apple’s EventKit event editor; optional device Reminders completion |
| Glass, Material, Starlight, Paper | Default Liquid Glass, Classic (opaque iOS grouped surfaces) instead of Material, Starlight (rounded type, solid chips) and Paper (ink outlines, grain, no animation); Settings stays Glass |
| Dashboard spacing, type size, clock and auto-hide settings | Available, with a Reduce Motion override and locale-aware dates/times |
| Event countdown popup, sound and do not disturb | Foreground alerts, ten sounds and quiet hours, each overridable per calendar; optional system notifications for the next scheduled alerts, subject to iOS Focus and delivery limits |
| Always on, Smart, Battery saver | Foreground idle-timer controls using the same event and touch windows |
| Current conditions and six-day forecast | Apple WeatherKit with coarse location, cache, Celsius/Fahrenheit and Apple Weather attribution |
| Free tier, PRO and trial | One calendar and one list on the free tier; StoreKit non-consumable for PRO and a free "30-day Trial" non-consumable the user starts, instead of a trial from install |

Not carried over: launcher, app drawer, Android immersive controls, landscape lock, direct Google Tasks OAuth and OpenTasks, forcing individual calendars to sync, waking or locking the device, and permanent cleanup of completed reminders (EventKit does not expose the subtask hierarchy needed to preserve Android’s deletion safeguard). The initial iOS interface is in English; dates, times and numbers respect the device locale.
