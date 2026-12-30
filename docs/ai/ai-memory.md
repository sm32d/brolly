# AI memory

What a senior developer new to this project needs to know and cannot get from the code.

## How to use this file

- **Add:** major decisions, business constraints, traps, approaches tried and rejected, and non-technical knowledge a senior newcomer needs.
- **Do not add:** anything derivable from code, temporary task status, or personal preferences.
- **Maintain:** update an outdated entry instead of adding a contradicting one. Over budget, consolidate.
- **Commit:** in the same change as the related work.

Entry format, under the matching heading below. Keep one `Type`.

```markdown
### YYYY-MM-DD: Short title
Type: decision | constraint | trap | context | rejected
Why: ...
Applies to: ...
```

## Product and business context

### 2026-12-29: Rain alert scope
Type: decision
Why: The owner chose NEA-only alerts for Singapore. Notify when the area outlook turns wet, then optionally after a station confirms rain has stopped. Never derive a start or stop time from the two-hour outlook expiry. Elsewhere use Open-Meteo for up to 30 minutes of lead time. Only fixed saved places are eligible. Offer quick-save for Current location without tracking it in the background. The owner wants this prompt to recognise the same NEA forecast area in Singapore, and elsewhere any saved spot within 1 km or within 3 km when locality and country match. This does not merge saved places. Official warnings are separate and worldwide coverage remains unverified.
Applies to: RainWorker, RainSettings, ROADMAP.md and docs/severe-weather-feeds.md

### 2026-12-26: Play package identity
Type: constraint
Why: The existing Play Console listing is registered as `uk.sume.brolly`. Android treats the former development ID as a separate install with separate local data.
Applies to: Android builds and releases

### 2026-12-10: Origin as an honest replacement for Singapore's myENV
Type: context
Why: Play Store reviews of myENV (3.8 stars, 6.04K reviews) flagged a blocking update-loop bug (v3.1.44), lost station-level readings from weather@sg, rigid favourites, and consolidation clutter. Brolly keeps cached data visible on launch, never uses blocking version gates, and exposes station origin and freshness. See `RESEARCH.md`.
Applies to: product, UX, offline/error handling

### 2026-12-25: Free app using direct on-device open API calls
Type: decision
Why: Brolly will remain free and call open APIs directly from user devices (no backend proxy). Open-Meteo's free non-commercial API therefore fits the product model; hawker-centre closure lists, dengue clusters, and keyed APIs (OpenAQ, AirNow) are explicitly out of scope.
Applies to: `app/src/main/java/uk/sume/brolly/data/`, product scope

### 2026-12-10: Brand independence from NEA
Type: constraint
Why: Brolly is an independent GPLv3 open-source app and must not imitate NEA or government branding. The name "Brolly" has not had trademark/availability checks yet. See `PRODUCT.md` and `README.md`.
Applies to: branding, UI, icons, store listing

## Decisions

### 2026-12-29: Roadmap locked (`ROADMAP.md`, mirrored on the website)
Type: decision
Why: Owner confirmed the phase order and trade-offs from a full codebase audit plus competitor review analysis: Phase 1 small wins (wind direction — already fetched but never rendered — sunrise/sunset, string externalization); forecast stays at 7 days; Phase 2 alerts, both rain start/end and severe weather via Open-Meteo's free alerts API, delivered by on-device WorkManager polling only (resolves the notification-delivery question; no FCM/Play services); Phase 3 per-pollutant air quality (the NEA PSI payload already carries pollutants that are currently discarded); Phase 4 Simplified Chinese; Phase 5 rain map via RainViewer free tiles. Parked: tablet layouts, places export/backup, light theme (deferred pending user feedback). Public copy lives in `ROADMAP.md` and the `#roadmap` section of `site/index.html` (auto-deployed on Vercel from `main`).
Applies to: ROADMAP.md, site/, docs/ai/product-overview.md, PRODUCT.md

### 2026-12-28: Home screen widgets share one refresh schedule
Type: decision
Why: Each widget can follow a different saved place, but users chose one interval for the whole family, defaulting to 30 minutes. A current-location widget follows the last fix obtained in Brolly. Background weather updates must never initiate a new location fix.
Applies to: widget setup, WorkManager, location privacy

### 2026-12-10: Platform-only location without Google Play services
Type: decision
Why: Avoids Play services dependency and keeps the app open-source/free-software friendly. Uses platform `LocationManager` and `Geocoder` with coarse location sufficient for weather.
Applies to: `app/src/main/java/uk/sume/brolly/data/Locator.kt`, `app/src/main/AndroidManifest.xml`

