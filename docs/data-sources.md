# Data sources and freshness

Brolly merges a global forecast baseline (**Open-Meteo**) with optional country adapters (currently **Singapore** via `data.gov.sg`) into a single country-agnostic `PlaceWeather` model. No API keys are used.

## Provider summary

Background rain checks update an existing weather report without changing its five-minute refresh clock. Singapore checks reuse the area outlook and, when end notices are enabled, the nearby gauge readings with the pinned station first. Elsewhere the current 15-minute interval supplies a modelled rate (interval total × 4 in mm/h) and sky code. The countdown uses the start of the next wet interval and remains relative to the original report time. A gap ends the usable forecast window.

Rain alerts run independently of widget updates. Singapore uses only the NEA two-hour area outlook for new rain risk. A new wet forecast triggers once until a fresh non-wet outlook resets it. Optional end notices require a fresh wet gauge sample and two subsequent dry samples from the same station at least five minutes apart, within one hour of rain. Missing or delayed readings cannot confirm an end.

Elsewhere the worker requests Open-Meteo 15-minute precipitation totals and weather codes. Each timestamp closes an interval. The worker compares the last completed interval with up to 30 minutes of upcoming transitions. A wet interval starts at 0.1 mm, and two consecutive zero totals support an end prediction. Missing and frozen intervals interrupt the comparison.

