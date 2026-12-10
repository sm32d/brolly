# Research: a better myENV (Singapore NEA app), extendable worldwide

Date researched: 2026-12-10. Endpoint checks were single calls with no API key.

## 1. What's wrong with myENV (Google Play)

Listing: 3.8 stars, 6.04K reviews, 500K+ downloads. Distribution is polarised: 3,295 five-star, 770 four, 245 three, 228 two, 1,245 one-star.
Caveat: I read only the first ~20 reviews that loaded ("most relevant" order), not all 6,040. Treat proportions as rough.

### Pain points
1. **Update loop / hard version gate (most recent 1-star reviews, Nov 2026, v3.1.44).** App says "outdated, please update" even after update, reinstall, cache clear. All functions blocked behind the prompt. Reported on Android; one reviewer says iOS was fine.
2. **Features lost from the retired weather@sg app (2021 reviews, still top "relevant").**
   - Humidity shown only as a range, not a reading.
   - No island-wide list of rain / temperature / humidity readings by station.
   - Hawker centre list lost alphabetical / nearby / search sorting, and the at-a-glance "closed for cleaning/renovation" view.
   - Favourites replaced those features; described as "rigid".
3. **Consolidation clutter.** The 2021 relaunch merged NEA, PUB and SFA info into one app; App Store reviewers and aggregators call the UI cluttered, the map often obscured, and note lost wind/lightning detail and multi-hour forecasts (aggregator claims, lower confidence).
4. **Forecast trust.** One reviewer says forecasts are inaccurate and cites NZ's met service as the benchmark.
5. Minor: App Store review about back-swipe not working.

### What users like
- Place-based alerts (alerts for places you plan to go).

### Design opportunities
- Never block the app behind a version check; degrade gracefully and keep cached data visible.
- Show raw station readings (list and map), not just summaries.
- Strong search / sort / status for places (hawker centres etc.).
- Per-place alerts as a first-class feature.
- Show data freshness and source so forecasts feel trustworthy.
- Uncluttered, task-first IA instead of one-agency-per-tab.

## 2. Singapore open data (data.gov.sg)

Base: `https://api-open.data.gov.sg/v2/real-time/api/<name>` (dev guide: https://guide.data.gov.sg/developer-guide/real-time-apis). Response headers include `access-control-allow-origin`, so browser calls should work.

| Endpoint | Result |
|---|---|
| `two-hr-forecast` | 200, per-area forecast with lat/long |
| `twenty-four-hr-forecast` | 200 |
| `four-day-outlook` | 200 |
| `psi` | 200, regional: 24h PSI, NO2, PM10, etc. |
| `pm25` | 200 |
| `rainfall`, `air-temperature`, `relative-humidity`, `wind-speed`, `wind-direction` | 200 (station readings) |
| `uv` | 404 "REAL_TIME_API_DATA_NOT_FOUND" (a data.gov.sg page said UV was unavailable upstream) |
| `lightning` and a guessed `lightning-observation` | 404 |
| `dengue-clusters` (guessed path) | 404 |
| Dengue incidence dataset `d_8763ae81...` via `data.gov.sg/api/action/datastore_search` | 200, but only 9 yearly rate rows (starts 2007): too coarse |
| Old `api.data.gov.sg/v1/environment/psi` and `/2-hour-weather-forecast` | 200 (still alive) |

Notes
- No key was required, despite the docs mentioning keys. May change.
- First rapid burst returned 429 on rainfall / temp / humidity / wind. Retried with ~6 s spacing: all 200. Plan on caching or a thin proxy.
- Not found: an official live dengue cluster API. Needs a catalogue check on data.gov.sg before relying on it.

## 3. Worldwide (no-key probe)

| Source | Status | Coverage / notes |
|---|---|---|
| Open-Meteo forecast (https://open-meteo.com/) | 200 | Global, includes UV. Free for non-commercial use, up to 10,000 calls/day. |
| Open-Meteo air quality | 200 | Global; US AQI, EU AQI, PM2.5. |
| US NWS `api.weather.gov` | 200 | US only; needs a User-Agent header; alerts as GeoJSON. |
| UK Environment Agency flood monitoring | 200 | UK floods. |
| Bright Sky (German weather service data) | 200 | Germany. |
| InfoDengue `info.dengue.mat.br/api/alertcity` | 200 | Brazil, per municipality, weekly: estimated cases, Rt, alert level. Best dengue source found. |
| OpenAQ v3 | 401 | Needs a free key; global station-level air quality. |
| AirNow (US) | 401 | Needs a free key. |

Not verified: Copernicus/CAMS, ECDC, WHO feeds, other countries' dengue feeds. OpenDengue (https://opendengue.github.io/master-repo/index.html) is country-level historical only; licence not checked.

### Suggested architecture
- Common provider interface (weather, air quality, alerts, health) with a per-country adapter.
- Open-Meteo as the global baseline; official national feeds layered on where they exist (SG data.gov.sg, US NWS/AirNow, UK EA, Brazil InfoDengue).
- Caching/proxy layer for rate limits and for keyed APIs (OpenAQ, AirNow).
- Check Open-Meteo's non-commercial limit before any monetisation.

## 4. Open questions
- Read all/most Play Store and App Store reviews (current sample is small).
- Walk through the real app to confirm the UI/UX issues first-hand.
- Find current Singapore sources for UV, lightning, dengue clusters, and hawker centre / cleaning-closure data.
- Verify licences (Singapore Open Data Licence, Open-Meteo terms, InfoDengue terms).
