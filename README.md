# Brolly

A weather and air-quality app for Android where each saved place is a full-screen, live sky. Swipe sideways between places; scroll down for the readings behind the headline (temperature, rain, PSI, UV, wind, humidity). Built with Kotlin and Jetpack Compose.

Brolly started as a rethink of Singapore's myENV app. It works anywhere in the world through a global baseline, and uses richer local data where an adapter exists.

## What it does

- **A live sky per place.** The scene is drawn, not photographed: palette by time of day, sun or moon, stars, parallax clouds, rain with ripples, snow, lightning, haze and a skyline. It follows the real conditions.
- **Honest freshness.** Every reading says how it was obtained. Solid line = measured, dashed = modelled, short = stale. Source names are shown, never assumed.
- **Places you control.** Search any city or neighbourhood, drag to reorder, swipe to remove with Undo.
- **Works offline.** The last good readings are cached and labelled as such.

## Data sources

| Source | Used for | Licence / terms |
|---|---|---|
| [Open-Meteo](https://open-meteo.com) | Global forecast, air quality, geocoding | CC BY 4.0; the free API is for non-commercial use, so check their terms before shipping commercially |
| [data.gov.sg](https://data.gov.sg) real-time APIs | Singapore station readings (temperature, rain, PSI, UV) | [Singapore Open Data Licence](https://data.gov.sg/open-data-licence) |

No API keys are needed. Adding a country means writing one adapter in `app/src/main/java/uk/sume/brolly/data/` that returns the same `PlaceWeather` model.

## Build

Requirements: JDK 17+, Android SDK (API 37 platform), an Android 8.0+ (API 26) device or emulator.

```
./gradlew :app:installDebug
```

Create `local.properties` with your SDK path if Android Studio hasn't (`sdk.dir=...`). The file is git-ignored.

Debug builds accept intent extras to force a scene, which is handy for art work:

```
adb shell am start -n uk.sume.brolly/.MainActivity --es sky Rain --es rain 4 --ez night true
```

`sky` is one of `Clear, PartlyCloudy, Overcast, Haze, Drizzle, Rain, Thunder, Snow`.

## Docs

- [PRODUCT.md](PRODUCT.md): who it is for and what it must do
- [DESIGN.md](DESIGN.md): the visual system ("Storm Feed")
- [RESEARCH.md](RESEARCH.md): what is wrong with myENV, and which open APIs work

## Status

Early. Not built yet: severe-weather alerts, rain map, dengue clusters, unit settings, tablet layouts, other country adapters.

Not affiliated with or endorsed by the National Environment Agency or any data provider.

## Licence

[GNU General Public License v3.0](LICENSE)
