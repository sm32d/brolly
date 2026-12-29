# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Stack

Native Kotlin + Jetpack Compose (user's choice). Custom theme ("Storm Feed" world) with selective Material 3 Expressive pieces (LoadingIndicator, from material3 1.5.0-beta02). Package `uk.sume.brolly`.

## Users

Primary: a commuter glancing at their phone outdoors, asking "will it rain at my stop in the next two hours, is the air OK to be out in?". Secondary: a planner arranging a day or week of outings or travel. Tertiary: health-sensitive people (asthma, allergy, elderly, parents) who need PSI, UV and dengue information for specific places. Priority order is the user's: commuter glance, then planner, then health alerts.

## Product Purpose

A faster, clearer replacement for Singapore NEA's myENV that turns open environmental data (weather, rainfall, temperature, humidity, wind, air quality/PSI/PM2.5, UV, dengue) into answers about the places a person cares about. Success: opening the app answers the glance question in seconds, never blocks, and can later work in other countries.

## Positioning

Station-level truth with visible source and freshness, instead of only summaries. Never blocked: always opens and shows cached data, even offline or when an API is down. Per-place alerts tied to saved places. Works in any country: a common data model with per-country adapters, Open-Meteo as global baseline.

## Operating Context

Used outdoors on a phone, often one-handed, in sun or rain, in short glances. Data comes from free open APIs (see RESEARCH.md): data.gov.sg real-time endpoints (forecasts, PSI, PM2.5, rainfall, temperature, humidity, wind), Open-Meteo (global weather, UV, air quality), InfoDengue (Brazil dengue), US NWS, UK Environment Agency. Rate limits apply (429 seen on rapid calls), so caching is required.

## Capabilities and Constraints

- Singapore first, architecture ready for other countries.
- No account and no tracking; saved places live on the device only.
- Free, open-data only; keyed APIs (OpenAQ, AirNow) later via a small proxy.
- English first, i18n-ready (Singapore also uses Chinese, Malay and Tamil).
- Known data gaps: Singapore UV, lightning and dengue-cluster endpoints returned 404; dengue incidence dataset is yearly only. Open-Meteo is free for non-commercial use only (10,000 calls/day).
- Decided: custom component styling with selective Material 3 Expressive pieces (e.g. loading indicator); animation and transition quality is a top priority; tablet is not required for v1.
- Decided: notifications arrive via on-device WorkManager polling (no Firebase, no Play services, no server); see `ROADMAP.md`.
- Undecided: monetisation.

## Brand Commitments

The app is called **Brolly** (chosen by the user; availability and trademark not checked). One coral action colour (#FF5A36) for pressable items; umbrella launcher icon. It must not imitate NEA or government branding.

## Evidence on Hand

RESEARCH.md: Play Store review findings for myENV (3.8 stars, 6.04K reviews; update-loop bug v3.1.44, features lost from weather@sg, rigid place lists, clutter) and the tested API list. No usage data, analytics or user interviews exist; do not invent any.

## Product Principles

1. Answer the glance question first; detail is one step deeper, never in the way.
2. Always open: cached data over spinners, no blocking gates, no hard version walls.
3. Show the source: every reading carries its station, time and origin.
4. Places over regions: alerts and summaries attach to the user's saved places.
5. Country-agnostic core: no Singapore assumptions in the data model or layout.

## Accessibility & Inclusion

Material 3 contrast roles, 48dp targets, sp type that follows system font size, dark theme as a first-class scheme. Must stay readable in bright sunlight. i18n-ready strings including longer and non-Latin scripts. No colour-only encoding of air-quality or alert levels.
