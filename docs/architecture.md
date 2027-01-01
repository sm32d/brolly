# Architecture

Brolly is a single-module native Android app (`:app`, package `uk.sume.brolly`) built with Kotlin, Jetpack Compose, and Material 3 (with selective Expressive components). There is no backend server, no user account system, no Google Play services dependency, and no third-party DI or networking framework.

## Rain notifications

Settings → Rain alerts stores opt-in switches on each saved Place. The quick-save action copies a fixed spot into a new place with a separate ID. Current location never participates in alert work. RainWorker runs one network-constrained periodic job independent of widgets, rechecks subscriptions before delivery and stops when the last place opts out. Android can delay checks beyond 15 minutes. Notification taps reuse the place and forecast navigation used by widgets.

Singapore uses NEA area outlook transitions and optional same-gauge dry confirmations. Other places use 15-minute Open-Meteo forecasts. The worker keeps separate notification history. It merges rain data into an existing report at matching coordinates without advancing the full refresh time. WeatherAccess serializes these writes with full refreshes and publishes successful writes to HomeViewModel even while the activity is backgrounded. See [official warning feed research](severe-weather-feeds.md) for the separate warning feature.

## Home screen widgets

The launcher hosts seven RemoteViews providers. WidgetSetup stores one place ID per Android widget ID in private preferences. Current location resolves through the last foreground fix. Removing a place or turning off location replaces the old display with a setup action.

WidgetWorker uses a unique network-constrained periodic WorkManager request. The interval defaults to 30 minutes. Manual mode and removal of the final widget cancel the request. Android can postpone execution, so views show timestamps in the place’s time zone. A static widget cannot change its advice until the next redraw.

Regional uses the next three unexpired periods from Singapore’s regional 24-hour outlook. A one-time WorkManager job redraws cached data at the next period boundary, subject to Android scheduling delays. This works offline and makes no network request, including in manual mode. Tapping Regional selects the regional strip when periods are available. Hourly selects the Open-Meteo strip.

WeatherAccess owns the process-wide repository. Overlapping foreground and worker requests share a result for the same place, coordinates and station pins. Independent cities retain the foreground queue’s concurrency. After a successful write, the widget renderer reads the same on-device cache as the app.

Widget taps pass a stable place ID and section to MainActivity. The pager selects the place after loading, then its list selects the destination. Outlook sends separate requests for current conditions and daily rows.

## Package layout

```text
app/src/main/java/uk/sume/brolly/
├── MainActivity.kt          Edge-to-edge host, location permission flow, 60 s foreground refresh ticker, debug intent parsing
├── HomeViewModel.kt         App state, place CRUD/reorder/undo, station pinning, bounded download queue, current-location lifecycle
├── data/
│   ├── Http.kt              HttpURLConnection wrapper (8 s connect / 10 s read timeout, User-Agent header)
│   ├── Locator.kt           Platform LocationManager + Geocoder wrapper (no Play services)
│   ├── Model.kt             Serializable domain models (Place, Reading, HourPoint, DayPoint, OutlookPeriod, AirQuality, PlaceWeather, Freshness, Sky)
│   ├── OpenMeteo.kt         Global baseline adapter: forecast, US AQI, geocoding search, WMO-to-Sky mapping
│   ├── PlaceSearch.kt       Debounced (350 ms) search controller with stale-response cancellation
│   ├── Repository.kt        AtomicFile persistence, cache-first reads, merging of Open-Meteo and Singapore adapter results
│   ├── Singapore.kt         NEA via data.gov.sg v2 real-time adapter with shared snapshots, pacing, and 429 cooldown
│   └── UserSettings.kt      SharedPreferences-backed Compose state for units and motion mode
└── ui/
    ├── Glyphs.kt            Authored single-stroke Glyph icons and SkyGlyph
    ├── Headline.kt          Glance sentence builder, air/UV labels, 15-min rain rounding, relative age formatting
    ├── Home.kt              HorizontalPager (Places at page 0 + saved places), PlacePage, PullToRefreshBox, ConnectivityManager offline monitor
    ├── HomeForecast.kt      Umbrella/snow advice logic, RegionalStrip (NEA) / HourlyStrip toggle and scrolling strip
    ├── ReadingComponents.kt InfoButton, InfoSheet modals, StatusIcon, MetricIcon, BandTrack, TemperatureTrack, ReadingSummary
    ├── SettingsScreen.kt    Unit selectors, motion mode selector, freshness bar key, source attributions & GPLv3 notice
    ├── Sheets.kt            LazyListScope.details (forecast + grouped readings + station pinning) and PlacesScreen (search, reorder, swipe-remove + Undo)
    ├── Theme.kt             Dark-only Material 3 color scheme, typography scale, shape tokens
    ├── Units.kt             Fmt: display-only conversion from metric data to user units
    ├── Welcome.kt           First-run screen shown when no places exist (location CTA + bottom search)
    └── scene/
        ├── CityDetail.kt    Detailed architectural helper shapes for city skylines
        ├── DebugSky.kt      Debug-build-only overrides read from MainActivity intent extras
        ├── MarinaBay.kt     Singapore waterfront skyline drawing routines
        ├── SingaporeArt.kt  Singapore town landmark drawing routines
        ├── SkyScene.kt      Layered Canvas live sky, condition palettes, weather particles, lightning, scrim, rememberReducedMotion()
        └── Skylines.kt      Pen drawing kit, 16 global city anchors + 7 Singapore towns + SingaporeHeartland + Generic
```

## Runtime and startup flow

