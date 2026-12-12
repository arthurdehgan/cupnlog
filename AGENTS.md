# AGENTS.md

## Repo location (important)

- This is the **`dev` branch worktree** at `C:\Users\Arthur\GitHub\CofCup_dev`; the `main` checkout lives at `C:\Users\Arthur\GitHub\CofCup`. Work in the checkout that matches your branch, and don't switch branches in the other one (both share the same `.git`, so a branch can only be checked out in one worktree at a time).

## Build & test

- CLI builds **do work locally**: the machine has JDK 17 (Temurin), Gradle 9.6.0 (`C:\Gradle\...`, `gradle` on PATH) and the Android SDK (`C:\Users\Arthur\AppData\Local\Android\Sdk`, via `local.properties`). The Gradle **wrapper is committed** (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`), so `.\gradlew :app:assembleDebug` works; the installed `gradle` works too. (Full machine/toolchain details live in the global `~/.config/opencode/AGENTS.md`; the emulator AVD `cofcup_test` is used for manual runs.)
- CI (`.github/workflows/build.yml`) installs JDK 17 (Temurin) + Android SDK + Gradle 9.6.0, then runs:
  - `gradle :app:assembleDebug`
  - `gradle :shared:testAndroidHostTest`
- Unit tests (kotlin.test, `shared/src/commonTest`, run all): `CuppingMathTest`,
  `CupColorsTest`, `HistoryCodecTest`, `BlindRedactionTest`, `PlanConversionTest`,
  `CupMatchTest`, `CupRatingTest`, `ShareCodecTest`, `RatingAverageTest`,
  `RatingMergeTest` (97 tests). A single class can be selected with
  `./gradlew :shared:testAndroidHostTest --tests "app.cupnlog.CuppingMathTest"`.
  iOS compilation checks: `./gradlew :shared:compileKotlinIosArm64
  :shared:compileKotlinIosSimulatorArm64` (klibrary only — framework linking
  and `:shared:iosSimulatorArm64Test` need Xcode).
- **Device testing is the user's, not the agent's (2026-12-12):** never drive the
  user's physical device via adb beyond installing — build the APK and push it
  (`adb install`, uninstalling first only on signature mismatch with the user's
  OK), then hand over; do not launch, screenshot, tap, or otherwise try to test
  on the real device. If automated/manual verification on Android is needed, use
  the emulator (`cofcup_test` AVD) instead.

## Toolchain quirks

- **AGP / Gradle 9.6 / compileSdk 37 / built-in Kotlin**: there is intentionally **no `org.jetbrains.kotlin.android` plugin** anywhere. Do not add it — KGP-android requires opting out of the new DSL (`android.builtInKotlin=false` + `android.newDsl=false`) and would break sync. On the `ios_port` branch AGP is **9.3.1** (downgraded from 9.5.1): Kotlin 2.4.21's KMP plugin officially supports AGP only up to 9.3.1.
- The Compose compiler **must** stay explicitly applied (`libs.plugins.compose.compiler`, `org.jetbrains.kotlin.plugin.compose`), and its `kotlin = "use"` version (2.4.21 in `gradle/libs.versions.toml`) must be bumped together with any Kotlin version change.
- All versions live in `gradle/libs.versions.toml`. On the `ios_port` branch Compose comes from JetBrains Compose Multiplatform (`org.jetbrains.compose.*` coordinates at the plugin version; no BOM in `:shared` — the BOM entry remains only for the thin `:app` module's own deps if needed). ZXing is split on purpose: `com.google.zxing:core` (pure Java, QR BitMatrix → Canvas, no camera deps) for generation and `com.journeyapps:zxing-android-embedded` (own surface, handles the CAMERA runtime permission) for the in-app scanner — both Android-only (`:shared` androidMain).

## Compose Multiplatform port (`ios_port` branch)

- Modules: `:shared` (KMP + CMP: `org.jetbrains.kotlin.multiplatform` +
  `com.android.kotlin.multiplatform.library` + `org.jetbrains.compose`, targets
  android + iosArm64 + iosSimulatorArm64 static framework `shared`),
  `:app` (thin Android entry: MainActivity/CupnlogApplication/manifest/res —
  kept named `:app` so `:app:assembleDebug`, CI and F-Droid keep working),
  `iosApp/` (SwiftUI host sources; the `.xcodeproj` is created in Xcode, see
  `iosApp/iosApp/iOSApp.swift` header — framework linking needs Xcode).
- All screens/domain live in `:shared/src/commonMain`. Platform services are
  `expect`/`actual`: `data/Platform.kt` (clock, date formatting, zlib),
  `data/CuppingRepository.kt` (interface; Android actual = the DataStore store,
  iOS actual = NSUserDefaults with the same keys), `data/NearbyExchange.kt`
  (interface; Android actual wraps Nearby Connections, iOS reports
  unavailable), `ui/PlatformUi.kt` (back handler, step effects, keep-screen-on,
  QR image, share/clipboard, app icon, version info, camera preview,
  permission launcher/granted checks, dialog properties),
  `ui/theme/Theme.kt` (`platformColorScheme` expect).
- Common replacements that must stay byte/behaviour-compatible: JSON codecs on
  kotlinx-serialization (same wire format as the old org.json code — histories
  and share codes stay interchangeable), zlib+base64url envelope (Android
  `java.util.zip` BEST_COMPRESSION ≡ iOS zlib level 9), exact-binary `round2`
  (`data/Platform.kt` `roundToHundredths`, replicates `BigDecimal(Double)`
  half-up without java.math), monotonic timer via `TimeSource.Monotonic`.
- iOS stubs (honest placeholders, QR/paste paths fully work): QR scan
  (AVFoundation later), QR encode render, Nearby exchange, chime/vibration,
  share sheet (copies to clipboard), launcher icon (drawn placeholder).
  `MainViewController` in `:shared` iosMain is the entry point; incoming
  deep links still need Swift-side forwarding into the view model.
- When Android behaviour must change, change the androidMain actual — common
  code paths are shared with iOS. Merge validated shared changes to `main`;
  iOS-specific divergence stays on this branch.

## Domain invariants — cupping maths

- Every displayed amount must come from `data/CuppingMath.kt` (SCA ratio 8.25 g / 150 ml = 0.055 g/ml; water = cups × cup size). Don't recompute inline in UI.
- Rounding is **two decimals, half-up** (`round2`), per user decision. Do not change precision without asking. (On `ios_port`, `roundToHundredths` in `data/Platform.kt` replicates `BigDecimal(Double).setScale(2, HALF_UP)` exactly in common code; `RatingAverages` uses exact integer hundredths.)
- Unit tests in `CuppingMathTest.kt` encode exact rounded values. When adding tests, note `BigDecimal(Double)` uses the exact binary value — e.g. `8.255` is not representable and rounds *down*; use representable cases (8.25, 13.75) or deltas.
- The setup screen and the start-check screen must **not** show a "Coffee total / total to grind" line — the user removed it on purpose (twice). The "Coffee total" line on the past-session detail screen was removed later too (2026-11); no screen shows a coffee total anymore — don't reintroduce it without asking.

## Cupping timeline & session rules

- `0:00` in `data/CuppingTimeline.kt` = the moment water first hits the grounds; the user starts the timer itself ("Start cupping" then big Start on the live screen). Step windows are in seconds in that file — keep edits there, not in the screens.
- A session is saved to history **only** when the Done step is reached (`onCuppingComplete`); leaving earlier discards it. A run without a saved setup behind it gets a fresh `UUID`; a run from a planned setup reuses that row's id (converted in place, see Persistence below).
- "Start Cupping" on Home runs the timer with no cups (`cupCount = 0`); such a session is stored in history as an **Empty Cupping Session**. Back from an unstarted session (or confirmed "End & discard") always lands on Home.
- The live timer increments `extraOffsetMs` on skip; elapsed time = `SystemClock.elapsedRealtime() - start + offset`. Keep this model when touching timers.
- Step chimes fire only when the **timer itself** enters a new step (`stepChimes` flow → sound + optional vibration); skipped steps stay silent (`announcedStepStartSec` guards it). Sound and vibration setting changes take effect during the active session. Don't chime on skip.
- The pre-timer screen is the optional preparation stage. Dry aroma is a separate 1–10 score on `CupRating`, saved/shared with the session; it is entered before timing and does not replace brewed Aroma. Preparation state is ViewModel-only and is discarded with an abandoned unstarted session. Keep timer `0:00` at the first pour.
- Shared rating records include optional `dryAroma` (`da` in `ShareCodec`) alongside brewed attributes, manual Overall, and consent-controlled notes. Existing payloads without it decode as unrated.

## Blind tasting rules

- In a blind session the **only** visible identity is the cup's left-to-right position ("Cup 1…N"). Names, colours and labels are private metadata — keep them out of labels, content descriptions and instruction copy on every pre-reveal surface, including StartCheck. `data/Blind.kt` is the only route through which blind surfaces render cup identity; use its helpers (`blindedByPosition()`, `BlindCupDisplay`).
- End-of-session identification (`data/CupMatch.kt`) is available on both the host's own blind session and each guest's joined blind copy: assign each cup position the label that was under it; confirming a complete bijection reorders the coffees so position and identity agree, then reveals locally. A confirmed `group_results` reveal can also reveal an unidentified joined copy. If the guest already identified locally, preserve that local mapping when results arrive. `revealedAtMs` is stamped exactly once — a later re-match only re-permutes.
- Shared blind setups (`ShareCodec`) carry the **full coffee identities** so guests can identify their own copy and the host can later include the reveal mapping in `group_results`; the joiner's copy stays blind because `kind` marks the row blind, not because data is withheld. Don't "fix" this back to position-only payloads.

## Share / join (QR & links)

- `data/ShareCodec.kt` encodes everything moved between devices. The QR encodes an **https App Link whose query string is the whole payload** (`?v=1&d=base64url(deflate(json))`) — no backend; treat that as a hard design decision.
- Three incoming forms decode identically everywhere: the https App Link, `cofcup://import?v=1&d=…`, and the bare `d=` code. All payloads are **untrusted**: strict version/kind checks, bounded sizes, decompression-bomb cap. Validation never auto-applies anything — every path needs a confirm step first.
- `kind` discriminates payloads: `"setup"` / `"blind_setup"` (host → guest), `"ratings"` (guest → host, one rater's own scores), `"group_results"` (host → guests, everyone's scores plus an optional blind reveal). No other kind exists; add one only by updating this list.
- QR/paste confirmations go through `ImportPreview`; wireless confirmations follow the same rule on their own screens (a card with Add/Skip, or "Add results to my session"). Never merge on arrival, on any transport.
- Nearby payloads must target the currently selected session on both host and guest screens; reject a different `sid` before showing a pending card or results confirmation. A blind `group_results` reveal mapping must have exactly `cupCount` entries; malformed partial mappings leave the session unchanged.
- A ratings re-submission replaces that rater's entire set, including when the new set is empty. `group_results` is a complete snapshot: replace all remote ratings while preserving this device's own ratings and notes.

## Persistence & UI structure

- History is a JSON array in **DataStore** (`CuppingRepository` interface, Android actual `AndroidCuppingRepository`, store `cupnlog_store`, key `history_v1`) parsed with kotlinx-serialization (same wire format as the old org.json code); decode failures return an empty list; capped at 200 sessions (`MAX_STORED_SESSIONS`). The same store holds the chime toggles (`sound_on_next_step` on by default, `vibrate_on_next_step` off) and the profile (`my_id` — random UUID generated on first use, `my_name`). There is no Room/DB and no serialization plugin — don't add either for this.
- The `my_name` Settings field must **not** bind straight to the DataStore flow: a disk round-trip per keystroke loses/reorders fast input ("Arthur" → "ruA"). It edits a VM-held synchronous `MutableStateFlow` (`_myName`, hydrated once at init; `setMyName` updates it immediately and persists in the background — live copy untrimmed, stored copy trimmed/capped at `MY_NAME_MAX_LENGTH`). Same pattern applies to any future text field bound to persisted state.
- The history list doubles as the **planned-setups store**: rows are `SessionStatus.PLANNED` or `DONE` in the same array. Running a planned setup converts that row **in place** on Done (same id/`createdAtMs`, status → DONE) via `plannedSessionId`/`savedSessionId` — it doesn't spawn a second row.
- Screens are one file per screen in `ui/`, orchestrated by a single `CuppingViewModel` (`Screen` sealed interface + `handleBack()`); no navigation-compose dependency. Multi-step screens carry a `returnTo` so back stays sensible when opened from multiple places (StartCheck, IdentifyCups, ShareSetup, ImportPreview, Scanner, CollectRatings, SendRatings). Settings is reachable from Home and the live-session screens (gear icon); Back returns to the screen it was opened from. Ratings has two entry modes (BY_CUP / BY_CATEGORY) that are session-scoped view-model state, never persisted; leaving Ratings after Done re-persists the edits.
- The QR block is reusable (`ui/ShareQrBlock.kt`: QR card + share-as-text + copy-link + bare code); both the setup share and the ratings / merged-results screens use it. Phase-4 ratings exchange: `data/NearbyExchange.kt` (Nearby Connections, P2P_STAR for the host and its multiple guests), `data/RatingMerge.kt` (pure merge/reveal rules shared by every confirm path), `ui/CollectRatingsScreen.kt` (host), `ui/SendRatingsScreen.kt` (guest). Both sides accept in `onConnectionInitiated` — the initiator's `PayloadCallback` is registered there (play-services-nearby's `requestConnection` has no payload-callback parameter), so removing that accept breaks the guest's ability to receive the merged results.
- On Home the launcher icon is rendered via AndroidView + ImageView: `painterResource()` would **crash** on the adaptive `mipmap` icon (this exact crash was fixed once — don't revert it).
- Manifest: portrait-locked `singleTask` activity; deep links `cofcup://import` and the autoVerify https App Link land in `MainActivity` (the scanner screen never saves anything itself — payloads go through the view model's confirm preview); permissions are VIBRATE (chime) and CAMERA (in-app QR scanner), with `android.hardware.camera` marked `required="false"`. The session screen sets `view.keepScreenOn`. All intentional — ask before changing.
- Phase 4 adds the Nearby runtime permissions (BLUETOOTH_SCAN/CONNECT/ADVERTISE on S+, `NEARBY_WIFI_DEVICES` on T+, `ACCESS_LOCAL_NETWORK` on 37+, coarse/fine location only on older levels) — requested by `nearbyRuntimePermissions()` when a collect/send screen opens; denial only disables wireless (the QR fallback stays). No INTERNET permission: the exchange is peer-to-peer.

## Commit hygiene

- The user tests manually and often has **uncommitted local fixes** in the tree. Commit those as their own commit **before** starting your changes (see the "manual testing fixes" commit), then commit your work separately.
- Repo-local git identity is `arthurdehgan` / `28764091+arthurdehgan@users.noreply.github.com` — keep using it unless the user changes it.
