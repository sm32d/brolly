# Product overview

Status: confirmed

## What it is
Brolly is a native Android weather and air-quality app (`uk.sume.brolly`) that turns free open environmental data into a live, code-drawn sky per saved place with explicit source and freshness indicators. It works globally via Open-Meteo and layers Singapore station-level readings and NEA forecasts from `data.gov.sg`.

## Who it is for
People checking outdoor weather and air quality on a phone, starting with Singapore commuters and extending worldwide:
- Commuters glancing outdoors ("will it rain soon, is the air OK?").
- Planners checking hourly and multi-day outlooks for outings or travel.
- Health-sensitive users monitoring PSI/AQI and UV for specific places.

## What it is not
- Not an official NEA or government app, and must not imitate government branding.
- Not an account-based or cloud-synced service; saved places and settings stay on the device only.
- Not a hawker-centre directory, dengue-cluster tracker, or backend-proxied keyed-API app (OpenAQ, AirNow are out of scope).
- Planned for future releases: official severe-weather warnings, a rain map and tablet layouts. See `ROADMAP.md` for the confirmed phase order.

## Core flows
- On first launch, opt into current location ("Use my location") or search for a city/neighbourhood via Open-Meteo geocoding.
- Swipe horizontally between saved places (with the Places management page on the far left) and view the live sky, hero temperature, plain-language headline, and metric chips.
- Scroll vertically inside a place to read the brolly recommendation, regional/hourly forecast, multi-day temperature range bars, and grouped station readings.
- Tap a reading group to inspect nearby stations, pin a preferred station to drive the hero, or open explanation sheets for reading freshness and air/UV scales.
- Open Places to search and add cities, drag to reorder, swipe left to remove (with 5-second Undo), pull to refresh all places, or open Settings.
- Open Settings to switch units (`°C`/`°F`, `mm/h`/`in/h`, `km/h`/`mph`/`m/s`), choose motion mode (`Follow system` / `Calm`), review freshness bars, and view open-data attributions and licence.
- Share the current place's weather headline via the Android share sheet.
- In Settings → Rain alerts, save a fixed copy of the current spot and opt into rain notifications per place. End notices are optional. The moving location is excluded.
