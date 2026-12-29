<div align="center">

# ☂️ Brolly

### Will you need a brolly?

**Singapore station weather, global forecasts and air quality —**
**each saved place as a full-screen, living sky.**

[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Licence: GPL v3](https://img.shields.io/badge/Licence-GPLv3-blue.svg)](LICENSE)
[![Website](https://img.shields.io/badge/Website-brolly.sume.uk-0EA5E9)](https://brolly.sume.uk)

[**Closed test**](https://play.google.com/apps/testing/uk.sume.brolly) ·
[Website](https://brolly.sume.uk) ·
[Roadmap](ROADMAP.md) ·
[Privacy](https://brolly.sume.uk/privacy/) ·
[Releases](https://github.com/sm32d/brolly/releases)

</div>

---

Brolly started as a rethink of Singapore's myENV app. Instead of a dashboard of
cards, each place you save gets a full-screen sky drawn from its real conditions —
palette by time of day, sun or moon, stars, parallax clouds, rain with ripples,
snow, lightning, haze and a skyline. Swipe sideways between places; scroll down
for the readings behind the headline.

It works anywhere in the world through a global baseline, and uses richer local
data where an adapter exists. Singapore is first.

## ✨ What it does

- **A living sky per place** — the scene is drawn, not photographed, and follows
  the actual weather: clear, partly cloudy, overcast, haze, drizzle, rain,
  thunder and snow, day and night.
- **Singapore station weather** — station-level readings and NEA forecasts from
  [data.gov.sg](https://data.gov.sg): rainfall, temperature, PSI and UV where
  available. Choose which nearby station to follow.
- **Global forecasts** — hourly and daily weather, wind, humidity, UV and air
  quality from [Open-Meteo](https://open-meteo.com), for any town or
  neighbourhood you search for.
- **Honest freshness** — every reading says how it was obtained and how old it
  is. Solid line = measured, dashed = modelled, short = stale. Source names are
  shown, never assumed.
- **Places you control** — search, save, drag to reorder, swipe to remove with
  Undo. Optional *My location* follows where you are; approximate location works.
- **Works offline** — the last good readings are cached and clearly labelled
  with their age.
- **Private by design** — no accounts, no advertising, no analytics trackers.
  Saved places and settings stay on your phone.

## 📡 Data sources

| Source | Used for | Licence / terms |
|---|---|---|
| [Open-Meteo](https://open-meteo.com) | Global forecast, air quality, geocoding | CC BY 4.0; the free API is for non-commercial use, so check their terms before shipping commercially |
| [data.gov.sg](https://data.gov.sg) real-time APIs | Singapore station readings (temperature, rain, PSI, UV) | [Singapore Open Data Licence](https://data.gov.sg/open-data-licence) |

No API keys are needed — every call runs from the user's phone, so only
key-free APIs are acceptable. Adding a country means writing one adapter in
`app/src/main/java/uk/sume/brolly/data/` that returns the same `PlaceWeather`
model. See [docs/data-sources.md](docs/data-sources.md).

## 🚀 Get it

**Meanwhile, grab the APK from the
[latest GitHub release](https://github.com/sm32d/brolly/releases/latest)** —
no tester list needed.

Brolly is also in **closed testing on Google Play**. Closed tests aren't
public: your Google account has to be on the tester list before the
[opt-in link](https://play.google.com/apps/testing/uk.sume.brolly) works.
Testers currently come via the AppHive and Testers Community Google Groups —
or email [brolly@sume.uk](mailto:brolly@sume.uk) and ask to be added.

Or build it yourself — see below. Feedback is very welcome at
[brolly@sume.uk](mailto:brolly@sume.uk) or via
[issues](https://github.com/sm32d/brolly/issues), especially anything about
weather data, location or place search.

## 🛠️ Build

Requirements: JDK 17+, Android SDK (API 37 platform), an Android 8.0+ (API 26)
device or emulator.

```bash
./gradlew :app:installDebug
```

Create `local.properties` with your SDK path if Android Studio hasn't
(`sdk.dir=...`). The file is git-ignored.

Debug builds accept intent extras to force a scene, which is handy for art work:

```bash
adb shell am start -n uk.sume.brolly/.MainActivity --es sky Rain --es rain 4 --ez night true
```

`sky` is one of `Clear, PartlyCloudy, Overcast, Haze, Drizzle, Rain, Thunder, Snow`.

More detail: [docs/development.md](docs/development.md) ·
[docs/architecture.md](docs/architecture.md) ·
[docs/ui-and-scenes.md](docs/ui-and-scenes.md)

## 📚 Docs

- [PRODUCT.md](PRODUCT.md) — who it is for and what it must do
- [ROADMAP.md](ROADMAP.md) — what is coming next, and what is deliberately not planned
- [DESIGN.md](DESIGN.md) — the visual system ("Storm Feed")
- [RESEARCH.md](RESEARCH.md) — what is wrong with myENV, and which open APIs work

## 🗺️ Status

**Beta.** In closed testing; production needs the usual 12 testers × 14 days.

Next up: alerts, air-quality pollutant detail, Simplified Chinese and a rain map
— see [ROADMAP.md](ROADMAP.md) for the full plan, including what is parked and
what will never be built.

---

<div align="center">

Data from [Open-Meteo](https://open-meteo.com) and [data.gov.sg](https://data.gov.sg).
Brolly is not affiliated with or endorsed by the National Environment Agency or any data provider.

**[GNU General Public License v3.0](LICENSE)**

</div>