### 2026-12-10: Country-agnostic core with per-country adapters
Type: decision
Why: Open-Meteo serves as the global baseline everywhere, while country adapters (currently `Singapore`) enrich the same `PlaceWeather` model with local station data and regional forecasts.
Applies to: `app/src/main/java/uk/sume/brolly/data/`

### 2026-12-25: README lags behind recent commits
Type: context
Why: `DESIGN.md` has been synced with current UI code, but `README.md` still predates shipped features (Settings & unit conversions, Welcome screen, current-location tracking, Places as page 0 with Undo, `InfoSheet` modals, Singapore town skylines, and `androidTest` regression tests). Verify current behavior in source before relying on `README.md`.
Applies to: `README.md`, onboarding

### 2026-12-25: Confirmed global scope, future features, and localization direction
Type: decision
Why: Confirmed by project owner — rain map, push notifications, and tablet layouts are in future scope (not required for v1); persona priority is Commuter → Day and trip planner → Global/seasonal → Health-sensitive (myENV reviews stay as baseline, global app reviews to follow); "brolly" stays in all English locales; Simplified Chinese is the planned first non-English translation; banned terms exclude vague apologies ("Oops!" / "Something went wrong"), "Live" for modelled/delayed values, "Guaranteed"/"100%" model promises, "Favourites"/"Bookmarks", and "Telemetry"/"Metrics"; approved code follow-ups are bundling **Space Grotesk** (SIL OFL 1.1) for the `92sp` hero numeral, disabling lightning flashes completely under `MotionMode.Calm`/reduced motion, and moving all remaining hardcoded user-visible Kotlin UI strings (including the `HomeViewModel` refresh-cooldown toast) to `strings.xml`.
Applies to: `docs/ai/`, `DESIGN.md`, roadmap & i18n

## Constraints

### 2026-12-10: No accounts, no tracking, on-device storage only
Type: constraint
Why: Saved places and preferences live exclusively on the device (`allowBackup="false"` in `AndroidManifest.xml`).
Applies to: `app/src/main/java/uk/sume/brolly/data/Repository.kt`, `app/src/main/AndroidManifest.xml`

### 2026-12-10: Missing Singapore upstream endpoints
Type: constraint
Why: Probes of `data.gov.sg` v2 returned 404 for `uv`, `lightning`, and guessed `dengue-clusters` paths; the only working dengue dataset is yearly incidence since 2007. UV in Singapore therefore falls back to Open-Meteo.
Applies to: `app/src/main/java/uk/sume/brolly/data/Singapore.kt`, `RESEARCH.md`

## Traps

### 2026-12-30: WorkManager can fail before the first activity in optimized builds
Type: trap
Why: The Play beta.3 APK retained WorkDatabase_Impl but lost its public no-argument constructor. Room reflection failed even on fresh installs. Debug tests and checking class names alone missed it.
Applies to: R8 rules, WorkManager upgrades and release verification

### 2026-12-10: data.gov.sg v2 rate limiting on rapid bursts
Type: trap
Why: Rapid requests against `api-open.data.gov.sg/v2/real-time/api/` returned HTTP 429 on rainfall/temperature/humidity/wind. `Singapore.kt` paces all calls with a shared mutex (450 ms minimum gap), coalesces per-path requests, caches shared snapshots, and enforces a 15 s elapsed-time cooldown on failure.
Applies to: `app/src/main/java/uk/sume/brolly/data/Singapore.kt`

### 2026-12-10: Open-Meteo hourly precipitation applies to the preceding hour
Type: trap
Why: Open-Meteo's `hourly.precipitation` and `hourly.precipitation_probability` values represent the hour *ending* at that timestamp, so the forecast for the hour starting at `i` is read from index `i + 1`. Likewise, `current.precipitation` must be scaled by `3600 / interval` (default `interval = 900` s) to convert to mm/h.
Applies to: `app/src/main/java/uk/sume/brolly/data/OpenMeteo.kt`

### 2026-12-10: NEA rainfall and wind units require conversion
Type: trap
Why: `data.gov.sg` rainfall reports 5-minute totals in mm (multiply by `12.0` for `mm/h`), and wind speed reports knots (multiply by `1.852` for `km/h`).
Applies to: `app/src/main/java/uk/sume/brolly/data/Singapore.kt`

### 2026-12-25: City-state geocoding returns bare "Singapore"
Type: trap
Why: Android's `Geocoder` often returns only `"Singapore"` for points inside the city-state. `Locator.name` falls back to `Singapore.areaName(lat, lon)` (nearest 2-hour forecast area within 3 km) and suppresses duplicate region lines (`"Singapore, Singapore"`).
Applies to: `app/src/main/java/uk/sume/brolly/data/Locator.kt`, `app/src/main/java/uk/sume/brolly/data/Singapore.kt`

## Tried and rejected