| Provider | Coverage | Used for | Cache / pacing | Licence / terms |
|---|---|---|---|---|
| [Open-Meteo](https://open-meteo.com) forecast API | Global | Temperature, feels-like, humidity, precipitation, wind speed/direction, UV, sky code, day/night, 48 h hourly forecast, 15-min precipitation, 7-day forecast, timezone | Per-place cache via `Repository` (5 min refresh rule) | CC BY 4.0; free API is **non-commercial only** (10,000 calls/day) |
| Open-Meteo air-quality API | Global | Current US AQI plus PM2.5, PM10, NO₂, O₃, SO₂ and CO (fallback when a local adapter has no air quality) | Per-place cache | Same as above |
| Open-Meteo geocoding API | Global | Place search (top 8 results, `language=en`) | 350 ms debounce in `PlaceSearch` | Same as above |
| [data.gov.sg](https://data.gov.sg) v2 real-time APIs | Singapore (`lat 1.15..1.50`, `lon 103.55..104.10`) | Station readings (temp, rainfall, humidity, wind), regional 24h PSI and 6 pollutants (plus sub-indices), 2-hour area forecast, 24-hour regional periods, 4-day outlook | Shared in-memory snapshots + 450 ms mutex pacing + 15 s failure cooldown | Singapore Open Data Licence |

## Open-Meteo adapter (`OpenMeteo.kt`)

### Endpoints
- **Forecast:** `https://api.open-meteo.com/v1/forecast` requesting:
  - `current`: `temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m,wind_direction_10m,is_day,uv_index`
  - `hourly`: `temperature_2m,precipitation_probability,precipitation,weather_code,is_day`
  - `minutely_15`: `precipitation,weather_code` with `forecast_minutely_15=8`
  - `daily`: `weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset` with `forecast_days=7`. Solar times are cached separately so today's local events remain available alongside the NEA outlook.
  - `timezone=auto&timeformat=unixtime`
- **Air quality:** `https://air-quality-api.open-meteo.com/v1/air-quality` requesting `current=us_aqi,pm2_5,pm10,nitrogen_dioxide,sulphur_dioxide,ozone,carbon_monoxide&timeformat=unixtime`. Values are stored in `µg/m³` except CO, which is converted from `µg/m³` to `mg/m³` (matching NEA) and marked `PollutantWindow.Current`.
- **Geocoding:** `https://geocoding-api.open-meteo.com/v1/search?name=<query>&count=8&language=en`.

### Parsing rules and quirks
- **Hourly precipitation alignment:** Open-Meteo reports `hourly.precipitation` and `hourly.precipitation_probability` as the value for the *preceding* hour. `OpenMeteo.parse` reads index `i + 1` for the hour starting at `times[i]`. Missing precipitation values stay marked `rainKnown = false` (never coerced silently to dry).
- **Current rain rate:** `current.precipitation` is converted to `mm/h` via `value * 3600 / interval` (defaulting `interval` to `900` seconds when omitted).
- **Upcoming rain timing:** Searches `minutely_15` entries strictly after `nowMs` with `precipitation >= 0.1` mm; if absent, falls back to the first of the next 24 hours with `rainMm >= 0.2`. Sets `snowNext = true` when the upcoming event maps to `Sky.Snow`.
- **WMO weather code mapping (`skyFromWmo`):**
  - `0, 1` → `Clear`
  - `2` → `PartlyCloudy`
  - `3` → `Overcast`
  - `45, 48` → `Haze`
  - `51, 53, 55, 56, 57` → `Drizzle`
  - `61, 63, 65, 66, 67, 80, 81, 82` → `Rain`
  - `71, 73, 75, 77, 85, 86` → `Snow`
  - `95, 96, 99` → `Thunder`
  - Any other code → `Overcast`

## Singapore adapter (`Singapore.kt`)

Base URL: `https://api-open.data.gov.sg/v2/real-time/api`.

### Endpoints fetched concurrently
1. `air-temperature` (cadence `5 min`, unit `°C`)
2. `rainfall` (cadence `5 min`, **scaled × `12.0`** from 5-min total mm to `mm/h`)
3. `relative-humidity` (cadence `5 min`, unit `%`)
4. `wind-speed` (cadence `5 min`, **scaled × `1.852`** from knots to `km/h`)
5. `psi` (cadence `60 min`, uses `psi_twenty_four_hourly` for nearest of NEA's 5 regions plus `pm25_twenty_four_hourly`, `pm10_twenty_four_hourly`, `no2_one_hour_max`, `o3_eight_hour_max`, `so2_twenty_four_hourly`, `co_eight_hour_max` and published sub-indices; CO values reported as `0 mg/m³` with a non-zero sub-index display as `< 1 mg/m³`)
6. `two-hr-forecast` (nearest area forecast; valid only while `validUntil > now` and `now - updatedMs <= 30 min`)
7. `twenty-four-hr-forecast` (period forecasts mapped to nearest of 5 region centers: `central`, `east`, `north`, `south`, `west`, keeping up to 4 future periods)
   The Regional tab keeps unexpired periods when the separate two-hour feed lapses. Umbrella advice still requires a fresh nowcast to use regional guidance, otherwise it falls back to observations and hourly forecasts.
8. `four-day-outlook` (daily highs/lows, sky, and NEA summary line)
9. `pm25` (hourly regional `pm25_one_hourly` in µg/m³)

For each station-based kind, the adapter keeps the **3 nearest stations** plus any user-pinned station (`p.pinned[kind]`).

### Caching, pacing, and resilience
- **Shared snapshots:** National feeds are cached in memory across all Singapore places:
  - Live feeds: `4 min` TTL (`TTL_MS`).
  - `twenty-four-hr-forecast` and `four-day-outlook`: `30 min` TTL.
  - `rainfall`: dynamically rechecked at `(observed + 10 min)` clamped to `[fetched + 20 s, fetched + 4 min]` so a delayed batch is re-polled quickly instead of sitting in cache for another 4 minutes.
  - Fallback stale window: up to **6 hours** (`STALE_OK_MS`) when a request fails (except `two-hr-forecast` and `twenty-four-hr-forecast`, which throw instead of serving stale forecasts).
- **Per-path request coalescing:** Concurrent callers wait on `requests[path]` mutex so each feed downloads once.
- **Global pacing:** `awaitTurn()` serializes outbound calls with a `450 ms` gap. On HTTP `429`, `resumeAt` advances by `1500 ms` and the request retries once.
- **Failure cooldown:** Any failed path records `SystemClock.elapsedRealtime()` and refuses retries for `15 s` (`retryDelayMs`).

## Merging precedence (`Repository.refresh`)

1. Open-Meteo and Singapore (if `Singapore.covers(p)`) run concurrently via `async`.
2. If Open-Meteo fails completely, Singapore can still render if a non-stale local temperature reading exists (synthesizing `Sky.Overcast` and daytime from `Asia/Singapore` hour `7..18`).
3. Fresh (non-stale) readings from Singapore are ordered so any user-pinned station moves to index 0 and drives the hero. Air quality keeps its row even when stale.
4. **No regression on partial refresh:** If the cached `PlaceWeather` matches the same coordinates and holds a non-stale measured rain gauge newer than the incoming reading (or incoming is missing), the previous gauge list is preserved.
5. Missing metric kinds fall back to Open-Meteo readings marked `modelled = true` with `station = "Forecast model"` (or `"Air quality model"` for air quality). UV in Singapore always comes from Open-Meteo.
6. **Sky resolution:** A nearby rain gauge overrides forecast sky in both directions:
   - Gauge `>= 0.3 mm/h`: `Thunder` if either source says thunder, `Rain` if `>= 2.5 mm/h`, otherwise `Drizzle`.
   - Gauge `< 0.3 mm/h` while forecast is wet (`Rain`, `Thunder`, `Drizzle`): downgraded to `Overcast`.
7. **Rain countdown:** If `rainMmH >= 0.1`, `minutesToRain = 0`; otherwise uses `OpenMeteo`'s `minutesToUpcomingRain` (never reports `0` from the model when a dry gauge overrules it).

## Freshness state machine (`Reading.freshness`)

| Condition | Result | Meaning |
|---|---|---|
| `kind == "rain"`, `!modelled`, `source == "NEA via data.gov.sg"`, age `> 30 min` | `Stale` | Out of date |
| `kind == "rain"`, `!modelled`, `source == "NEA via data.gov.sg"`, age `> 10 min` | `Delayed` | Gauge hasn't sent its next batch yet |
| `kind == "rain"`, `!modelled`, `source == "NEA via data.gov.sg"`, age `<= 10 min` | `Live` | Measured recently |
| Any reading with `ageMinutes > cadenceMin * 2` | `Stale` | Out of date |
| `modelled == true` | `Model` | Forecast model estimate |
| Otherwise | `Live` | Measured recently |

Additional freshness checks:
- `PlaceWeather.hasFreshNowcast(now)`: requires `neaTiming == true`, `now < nowcastEnd`, `neaUpdatedMs > 0`, and `now - neaUpdatedMs <= 30 min`.
- `HomeForecast`: hides live umbrella/snow advice once `now - fetchedAtMs >= 60 min`.
- `Headline`: switches leading sentence to `"Last update <age>."` once `elapsed >= 60 min`.

## Air quality and UV bands

| Band | Singapore PSI | US AQI | UV index |
|---|---|---|---|
| Good / Low | `0–50` | `0–50` | `< 3` |
| Moderate | `51–100` | `51–100` | `3 to < 6` |
| Unhealthy for sensitive groups | — | `101–150` | — |
| Unhealthy / High | `101–200` | `151–200` | `6 to < 8` |
| Very Unhealthy / Very High | `201–300` | `201–300` | `8 to < 11` |
| Hazardous / Extreme | `301+` | `301+` | `11+` |

The [NEA PSI](https://www.nea.gov.sg/our-services/pollution-control/air-pollution/faqs) has five categories, while [US AQI](https://www.airnow.gov/aqi/aqi-basics/) has six. Use the actual reading scale, including Open-Meteo AQI when PSI is unavailable, not the place’s country.

Singapore’s [hourly PM2.5 feed](https://data.gov.sg/datasets/d_e1058d6974c877257e32048ab128ad83/view) uses its own region metadata and observation time. It is cached as a separate `pm25` reading even when PSI is unavailable. A partial refresh retains the newer usable observation at the same coordinates. The home and Readings tiles share the hourly freshness check. The 24-hour PM2.5 sub-index stays in the PSI breakdown. The hourly bands and activity guidance follow [Singapore MOH](https://www.moh.gov.sg/others/haze/).

## Display-only unit conversion (`Fmt`)

Internal values are always stored and compared in metric (`°C`, `mm/h`, `km/h`). `Fmt` (`app/src/main/java/uk/sume/brolly/ui/Units.kt`) reads `UserSettings.prefs` (Compose state) and formats values at render time:
- Temperature: `°C` (default) or `°F` (`c * 9/5 + 32`).
- Rain rate: `mm/h` (default) or `in/h` (`mmH / 25.4`).
- Wind speed: `km/h` (default), `mph` (`kmh * 0.621371`), or `m/s` (`kmh / 3.6`).

## Known upstream gaps

From `RESEARCH.md` (probed without API keys on 2026-12-10):
- `data.gov.sg` v2 returned `404` for `uv`, `lightning`, and guessed `dengue-clusters` paths.
- Dengue incidence dataset `d_8763ae81...` contains yearly rows only (since 2007).
- `OpenAQ v3` and `AirNow` returned `401` (require API keys and a proxy).
- Other researched free endpoints not yet wired into adapters: US NWS (`api.weather.gov`), UK Environment Agency flood monitoring, Bright Sky (Germany), InfoDengue (Brazil).
