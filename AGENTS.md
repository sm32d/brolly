# Brolly

Native Android weather and air-quality app where each saved place is a full-screen, code-drawn live sky backed by open data (Open-Meteo globally, NEA via data.gov.sg in Singapore).

## Commands (use `.\gradlew.bat` on Windows)
- Build debug APK: `./gradlew :app:assembleDebug`
- Install debug APK: `./gradlew :app:installDebug`
- Run local JVM tests without a device: `./gradlew :app:testDebugUnitTest`
- Run Android tests on a disposable emulator only. Gradle uninstalls the app and deletes its data during cleanup. Check `adb devices` and target the emulator explicitly, e.g. in PowerShell `$env:ANDROID_SERIAL='emulator-5554'; .\gradlew.bat :app:connectedDebugAndroidTest`. Use a separate shell for phone installation.
- Lint debug build: `./gradlew :app:lintDebug`
- Force a sky scene (debug builds only): `adb shell am start -n uk.sume.brolly/.MainActivity --es sky Rain --es rain 4 --ez night true` (`--es skyline tokyo` also supported)

## Rules
- After app or widget changes, always install the verified debug build on the user's connected phone as an in-place update. Preserve app data and report whether installation succeeded.
- Store and compare weather data in metric units (`°C`, `mm/h`, `km/h`) everywhere inside `uk.sume.brolly.data`. Convert only at display time through `Fmt` in `app/src/main/java/uk/sume/brolly/ui/Units.kt`.
- Keep all weather data and saved places on device only (`android:allowBackup="false"`).
- Never replace a usable observed reading with a modelled or stale value during a partial refresh (see `Repository.refresh` in `app/src/main/java/uk/sume/brolly/data/Repository.kt`).
- Never encode freshness, air quality, or alert levels with colour alone. Pair with line form, icon shape, or plain words.
- Respect `rememberReducedMotion()` in `app/src/main/java/uk/sume/brolly/ui/scene/SkyScene.kt` for animations and sky movement (gated on both system animator scale 0 and `MotionMode.Calm`).
- Keep app branding, UI, icons, and store listing free of NEA or government branding imitation, and preserve honest source/freshness attribution in UI copy.
- `app/build.gradle.kts` opts in globally to `ExperimentalMaterial3Api` and `ExperimentalMaterial3ExpressiveApi`; do not remove those opt-ins while using `LoadingIndicator`, `ModalBottomSheet`, or `PullToRefreshBox`.
- Do not add Google Play services for location; `Locator` intentionally uses platform `LocationManager` and `Geocoder` only.

## Project docs (read when relevant)
- `docs/ai/ai-memory.md`: before architectural or product decisions. Add an entry when you learn something a senior developer new to the project would need and cannot get from the code, or when a major decision is made. Commit it with the related change.
- `docs/ai/voice-and-tone.md`: before writing user-visible text.
- `docs/ai/design-system.md`: before changing the interface.
- `docs/ai/personas.md`: before designing features or flows for users.
- `docs/ai/product-overview.md`: before product or scope decisions.
- `docs/architecture.md`: for startup flow, `HomeViewModel` queueing, persistence, and offline/reconnect behavior.
- `docs/data-sources.md`: before modifying API adapters, caching, freshness thresholds, or unit conversions.
- `docs/ui-and-scenes.md`: before modifying screens, `SkyScene`, skylines, or custom glyphs.
- `docs/development.md`: for toolchain versions, debugging commands, tests, and extension guides.

## Keep this file current
If you change build, test, or lint commands, update this file in the same change.

<!-- agent-ready: v=0.1.0 commit=95e14d5 -->
