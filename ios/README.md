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

To run the same unit tests on macOS or Linux without Apple frameworks, install Swift 6.2 or newer and run `swift test` from `ios/`. The **iOS Simulator** GitHub Actions workflow generates the project, builds the app and runs the tests with Xcode.

## Device setup

Add accounts in Apple Settings and enable Calendars or Reminders sync there. Then grant Caldash full access to the relevant store and choose sources in Caldash Settings. Caldash lists available calendars and Reminders lists in Settings, reads events and reminders only from the sources selected in Settings, and does not ask for direct access to your Google account. Calendar editing and Reminders completion are disabled by default and require a writable source.

For weather, create the ignored `ios/Weather.local.xcconfig` file:

```xcconfig
CALDASH_WEATHER_URL = https:/$()/your-weather-service.example
CALDASH_WEATHER_CLIENT_ID = YOUR_CLIENT_ID
CALDASH_WEATHER_KEY = YOUR_CLIENT_TOKEN
```

Use the existing multiweather service. The URL must be HTTPS; the `$()` prevents Xcode’s config parser from treating `//` as a comment. The app signs requests and sends coordinates rounded to two decimal places. The bundled client token can be extracted from the app; use a dedicated, least-privilege client credential, not a server secret, and do not commit the local file.

For the App Store, configure a non-consumable in-app purchase named `caldash_pro` in App Store Connect. StoreKit verifies ownership, displays the local App Store price, and restores purchases. The seven-day trial uses the verified App Store app transaction date; simulator and sideloaded builds without a verified transaction use the free tier.

## Platform parity

| Android feature | iOS/iPadOS equivalent |
| --- | --- |
| Device calendars, colours and filters | EventKit calendars for device-configured accounts; colour overrides, holiday ordering and dashboard label toggles |
| Split Caldash, Month, Next days, Schedule, Per calendar | All five views, an adaptive compact layout, period navigation and rollover after the final event |
| Google Tasks and OpenTasks | Apple Reminders lists through EventKit, including due-date horizon, overdue markers, optional calendar placement, and completion on writable lists |
| Event and task detail popups and editing | SwiftUI detail sheets and Apple’s EventKit event editor; optional device Reminders completion |
| Glass, Material, Starlight, Paper | Default Liquid Glass, Classic (opaque iOS grouped surfaces) instead of Material, Starlight (rounded type, solid chips) and Paper (ink outlines, grain, no animation); Settings stays Glass |
| Dashboard spacing, type size, clock and auto-hide settings | Available, with a Reduce Motion override and locale-aware dates/times |
| Event countdown popup, sound and do not disturb | Foreground alerts, five sounds and quiet hours; optional system notifications for the next scheduled alerts, subject to iOS Focus and delivery limits |
| Always on, Smart, Battery saver | Foreground idle-timer controls using the same event and touch windows |
| Current conditions and six-day forecast | Signed multiweather requests with coarse location, cache and Celsius/Fahrenheit; build-time configuration required |
| Free tier, PRO and trial | One calendar and one list on the free tier; StoreKit non-consumable and verified App Store acquisition date for the trial |

Not carried over: launcher, app drawer, Android immersive controls, landscape lock, direct Google Tasks OAuth and OpenTasks, forcing individual calendars to sync, waking or locking the device, and permanent cleanup of completed reminders (EventKit does not expose the subtask hierarchy needed to preserve Android’s deletion safeguard). The initial iOS interface is in English; dates, times and numbers respect the device locale.
