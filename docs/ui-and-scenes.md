# UI and live sky scenes

Brolly uses a dark-first, sky-led UI with no bottom navigation bar. Every saved place is rendered directly over a full-screen, code-drawn animated sky whose palette, clouds, precipitation, haze, lightning, and skyline respond to live conditions and pager swipe parallax.

## Navigation and screens

```text
WelcomeScreen (shown when places is empty & loaded == true)
  ├── "Use my location" (Coral primary CTA)
  └── Bottom search bar (dims sky, reverseLayout results above field)

HomeFeed (HorizontalPager)
  ├── Page 0: PlacesScreen (embedded leftmost page)
  │     ├── PullToRefreshBox (calls vm.pullAll())
  │     ├── "Use my location" row (when HereStatus != On)
  │     ├── Saved place rows (tap to open, drag grip to reorder, swipe left to remove + 5 s Undo)
  │     ├── Search field + local saved matches + Open-Meteo results
  │     └── Settings button → SettingsScreen (animated overlay over dimmed current sky)
  └── Page 1..N: PlacePage (vertical LazyColumn + PullToRefreshBox per place)
        ├── Hero viewport (temperature, sky word, HomeForecast advice and Regional/Hourly switch, chips, source summary, hint links, page dots, Offline/Loading status)
        └── Details (LazyListScope.details)
              ├── Place headline and share action
              ├── Daily forecast rows with proportional TemperatureTrack bars + RangeHelp InfoSheet
              ├── Daylight (Open-Meteo sunrise and sunset in local time, 24-hour horizon wave, total duration, and countdown)
              └── Readings grid (tap to choose a station in a bottom sheet, Air/UV IndexScale + InfoSheet, Show sources switch in ReadingsInfo)
```