1. **`MainActivity.onCreate`** enables transparent edge-to-edge system bars, initializes `UserSettings`, starts a `repeatOnLifecycle(STARTED)` loop calling `vm.refreshAll()` every 60 seconds, and (only when `FLAG_DEBUGGABLE` is set) reads `DebugSky` intent extras.
2. **`HomeViewModel.init`** runs on `viewModelScope`:
   - If `repo.hereEnabled` is true but location permission was revoked while the app was closed, it silently calls `disableHere()`.
   - Loads the last known `here.json` (if enabled) plus saved places from `places.json` (falling back to `places.backup`).
   - Immediately hydrates `_states` from cached `w-<id>.json` files so the app opens usable before any network response arrives.
   - Marks `_loaded = true` (prevents `WelcomeScreen` from flashing while disk reads are still in flight).
   - Uses the same five-minute freshness check as foreground resume. Missing or stale places refresh in place, with the visible place first. Only the top status indicator shows loading.
   - Marks `ready = true` and triggers `locate(force = true)`.
3. **`MainActivity.onResume`** checks if location permission was just granted in Android settings while the app was backgrounded, then triggers `vm.refreshAll()`.
4. **Empty state:** While `places.isEmpty()` and `loaded` is true, `WelcomeScreen` overlays the screen asking the user to opt into location or search. The app never invents a default city.

## Concurrency, queueing, and rate limiting

`HomeViewModel` owns a main-thread FIFO queue (`pending: LinkedHashMap<String, suspend () -> Unit>`) capped at **3 concurrent refreshes** (`running < 3`).

- **Swipe prioritization:** When `onPageSettled` calls `show(id)`, `visible` is updated so the next dequeued task favors the visible page without cancelling already-running downloads.
- **Stale-result protection:** Each place carries a monotonic `versions[id]` counter. Invalidation bumps the version, removes queued tasks and resets `lastTry`. Late responses whose captured version no longer matches are discarded. Disabling location clears its readings. After a move, `pendingHere` holds the new fix while the last known place and readings stay together until replacement weather succeeds. A name lookup alone keeps the existing coordinates and cache.
- **Freshness and retry limits:**
  - Background/resume refreshes skip places fetched within the last **5 minutes** (`ageMs < 300_000L`).
  - Non-manual refreshes enforce a **20-second** per-place cooldown (`lastTry` via `SystemClock.elapsedRealtime()`). If a user explicitly triggers `pullAll()` while every place is within 20 s, a short toast reports how recently it was checked.
  - The empty-state **Try again** button (`vm.retry`) clears `lastTry` so user-initiated recovery is never swallowed by the cooldown (unless a request is already in flight).
  - Failures impose a minimum **700 ms** spinner floor so error states do not flicker instantaneously.
- **Reconnect recovery:** `HomeFeed` registers a `ConnectivityManager.NetworkCallback` (`rememberOffline()`). When transitioning from offline to online, `HomeViewModel.reconnect()` inspects each place and schedules a forced refresh (waiting out the 20 s per-place limit and, in Singapore, `Singapore.remainingCooldownMs()`) if the place is missing, failed, older than 5 min, or missing NEA daily/regional forecasts.

## On-device persistence

All files live under `File(context.filesDir, "brolly")` and are written via `android.util.AtomicFile` inside a `Repository.writes` `Mutex`:

| File / store | Purpose | Notes |
|---|---|---|
| `places.json` + `places.backup` | Ordered list of user-saved `Place` objects (including `pinned` station map) | Excludes `Locator.HERE_ID`. `loadPlaces()` falls back to `places.backup` if the primary file fails to decode. |
| `here.json` | Last resolved `Place` for current location | Deleted along with `w-here.json` when location is disabled. |
| `w-<sanitizedId>.json` | Cached `PlaceWeather` per place | For `here`, `cached()` rejects entries whose `latitude`/`longitude` no longer match the current `Place`. |
| SharedPreferences `"here"` | Boolean `"on"` flag for current location | Kept separate from saved places. |
| SharedPreferences `"settings"` | `temp`, `rain`, `wind`, `motion` enum names | Read into Compose `mutableStateOf` in `UserSettings` for instant recomposition. |

`AndroidManifest.xml` sets `android:allowBackup="false"`, so nothing is uploaded to cloud backup.

## Current location (`Locator`)

- Uses Android's `LocationManager` (`NETWORK_PROVIDER` and `FUSED_PROVIDER` on API 31+) with a 10-minute freshness cutoff for `getLastKnownLocation`, otherwise a 15-second timeout per provider (`getCurrentLocation` on API 30+, `requestSingleUpdate` below).
- Geocodes via `Geocoder.getFromLocation`. Because Android often returns just `"Singapore"` inside the city-state, `Locator.name` falls back to `Singapore.areaName(lat, lon)` (nearest 2-hour forecast area within 3 km).
- `HomeViewModel.locate` avoids redundant reverse-geocoding and weather reloads when a new fix is within **1,000 m** of the previous fix (unless the stored place still has a blank `country`).
- `"My location"` (`id = "here"`) always stays pinned at the front of the list: `move()` forbids moving it or moving another place past it.

## Place search (`PlaceSearch`)

- Debounces typing by **350 ms**; keyboard Search submit runs immediately if waiting or previously failed.
- Requires at least **2 trimmed characters** before calling Open-Meteo geocoding.
- Deduplicates results by `(lowercase name, round(lat * 2), round(lon * 2))`.
- Filters already-saved places locally (`SearchState.savedMatches`) so saved cities remain searchable even while offline.
