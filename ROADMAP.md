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
  countdown, 7-day daily forecast, and today's sunrise/sunset daylight arc in
  local time.
- Singapore layer: station-level temperature, rainfall, humidity and wind
  readings (pin your preferred station), wind direction compass, NEA PSI,
  two-hour area nowcast in the regional strip, 24-hour regional periods, and a
  4-day outlook.
- Global layer: Open-Meteo forecast and US AQI fallback, worldwide place search.
- Trust layer: adaptive Readings grid with station picker and optional **Show
  sources** switch, calm monochrome freshness icons (shape and words, never
  colour alone), cache-first launch that works offline, and externalized UI
  strings ready for localization.
- Opt-in per-place **rain alerts** for fixed saved places via on-device
  WorkManager polling (no Firebase, no Play services, no server). Singapore uses
  NEA area forecasts and optional gauge-based end notices; elsewhere Open-Meteo
  estimates changes up to 30 minutes ahead.
- Seven configurable home-screen widgets sharing one refresh schedule, with
  sky/skyline watermarks and `Hourly`/`Daily` data curves.
- Redesigned Settings, Space Grotesk Light hero numeral (SIL OFL 1.1), unit
  settings (°C/°F, mm/h/in/h, km/h/mph/m/s), Calm motion mode (lightning
  disabled), unified `Coral` accent, dynamic type, and 48dp touch targets.

## Phase 1 — Small wins *(shipped in v1.0.0-beta.3)*

Completed:

- **Wind direction** in Readings, showing where the wind comes from, a downwind
  compass arrow, and the source/age of the direction estimate.
- **Today's sunrise and sunset** daylight arc in the daily forecast, in the
  place's local time.
- **String externalization**, bundled **Space Grotesk Light** (SIL OFL 1.1) for
  the hero numeral, and lightning flashes switched off under Calm/reduced
  motion.

Deliberately not changing: the forecast stays at 7 days. A longer horizon from a
single model reads as more precise than it is.

## Phase 2 — Alerts and notifications *(partially shipped in v1.0.0-beta.3)*

The highest-value gap versus every well-reviewed weather app: warnings that
reach you without opening the app.

- **Shipped:** **Rain alerts** for fixed saved places, with per-place on/off
  controls, notification channels, optional rain-ending/stopped notices, and
  honest lead-time copy. Singapore uses NEA area forecasts and nearby gauges;
  elsewhere, Open-Meteo estimates changes up to 30 minutes ahead. Delivery runs
  on-device via WorkManager (15-minute minimum interval) — no Firebase, no Play
  services, no server.
- **Next:** **Severe weather alerts** from verified official feeds where
  available. See [coverage research](docs/severe-weather-feeds.md).

## Phase 3 — Air quality depth *(implemented, pending release)*

- **Per-pollutant breakdown** (PM2.5, PM10, NO₂, O₃, SO₂, CO) pulled from
  Singapore's existing PSI feed (including published sub-indices and the main
  driver) and Open-Meteo's extended air-quality call globally.
- PM2.5 glance summary on the Air quality tile, plus expandable pollutant rows,
  averaging windows, and health-sensitive guidance for asthma, allergy and
  heart/lung audiences inside the air-quality sheet.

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
