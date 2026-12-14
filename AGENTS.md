# AGENTS.md

## Build & test

- The Gradle **wrapper is committed** (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`, Gradle 9.6.0), so `./gradlew :app:assembleDebug` (Windows: `gradlew.bat`) works with JDK 17 and an Android SDK (`compileSdk 37`, via `ANDROID_HOME` or `local.properties`). An installed `gradle` 9.6.0 works too.
- CI (`.github/workflows/build.yml`) installs JDK 17 (Temurin) + Android SDK (`platforms;android-37.0`) + Gradle 9.6.0, then runs:
  - `gradle :app:assembleDebug --stacktrace`
  - `gradle :shared:testAndroidHostTest --stacktrace`
- Unit tests (`kotlin.test`, `shared/src/commonTest/kotlin/app/cupnlog/`, 112 tests total): `CuppingMathTest`,
  `CupColorsTest`, `HistoryCodecTest`, `BlindRedactionTest`, `PlanConversionTest`,
  `CupMatchTest`, `CupRatingTest`, `SensoryLexiconTest`, `ShareCodecTest`,
  `RatingAverageTest`, `RatingMergeTest`. A single class can be selected with
  `./gradlew :shared:testAndroidHostTest --tests "app.cupnlog.CuppingMathTest"`.
  iOS compilation checks: `./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64` (klib only — framework linking and `:shared:iosSimulatorArm64Test` need macOS + Xcode).
- **Device testing is the user's, not the agent's (2026-12-12):** never drive the
  user's physical device via adb beyond installing — build the APK and push it
  (`adb install`, uninstalling first only on signature mismatch with the user's
  OK), then hand over; do not launch, screenshot, tap, or otherwise try to test
  on the real device. If automated/manual verification on Android is needed, use
  an Android emulator (e.g., `cofcup_test` AVD) instead.

## Toolchain quirks

- **AGP 9.3.1 / Gradle 9.6.0 / compileSdk 37 / built-in Kotlin**: there is intentionally **no `org.jetbrains.kotlin.android` plugin** anywhere. Do not add it — KGP-android requires opting out of the new DSL (`android.builtInKotlin=false` + `android.newDsl=false`) and would break sync. AGP is pinned to **9.3.1** (downgraded from 9.5.1 during the KMP port) because Kotlin 2.4.21's KMP plugin officially supports AGP only up to 9.3.1.
- The Compose compiler **must** stay explicitly applied (`libs.plugins.compose.compiler`, `org.jetbrains.kotlin.plugin.compose`), and its version tracks `kotlin` (`2.4.21` in `gradle/libs.versions.toml`) so it moves together with any Kotlin version change.
- All versions live in `gradle/libs.versions.toml`. Compose in `:shared` comes from JetBrains Compose Multiplatform (`org.jetbrains.compose.*`, plugin `1.12.2`, Material 3 `1.12.0-alpha03`, `material-icons-extended` `1.7.3`; no Compose BOM in `:shared`). ZXing is split on purpose: `com.google.zxing:core` (pure Java, QR `BitMatrix` → `Bitmap`, no camera deps) for generation and `com.journeyapps:zxing-android-embedded` (own surface, handles the `CAMERA` runtime permission) for the in-app scanner — both Android-only (`:shared` `androidMain`).

## Compose Multiplatform architecture

- Modules (merged to `main` in v0.4.0):
  - `:shared` (KMP + CMP: `org.jetbrains.kotlin.multiplatform` + `com.android.kotlin.multiplatform.library` + `org.jetbrains.compose`, targets `android` + `iosArm64` + `iosSimulatorArm64` static framework `shared`).
  - `:app` (thin Android entry: `MainActivity` / `CupnlogApplication` / manifest / launcher resources — kept named `:app` so `:app:assembleDebug`, CI, and F-Droid keep working).
  - `iosApp/` (SwiftUI host sources `iOSApp.swift`, `ContentView.swift`, `Info.plist`, `PrivacyInfo.xcprivacy`, `Assets.xcassets` with 1024×1024 `AppIcon`, `Resources/step_ding.wav`, and committed `iosApp.xcodeproj` wired to `:shared:embedAndSignAppleFrameworkForXcode`).
- All screens and domain logic live in `shared/src/commonMain/kotlin/app/cupnlog/`. Platform services use `expect`/`actual` or interfaces with platform implementations:
  - `data/Platform.kt` (`nowEpochMs`, `formatEpochDateTime`, `zlibDeflate`, `zlibInflateCapped`; common helpers `monotonicNowMs`, `randomUuidString`, `roundToHundredths`, `formatFixed2`).
  - `data/CuppingRepository.kt` (interface; Android = `AndroidCuppingRepository` on DataStore, iOS = `IosCuppingRepository` on `NSUserDefaults` with the same keys).
  - `data/NearbyExchange.kt` (interface + `rememberNearbyExchange` / `nearbyRuntimePermissions` expects; Android = `AndroidNearbyExchange` wrapping Nearby Connections, iOS reports unavailable).
  - `ui/PlatformUi.kt` (`platformSupportsSetupSharing`, `platformSupportsRatingsExchange`, `PlatformBackHandler`, `rememberStepEffects`, `PlatformKeepScreenOn`, `PlatformQrImage`, `rememberShareActions`, `PlatformAppIcon`, `rememberPlatformVersionInfo`, `PlatformCameraPreview`, `rememberPlatformPermissionsLauncher`, `rememberArePermissionsGranted`, `platformDialogProperties`).
  - `ui/theme/Theme.kt` (`platformColorScheme` expect).
- Common replacements that must stay byte/behaviour-compatible across platforms and older Android releases:
  - JSON codecs (`HistoryCodec`, `ShareCodec`) use `kotlinx-serialization-json`'s DOM API (`Json.parseToJsonElement` / `buildJsonObject`, **no** serialization compiler plugin) with the same wire format as the old `org.json` code — histories and share codes stay interchangeable.
  - `zlib` + base64url envelope (Android `java.util.zip` `BEST_COMPRESSION` ≡ iOS `zlib` `Z_BEST_COMPRESSION` / level 9).
  - Exact-binary `round2` (`data/Platform.kt` `roundToHundredths`, replicates `BigDecimal(Double)` half-up without `java.math`).
  - Monotonic timer via `TimeSource.Monotonic` (`monotonicNowMs()`).
- iOS v1.0 scope (solo cupping): native chimes (`AVAudioPlayer` over bundled `step_ding.wav`), haptics (`UINotificationFeedbackGenerator`), `NSBundle` version info, matching vector `PlatformAppIcon`, `NSUserDefaults` persistence (`PrivacyInfo.xcprivacy` declares `CA92.1`), and `idleTimerDisabled` keep-screen-on are implemented. Group setup sharing and ratings exchange are gated off on iOS via `platformSupportsSetupSharing = false` and `platformSupportsRatingsExchange = false` (`true` on Android) until native iOS QR render/scan, share sheet, deep links, and wireless exchange land. `MainViewController` in `:shared` `iosMain` is the entry point (`MainViewControllerKt.MainViewController()` in Swift).
- When Android-specific behaviour must change, change the `androidMain` actual — `commonMain` code paths are shared with iOS.

## Domain invariants — cupping maths

- Every displayed amount must come from `data/CuppingMath.kt` (SCA ratio 8.25 g / 150 ml = 0.055 g/ml; water = cups × cup size). Don't recompute inline in UI.
- Rounding is **two decimals, half-up** (`round2`), per user decision. Do not change precision without asking. (`roundToHundredths` in `data/Platform.kt` replicates `BigDecimal(Double).setScale(2, HALF_UP)` exactly in common code; `RatingAverages` uses exact integer hundredths.)
- Unit tests in `CuppingMathTest.kt` encode exact rounded values. When adding tests, note `roundToHundredths` (like `BigDecimal(Double)`) uses the exact binary value — e.g. `8.255` is not representable and rounds *down*; use representable cases (8.25, 13.75) or deltas.
- The setup screen and the pre-pour preparation screen must **not** show a "Coffee total / total to grind" line — the user removed it on purpose (twice). The "Coffee total" line on the past-session detail screen was removed later too (2026-11); no screen shows a coffee total anymore — don't reintroduce it without asking.

## Cupping timeline & session rules

- `0:00` in `data/CuppingTimeline.kt` = the moment water first hits the grounds; the user starts the timer itself ("Start cupping" then big Start on the live screen). Step windows are in seconds in that file — keep edits there, not in the screens.
- A session is saved to history **only** when the Done step is reached (`onCuppingComplete`); leaving earlier discards it. A run without a saved setup behind it gets a fresh `UUID`; a run from a planned setup reuses that row's id (converted in place, see Persistence below).
- "Start Cupping" on Home runs the timer with no cups (`cupCount = 0`); such a session is stored in history as an **Empty Cupping Session**. Back from an unstarted session (or confirmed "End & discard") always lands on Home.
- The live timer increments `extraOffsetMs` on skip; elapsed time = `monotonicNowMs() - startedAt + extraOffsetMs` (backed by `TimeSource.Monotonic` in `data/Platform.kt`). Keep this model when touching timers.
- Step chimes fire only when the **timer itself** enters a new step (`stepChimes` flow → sound + optional vibration in `SessionShell`); skipped steps stay silent (`announcedStepStartSec` guards it). Sound and vibration setting changes take effect during the active session. Don't chime on skip.
- The pre-timer screen is the optional preparation stage. Dry aroma is a separate 1–10 intensity score + optional Flavour Wheel descriptors on `CupRating`, saved/shared with the session; it is entered before timing and does not replace brewed Aroma. Preparation state is ViewModel-only and is discarded with an abandoned unstarted session. Keep timer `0:00` at the first pour.
- Every scored attribute except strictly manual Overall carries optional structured SCA 103-2024 / WCR quality descriptors (`CupRating.descriptors`, validated against `data/SensoryLexicon.kt` and capped at `MAX_DESCRIPTORS_PER_FIELD = 12`). Free-text notes and the `share_notes` toggle were removed; shared rating records always include selected descriptor IDs (`q` in `ShareCodec`, `descriptors` in `HistoryCodec`). Existing payloads without `da` or `q` decode cleanly, and legacy free-text `notes` keys are ignored.

## Blind tasting rules

- In a blind session the **only** visible identity is the cup's left-to-right position ("Cup 1…N"). Names, colours and labels are private metadata — keep them out of labels, content descriptions and instruction copy on every pre-reveal surface, including Preparation. `data/Blind.kt` is the only route through which blind surfaces render cup identity; use its helpers (`blindedByPosition()`, `BlindCupDisplay`).
- End-of-session identification (`data/CupMatch.kt`) is available on both the host's own blind session and each guest's joined blind copy: assign each cup position the label that was under it; confirming a complete bijection reorders the coffees so position and identity agree, then reveals locally. A confirmed `group_results` reveal can also reveal an unidentified joined copy. If the guest already identified locally, preserve that local mapping when results arrive. `revealedAtMs` is stamped exactly once — a later re-match only re-permutes.
- Shared blind setups (`ShareCodec`) carry the **full coffee identities** so guests can identify their own copy and the host can later include the reveal mapping in `group_results`; the joiner's copy stays blind because `kind` marks the row blind, not because data is withheld. Don't "fix" this back to position-only payloads.

## Share / join (QR & links)

- `data/ShareCodec.kt` encodes everything moved between devices. The QR encodes an **https App Link whose query string is the whole payload** (`https://arthurdehgan.github.io/cupnlog/cofcup/i?v=1&d=base64url(deflate(json))`) — no backend; treat that as a hard design decision. Static redirect pages and `assetlinks.json` live in `pages/` and deploy via `.github/workflows/pages.yml`.
- Three incoming forms decode identically everywhere: the https App Link, `cofcup://import?v=1&d=…`, and the bare `d=` code. All payloads are **untrusted**: strict version/kind checks, bounded sizes, decompression-bomb cap. Validation never auto-applies anything — every path needs a confirm step first.
- `kind` discriminates payloads: `"setup"` / `"blind_setup"` (host → guest), `"ratings"` (guest → host, one rater's own scores), `"group_results"` (host → guests, everyone's scores plus an optional blind reveal). No other kind exists; add one only by updating this list.
- QR/paste confirmations go through `ImportPreview`; wireless confirmations follow the same rule on their own screens (a card with Add/Skip, or "Add results to my session"). Never merge on arrival, on any transport.
- Nearby payloads must target the currently selected session on both host and guest screens; reject a different `sid` before showing a pending card or results confirmation. A blind `group_results` reveal mapping must have exactly `cupCount` entries; malformed partial mappings leave the session unchanged.
- A ratings re-submission replaces that rater's entire set, including when the new set is empty. `group_results` is a complete snapshot: replace all remote ratings while preserving this device's own ratings and descriptors.

## Persistence & UI structure

- History is a JSON array in **DataStore** on Android (`AndroidCuppingRepository`, store `cupnlog_store`, key `history_v1`) and **`NSUserDefaults`** on iOS (`IosCuppingRepository`, same keys), parsed with `kotlinx-serialization-json`'s DOM API (same wire format as the old `org.json` code); decode failures return an empty list; capped at 200 sessions (`MAX_STORED_SESSIONS`). The same store holds the chime toggles (`sound_on_next_step` on by default, `vibrate_on_next_step` off) and the profile (`my_id` — random UUID generated on first use, `my_name`). There is no Room/DB and no serialization compiler plugin — don't add either for this.
- The `my_name` Settings field must **not** bind straight to the repository flow: a disk round-trip per keystroke loses/reorders fast input ("Arthur" → "ruA"). It edits a VM-held synchronous `MutableStateFlow` (`_myName`, hydrated once at init; `setMyName` updates it immediately and persists in the background — live copy untrimmed, stored copy trimmed/capped at `MY_NAME_MAX_LENGTH`). Same pattern applies to any future text field bound to persisted state.
- The history list doubles as the **planned-setups store**: rows are `SessionStatus.PLANNED` or `DONE` in the same array. Running a planned setup converts that row **in place** on Done (same id/`createdAtMs`, status → DONE) via `plannedSessionId`/`savedSessionId` — it doesn't spawn a second row.
- Screens are one file per screen in `shared/src/commonMain/kotlin/app/cupnlog/ui/`, orchestrated by a single `CuppingViewModel` (`Screen` sealed interface + `handleBack()`); no navigation-compose dependency. `SessionShell` wraps live-session concerns (keep-screen-on, step chimes/vibration) across screen switches. Multi-step screens carry a `returnTo` so back stays sensible when opened from multiple places (`Settings`, `IdentifyCups`, `ShareSetup`, `ImportPreview`, `Scanner`, `CollectRatings`, `SendRatings`, `QrShare`). Settings is reachable from Home and the live-session screens (gear icon); Back returns to the screen it was opened from. Ratings has two entry modes (`BY_CUP` / `BY_CATEGORY`) that are session-scoped view-model state, never persisted; leaving Ratings after Done re-persists the edits.
- The QR block is reusable (`ui/ShareQrBlock.kt`: QR card + share-as-text + copy-link + bare code); `ShareSetupScreen` uses it directly, and `QrShareScreen` hosts it on demand as the Phase-4 QR fallback from `CollectRatingsScreen` / `SendRatingsScreen` so the wireless screens stay uncluttered. Phase-4 ratings exchange: `data/NearbyExchange.kt` (`AndroidNearbyExchange` wraps Nearby Connections, `P2P_STAR` for the host and its multiple guests), `data/RatingMerge.kt` (pure merge/reveal rules shared by every confirm path), `ui/CollectRatingsScreen.kt` (host), `ui/SendRatingsScreen.kt` (guest). Both sides accept in `onConnectionInitiated` — the initiator's `PayloadCallback` is registered there (play-services-nearby's `requestConnection` has no payload-callback parameter), so removing that accept breaks the guest's ability to receive the merged results.
- On Home the Android launcher icon (`PlatformAppIcon` in `PlatformAndroidUi.kt`) is rendered via `AndroidView` + `ImageView` looking up `mipmap/ic_launcher` by name: `painterResource()` would **crash** on the adaptive `mipmap` icon (this exact crash was fixed once — don't revert it).
- Manifest (`app/src/main/AndroidManifest.xml`): portrait-locked `singleTask` activity; deep links `cofcup://import` and the `autoVerify` https App Link land in `MainActivity` (the scanner screen never saves anything itself — payloads go through the view model's confirm preview); permissions are `VIBRATE` (chime) and `CAMERA` (in-app QR scanner), with `android.hardware.camera` marked `required="false"`. `SessionShell` calls `PlatformKeepScreenOn` (`view.keepScreenOn` on Android, `idleTimerDisabled` on iOS). All intentional — ask before changing.
- Phase 4 adds the Nearby runtime permissions (`BLUETOOTH_SCAN`/`CONNECT`/`ADVERTISE` on S+, `NEARBY_WIFI_DEVICES` on T+, `ACCESS_LOCAL_NETWORK` on 37+, coarse/fine location only on older levels) — requested by `nearbyRuntimePermissions()` when a collect/send screen opens; denial only disables wireless (the QR fallback stays). Normal permissions `ACCESS_WIFI_STATE` and `CHANGE_WIFI_STATE` are also declared for Nearby Connections. No `INTERNET` permission: the exchange is peer-to-peer.

## Commit hygiene

- The user tests manually and often has **uncommitted local fixes** in the tree. Commit those as their own commit **before** starting your changes (see the "manual testing fixes" commit), then commit your work separately.
- Repo-local git identity is `arthurdehgan` / `28764091+arthurdehgan@users.noreply.github.com` — keep using it unless the user changes it.
