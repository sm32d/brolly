# Roadmap

Brolly is free, open source (GPLv3), and built entirely on open data. This is what
we're building next, what is parked, and what we have deliberately decided not to
do. Phases ship when they are honest and tested — no dates, no version gates.

Guiding principles (unchanged):

1. Answer the glance question first; detail is one step deeper, never in the way.
2. Always open: cached data over spinners, no blocking gates.
3. Show the source: every reading carries its station, time and origin.
4. Places over regions: alerts and summaries attach to the user's saved places.
5. Country-agnostic core: no Singapore assumptions in the data model or layout.
6. On-device only: no accounts, no tracking, no cloud sync, no keyed APIs.

## Shipped today

- Full-screen, code-drawn live sky per saved place — 8 conditions, day/night, 23
  city skylines plus 7 Singapore towns, all honoring reduced motion.
- Current conditions, 48-hour hourly forecast, 15-minute rain nowcast with
  countdown, and a 7-day daily forecast.
- Singapore layer: station-level temperature, rainfall, humidity and wind
  readings (pin your preferred station), NEA PSI, two-hour area nowcast, 24-hour
  regional periods, and a 4-day outlook.
- Global layer: Open-Meteo forecast and US AQI fallback, worldwide place search.
- Trust layer: freshness encoded by shape and words (never colour alone),
  visible source attribution, cache-first launch that works offline.
- Seven configurable home-screen widgets sharing one refresh schedule.
- Unit settings (°C/°F, mm/h/in/h, km/h/mph/m/s), Calm motion mode, dark-first
  theme, dynamic type, and 48dp touch targets throughout.

## Phase 1 — Small wins

Data the app already fetches (or can fetch with one parameter) that users expect:

- **Wind direction** in Readings only. Show where the wind comes from, an arrow
  pointing where it blows, and the source of the direction estimate.
- **Today's sunrise and sunset** in the daily forecast, in the place's local time.
- **String externalization.** Move all remaining hard-coded UI strings to
  `strings.xml`, bundling the Space Grotesk face (SIL OFL 1.1) for the hero
  numeral, and switching lightning flashes fully off under Calm/reduced motion.
  This unblocks localization.

Deliberately not changing: the forecast stays at 7 days. A longer horizon from a
single model reads as more precise than it is.

## Phase 2 — Alerts and notifications

The highest-value gap versus every well-reviewed weather app: warnings that
reach you without opening the app.

- **Rain alerts** for fixed saved places. Singapore uses NEA area forecasts and
  optional gauge-based end notices. Elsewhere, Open-Meteo estimates changes up
  to 30 minutes ahead. Missing data is never reported as dry or wet.
- **Severe weather alerts** from verified official feeds where available.
  See [coverage research](docs/severe-weather-feeds.md).
- Per-place on/off controls, notification channels, and honest lead-time copy.
- Delivery is on-device WorkManager polling — no Firebase, no Play services, no
  server. Periodic checks have a minimum interval of 15 minutes. The app says so
  instead of pretending to be instant.

## Phase 3 — Air quality depth

- **Per-pollutant breakdown** (PM2.5, PM10, NO2, SO2, O3, CO). Singapore's PSI
  feed already carries these values and the app currently discards them; the
  global Open-Meteo air-quality call will be extended to match.
- Pollutant rows inside the existing air-quality sheet, with health-sensitive
  copy for the asthma/allergy audience.

## Phase 4 — Simplified Chinese

- First non-English locale (`values-zh-rCN`), built on the externalized strings
  from Phase 1. "Brolly" stays untranslated in every locale. Malay and Tamil are
  candidates afterwards.

## Phase 5 — Rain map

- Global radar via RainViewer's free tiles (attribution shown, in keeping with
  the source-visible principle), with next-hour frame playback — the feature
  users of ad-cluttered apps ask for most.

## Parked

Revisit when there is user evidence, not before:

- **Tablet layouts** — planned for future scope, not required for v1.
- **Places export/backup** — on-device-only means a lost phone loses saved
  places; a manual JSON export keeps the no-cloud promise.
- **Light theme** — dark-first is the current brand commitment; a light scheme
  needs the sky palettes reworked, so this waits for real user feedback.
- **10–14 day forecasts** — declined for now; see Phase 1.

## Not planned

- Accounts, cloud sync, telemetry, or analytics of any kind.
- Keyed APIs (OpenAQ, AirNow) without a small proxy — out of scope while Brolly
  stays free and serverless.
- Imitation of NEA or government branding, ever.

## Influencing this roadmap

Open an issue. Data-source ideas are especially welcome: every adapter must be
free, keyless, and licence-checkable before it joins the roadmap.
