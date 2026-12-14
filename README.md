# Cup 'n Log ☕

A free, open-source coffee cupping app (Android today, built on a shared Compose Multiplatform codebase with iOS support in progress) that guides you through a **coffee cupping session**, step by step, with timers.

## What it does

### Set up and run a session

- Start a timer immediately, or set up a cupping with 1–8 coffees and a cup
  size. Cup 'n Log calculates the coffee amount from the SCA ratio of 8.25 g
  per 150 ml.
- Give coffees names, labels, and colors, or make the session blind. Setups
  can be saved for later; completed sessions appear in History.
- Before the timer starts, optionally shuffle blind cups and expand **Dry aroma**
  to rate each cup's dry-ground aroma intensity (1–10) and pick Coffee Taster's
  Flavour Wheel descriptors. Dry Aroma is separate from the brewed aroma score.
- Follow the guided timeline for pouring, breaking the crust, cleaning the
  cups, and tasting. The timer starts at 0:00 when water first hits the
  grounds. Chimes and vibration can be configured in Settings.

### Rate and share

- Rate each cup's aroma, flavor, mouthfeel, aftertaste, acidity, and sweetness
  from 1–10 (by cup or by category) and tag optional SCA/WCR quality
  descriptors — including a searchable 3-tier Coffee Taster's Flavour Wheel for
  dry aroma, brewed aroma, and flavor, plus structured quality chips for
  mouthfeel, aftertaste, acidity, and sweetness. Overall is a separate manual
  score.
- In a blind session, coffees stay identified by cup position until the
  reveal. For group cuppings, share a setup by QR code or app link, collect
  participants' ratings and quality descriptors over Nearby Connections
  (Android) or QR/text code, then share the merged group results. Imports and
  merges require confirmation.
- Browse planned setups and completed sessions in History. Review individual
  ratings, quality descriptors, and group consensus tags (`×N`), or remove
  sessions you no longer need. Settings shows the installed version and build
  number and controls chime, vibration, and your display name.

## The cupping timeline used (0:00 = first water hits the grounds)

| Time | Step |
|---|---|
| 0:00 → 4:00 | Fill the cups and let steep (crust forms, don't touch) |
| 4:00 → 6:00 | Break the crust (3 pushes with a spoon, smell the aromas), then grounds settle |
| 6:00 → 8:00 | Clean the top of the cup (skim foam & floaters, then cool to ~70 °C) |
| 8:00 → 15:00 | First cupping round (slurp; flavour, acidity, body) |
| 15:00 → 22:00 | Second cupping round (taste as cups cool; sweetness opens up) |
| 22:00 → 30:00 | Optional third cupping round (near room temperature; optional) |
| Done | Cupping complete — identify the coffees |

Timers follow the [SCA cupping protocol](https://sca.coffee/research/cupping-protocol): water at ~93 °C, a 4-minute undisturbed steep, the crust broken at the 4-minute mark, tasting starting ~8 min after the pour at ~70 °C, and further passes as the cups cool. See also [Gota's summary of the SCA protocol](https://gota.cafe/en/learn/cupping/sca-protocol) and [Conscious Cup's step table](https://consciouscup.com/pages/brew-methods/cupping).

## Tech stack

- **Kotlin Multiplatform + Compose Multiplatform** (Material 3) in `:shared`,
  with a thin Android entry module (`:app`) and a SwiftUI iOS host (`iosApp/`,
  port in progress)
- AndroidX Lifecycle ViewModel + coroutines for the timers
- `kotlinx-serialization-json` (DOM API, no serialization compiler plugin)
  persisted in AndroidX DataStore on Android and `NSUserDefaults` on iOS
- No backend: sessions stay on-device unless you choose to share them directly
  with participants. Nearby Connections supports local wireless ratings
  exchange on Android; QR codes, app links, and text codes provide a fallback.
- **AGP 9.3.1** with built-in Kotlin support (no `kotlin-android` plugin),
  Kotlin 2.4.21, Compose Multiplatform 1.12.2, Gradle 9.6.0, `compileSdk 37`,
  `minSdk 26`

## Building

Requirements: **JDK 17**, an **Android SDK (API 37)**, and a recent **Android Studio** supporting AGP 9.3+.

1. Open this folder in Android Studio → let it sync (it downloads Gradle 9.6.0 via `gradle/wrapper/gradle-wrapper.properties`).
2. Run the `app` configuration on a device/emulator.

From the command line (using the committed Gradle wrapper, or an installed Gradle 9.6.0):

```bash
./gradlew :app:assembleDebug
./gradlew :shared:testAndroidHostTest   # runs the common unit test suite
```

> The Gradle wrapper (`gradlew` + `gradle/wrapper/*`) **is committed** (Windows: `gradlew.bat`). It keeps local builds, CI, and the F-Droid buildserver on the same Gradle 9.6.0.

For the in-progress iOS target:

```bash
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
```

Framework linking and running the SwiftUI host (`iosApp/iosApp.xcodeproj`) require macOS with Xcode — open `iosApp/iosApp.xcodeproj`, select your Apple Development Team under Signing & Capabilities, and run.

## Roadmap

- Native iOS group sharing (QR scan/render, share sheet, Universal Links, and ratings exchange)
- Screen to freely walk the timeline while keeping the session alive mid-cupping (wizard re-entry)
- Localisation (English UI today)

## Contributing

Issues and PRs are welcome — the codebase is intentionally small:

- `:shared` — all common domain logic (`shared/src/commonMain/kotlin/app/cupnlog/data/`), one file per screen (`shared/src/commonMain/kotlin/app/cupnlog/ui/`), platform actuals (`androidMain` / `iosMain`), and the `kotlin.test` unit test suite (`shared/src/commonTest/kotlin/app/cupnlog/`).
- `:app` — thin Android entry point (`MainActivity`, `CupnlogApplication`, manifest, launcher resources).
- `iosApp/` — SwiftUI host for iOS.

## License

[MIT](LICENSE) — © 2026 Arthur