- **Settings (`SettingsScreen.kt`)** fades the active sky into a solid background. Rain alerts opens a per-place screen. Units, motion and widget refresh show the current value and open single-choice sheets. About and data sources lists providers, licence and version.
- **Hero chips:** PM2.5, PSI or AQI, UV and rain each pair a muted label with a semibold value across a 2dp gap. Each pair shares a single 48dp tap target and scrolls to its reading. The destination icon and heading briefly turn coral. Reduced motion skips the icon scaling and colour transitions. Fresh Singapore PM2.5 appears first. Its screen-reader label and Readings tile include the averaging window, units and band.
- **Info modals (`ReadingComponents.kt`):** `InfoSheet` wraps Material 3 `ModalBottomSheet` for `RangeHelp` (temperature range bar legend), `ReadingsInfo` (freshness icon key and active data sources), `HourlyPm25Tile` (Singapore's separate **1h PM2.5** tile and 4-band scale beside **24h PSI**, with **UV index** spanning full width below), and `IndexScale` breakdowns (UV bands, plus Air quality with health-sensitive guidance and expandable per-pollutant rows).
- **Share:** Formats `R.string.share_text` (`"<name>: <temp>°, <headline> (via Brolly)"`) and launches Android's `ACTION_SEND` chooser.

## Visual system and tokens

Defined in `app/src/main/java/uk/sume/brolly/ui/Theme.kt` (design intent in `DESIGN.md`):

- **Colors:** Core tokens in `Theme.kt`: `Coral` (`#FF5A36`) for pressable actions and focused search borders, `Ink` (`#0B1230`) window backdrop, `Sheet` (`#121833`) surface, and `OnScene` (`#FFFFFF`) / `OnSceneSoft` (`#E6EBF5`) text on the sky. Data colors live alongside their components: `RainBlue` (`#9CC7FF`) in `Sheets.kt`, and the five PSI/UV index band tones (`#80DBA1`, `#FFD783`, `#FFA371`, `#FF8089`, `#C6A0FA`) and the sixth US AQI tone (`#DA90AE` for hazardous) plus delayed amber (`#FFBD65`) in `ReadingComponents.kt`.
- **Typography:** The hero temperature uses bundled Space Grotesk Light at 92sp. Other styles use system sans-serif with tabular figures (`tnum`) so live updates and columns do not jitter.
- **Accessibility:**
  - Home and Readings share `StatusIcon` in `ReadingComponents.kt`. About readings explains the measured dot, estimated dashed circle, delayed clock and out-of-date minus sign.
  - Readings switch to one column when the space inside the margins is narrower than 304dp scaled for larger text. Home shortcuts and widget destinations use the same row grouping.
  - `rememberReducedMotion()` returns `true` when Android `ANIMATOR_DURATION_SCALE == 0f` **or** `UserSettings.prefs.motion == MotionMode.Calm`, pausing the frame loop in `SkyScene` and disabling transition/bar animations.
  - Touch targets use `48dp` minimum height/size across interactive controls.

## Live sky rendering (`SkyScene.kt`)

Painted back-to-front on a Compose `Canvas` scaled by `d = size.width / 390f`, with colors smoothly animated over **900 ms** between conditions:

1. **Sky gradient:** Vertical 3-stop gradient (`top`, `mid`, `bottom`) from `palette(sky, day)`. Clear/partly-cloudy nights use deep indigo; other night skies lerp the day palette toward `Ink` (`0.62` top/mid/clouds, `0.55` bottom, `0.40`/`0.30` ground).
2. **Stars:** 70 deterministic twinkling circles at night (hidden during `Rain` and `Thunder`).
3. **Sun or Moon:** Sun with pulsing radial glow and 14 rotating rays on `Clear` days (dimmed on `Haze` / `PartlyCloudy`), or cratered moon at night.
4. **Clouds:** Pre-combined union `Path` silhouette (`2` Clear, `3` Haze, `5` PartlyCloudy, `8` Overcast/Drizzle/Snow, `9` Rain/Thunder) drifting with `windKmh` and sliding with pager `shift` parallax.
5. **Precipitation:**
   - `Rain` / `Thunder`: 70–260 wind-slanted streaks scaled by `rainMmH` plus 14 expanding ground ripples.
   - `Drizzle`: lighter streaks (`heavy = false`, fixed `0.18f` intensity in `drawRain`, no ripples; the `0.4f` `mmH` argument passed from `SkyScene` is ignored).
   - `Snow`: 90 drifting flakes with horizontal sine sway.
6. **Lightning:** On `Thunder`, a 7.5 s cycle triggers a two-pulse sky flash and jagged polyline bolt. Calm and reduced motion suppress both.
7. **Haze veil:** Warm gold overlay (`#D9B77A`, alpha `(hazeLevel * 0.38f).coerceAtMost(0.5f)`) driven by `hazeFromAir(value)` = `clamp((value - 55) / 120, 0, 1)`.
8. **Skyline & ground:** `skyline.draw(this, Frame(...))` anchored at `horizon = min(h * 0.60f, horizonLimit())`.
9. **Reading scrim:** Vertical dark gradient (`#05060F`, `0%` at `0.30` → `50%` at `0.62` → `82%` at bottom) so white text stays legible over any sky.

## Skylines (`Skylines.kt`, `MarinaBay.kt`, `SingaporeArt.kt`, `CityDetail.kt`)

Every skyline is drawn procedurally using the `Pen` coordinate helper (origin at ground line, `y` pointing up, scaled by `width / 390f`) with two parallax layers (`far`, `near`), lit twinkling windows at night, and blinking aircraft beacons on spires.

`Skylines.forPlace(place)` matches the nearest anchor within its `radiusKm` (using the haversine formula):

- **Global cities (16):** Singapore Bay (`MarinaBay`), Tokyo, London, New York, Paris, Sydney, Amritsar, Delhi, Mumbai, Dubai, Hong Kong, Kuala Lumpur, Shanghai, Istanbul, San Francisco, Toronto.
- **Singapore towns (7):** `singapore-jurong` (Chinese Garden), `singapore-changi` (Changi), `singapore-bishan` (Sky Habitat), `singapore-kallang` (National Stadium), `singapore-sentosa` (Sentosa), `singapore-punggol` (Punggol), `singapore-toa-payoh` (Dragon Playground).
- **Fallbacks:** Anywhere else inside Singapore (`lat 1.15..1.50`, `lon 103.55..104.10`) renders `SingaporeHeartland`; bare `"Singapore"` search results (excluding `here`) resolve to `SingaporeBay`; everywhere else worldwide renders `Generic`.

## Daylight and wind (`ForecastGraphics.kt`)

The daylight card draws a 24-hour cosine solar-elevation wave crossing a dashed horizon line at the place's local sunrise and sunset. By day the sun glows coral above the horizon; at night a muted hollow sun sits below the horizon instead of a decorative moon. The heading shows total daylight length (plus `Open-Meteo` when sources are shown), and the countdown tracks remaining daylight or the next available sunrise. The 24dp wind needle points downwind. “From” names the origin. The speed may come from a pinned station, so the direction estimate carries its own source and age.

## Custom glyphs (`Glyphs.kt`)

All icons are authored stroke drawings at a uniform stroke weight (`~8.5%` of icon size, round caps and joins):
- `Glyph`: `Plus`, `Places`, `Readings`, `Share`, `Close`, `Search`, `ChevronUp`, `ChevronRight`, `Grip`, `Pin`, `Umbrella`, `Offline` (verified in `Glyphs.kt`).
- `SkyGlyph(sky, isDay, size)`: compact cloud/sun/moon/rain/snow/thunder glyphs used in hourly and regional strips.

## Debug sky overrides (`DebugSky.kt`)

Debug builds only (`MainActivity` checks `FLAG_DEBUGGABLE`):

| Intent extra | Type | Effect |
|---|---|---|
| `--es sky <Sky>` | String | Overrides `Sky` (`Clear`, `PartlyCloudy`, `Overcast`, `Haze`, `Drizzle`, `Rain`, `Thunder`, `Snow`) |
| `--ez night <bool>` | Boolean | Forces night (`true`) or day (`false`) palette |
| `--es rain <mmH>` | String (Double) | Forces rain intensity in `mm/h` |
| `--es skyline <id>` | String | Forces any skyline id in `Skylines.ids` (e.g., `tokyo`, `singapore-bishan`, `generic`) |

Example:
```bash
adb shell am start -n uk.sume.brolly.debug/uk.sume.brolly.MainActivity --es sky Thunder --es rain 5 --ez night true --es skyline tokyo
```
