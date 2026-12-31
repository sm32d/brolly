# Development guide

## Toolchain and versions

From `gradle/wrapper/gradle-wrapper.properties`, `gradle/libs.versions.toml`, and `app/build.gradle.kts`:

| Component | Version |
|---|---|
| JDK | 17+ (`sourceCompatibility` / `targetCompatibility` / `jvmTarget` = 17) |
| Gradle Wrapper | `9.6.1` |
| Android Gradle Plugin | `9.3.1` (`android.builtInKotlin=true`, `android.newDsl=true`) |
| Kotlin | `2.4.10` |
| Compose BOM | `2026.09.00` |
| Material 3 | `1.5.0-beta02` (global opt-in for `ExperimentalMaterial3Api` and `ExperimentalMaterial3ExpressiveApi`) |
| `compileSdk` / `targetSdk` / `minSdk` | `37` / `36` / `26` (Android 8.0+) |
| `applicationId` / `versionName` | `uk.sume.brolly` / `0.1.0` (`versionCode = 1`) |

Key Gradle flags in `gradle.properties`: `kotlin.code.style=official`, `android.nonTransitiveRClass=true`, `org.gradle.parallel=true`, `org.gradle.caching=true`.

## Hourly PM2.5 diagnostics

In Brolly Debug, run `adb logcat -d -s BrollyPM25:D` soon after the tile disappears. Omit `-d` to watch a refresh. Logcat rotates, so capture the entries before restarting the phone.

Look for `HTTP 429` on a feed attempt and check whether the retry succeeded. A local refresh throttle or feed cooldown alone does not establish rate limiting. The merge reports incoming, cached and selected freshness. The tile entry reports the final visibility for the settled page. Shared feed requests can serve multiple places. Logs omit location identifiers, coordinates, readings and raw responses.

## Local setup and commands

Create `local.properties` (git-ignored) pointing to your Android SDK if Android Studio has not created it:

```properties
sdk.dir=/path/to/Android/Sdk
```

Common Gradle commands:

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Install debug APK on a connected device or emulator
./gradlew :app:installDebug

# Build minified/shrunk release APK (configure signing separately)
./gradlew :app:assembleRelease

# Run Android lint on the debug variant
./gradlew :app:lintDebug

# Use the disposable emulator serial from adb devices. Test cleanup uninstalls Brolly.
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest
```

On Windows PowerShell, use `.\gradlew.bat` in place of `./gradlew`.

Release builds enable `isMinifyEnabled = true` and `isShrinkResources = true` with `app/proguard-rules.pro`.

## Testing

All current automated tests live in `app/src/androidTest/java/uk/sume/brolly/` and run via `AndroidJUnitRunner`:

- **`WeatherTest.kt`** (33 tests): Covers `OpenMeteo.parse` (rain rate interval scaling, preceding-hour precipitation probability, future-only filtering, missing precip handling), `Repository.refresh` (station pinning independence, outage fallback, delayed vs stale gauge precedence, partial refresh preservation), `PlaceSearch` (keyboard submit reuse, reset dropping late responses, offline local matches), `Singapore` (rain age limits, elapsed-time retry cooldown, rainfall snapshot cache recheck), `Headline` / `HomeForecast` (snow advice never says "brolly", regional expiry, hazardous air leading, distinct PSI/AQI boundaries and legend tones, Singapore AQI fallback, rolling 24h window, local day boundary), and `Skylines` town art.
- **`SkylineTest.kt`** (1 test): `renderAtlas()` draws every skyline in `Skylines.ids` in both day (`lit = false`) and night (`lit = true`) palettes into PNG sprite sheets saved to the app's `cacheDir` (`skyline-false.png`, `skyline-true.png`).

Run a single test class:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=uk.sume.brolly.WeatherTest
```

## Debugging scenes

Debug builds read optional `DebugSky` intent extras inside `MainActivity.onCreate`. See the full extras table and example command in [ui-and-scenes.md](ui-and-scenes.md#debug-sky-overrides-debugskykt).

## Common extension tasks

### Add a country adapter
1. Create a new object in `app/src/main/java/uk/sume/brolly/data/` (modeled on `Singapore.kt`) with:
   - A `covers(place: Place): Boolean` bounding check.
   - A `suspend fun fetch(p: Place)` returning `Reading` objects in metric units (`°C`, `mm/h`, `km/h`, `%`), optional `AirQuality`, `Sky`, forecast periods, and daily outlook.
   - Shared snapshot caching and rate-limit cooldown if the API is national or rate-limited.
2. Wire the adapter into `Repository.refresh()` (`app/src/main/java/uk/sume/brolly/data/Repository.kt`) alongside `Singapore`.
3. Add a source attribution entry in `SettingsScreen.kt` (`About and data sources` disclosure) and `app/src/main/res/values/strings.xml`.
4. Add unit/regression tests in `WeatherTest.kt` covering partial failures, freshness, and pinned stations.

### Add a city or Singapore town skyline
1. Draw landmarks using the `Pen` DSL (units relative to a `390`-wide canvas, `y` positive upward from the ground line) in `Skylines.kt` (or `SingaporeArt.kt` / `MarinaBay.kt` for Singapore).
2. Compose a `Skyline` from filler `Look` blocks and your landmark draw callbacks.
3. Add one `Anchor(lat, lon, radiusKm, skyline)` (or `town(...)` for a Singapore town) in `Skylines.anchors` (`app/src/main/java/uk/sume/brolly/ui/scene/Skylines.kt`).
4. Verify day and night rendering with `--es skyline <id>` or by running `SkylineTest.renderAtlas()`.

## Permissions and manifest flags

From `app/src/main/AndroidManifest.xml`:
- `INTERNET`, `ACCESS_NETWORK_STATE`: weather requests and `ConnectivityManager` offline detection.
- `ACCESS_COARSE_LOCATION` (`android.hardware.location` `required="false"`): requested only when the user taps **Use my location**. Coarse location alone is supported.
- `android:allowBackup="false"`: keeps saved places and caches strictly on device.
- `android:enableOnBackInvokedCallback="true"`: predictive back support.
- `android:supportsRtl="true"`: RTL layout support (note horizontal strip edge-fade checks `LayoutDirection.Rtl` in `HomeForecast.kt`).

## Tagged releases

Push a new tag on a trusted release commit, for example `git tag v1.0.0-beta.2` followed by `git push origin v1.0.0-beta.2`. Use `vX.Y.Z` for stable builds or add `-beta.N` or `-rc.N` for pre-releases. Android uses the tag without the leading v and the release workflow run number as its version code. Reruns reuse the code. Push a fresh tag for each new Play upload and preserve the workflow run counter.

The draft GitHub release contains the signed APK. Download and unzip the versioned Brolly Play artifact from the Actions run to get the signed AAB for Play Console. Publishing is manual. Actions artifacts in this public repository are accessible to signed-in GitHub users.

The workflow uses repository secrets `BROLLY_KEYSTORE_BASE64`, `BROLLY_KEY_ALIAS`, `BROLLY_STORE_PASSWORD` and `BROLLY_KEY_PASSWORD`. Keep the original keystore backed up outside Git. Limit repository write access to trusted maintainers.
