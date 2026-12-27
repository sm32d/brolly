# Voice and tone

Status: confirmed

## Principles
- Be direct and honest about what the app knows, how old it is, and where it came from. State uncertainty plainly instead of hiding gaps behind confident wording.
- Lead with plain-language answers to the glance question, then offer supporting numbers and source details.
- Explain errors with a concrete cause and next action (never cutesy apologies).
- Avoid repeating or implying official government/NEA endorsement; credit data sources neutrally ("Data from …", "NEA's outlook").
- Note: grounded in `strings.xml`, `HomeForecast.kt`, `PRODUCT.md`, and confirmed owner preferences (sentence-case/contractions follow existing copy with no strict mandate).

## Terminology
- "Brolly" across **all** English locales (umbrella advice, e.g., "Take a brolly", "Pack a brolly for later", "No brolly needed for now"), except for snow ("Snowing now", "Snow on the way").
- "Measured" (recent station reading), "Estimated" (forecast model), "Delayed" (late NEA rain gauge), "Out of date" (stale reading).
- "Places" (not "favourites" or "bookmarks") and "Readings" (not "telemetry" or "metrics").
- Plain-language air and UV bands paired with numbers: "good", "moderate", "unhealthy for sensitive groups" (US AQI only), "unhealthy", "very unhealthy", "hazardous"; "low", "moderate", "high", "very high", "extreme".
- "Calm" vs "Follow system" for motion settings.
- **Banned terms:** `"Oops!"` / `"Uh oh"` / `"Something went wrong"` (state the concrete cause and next step instead), `"Live"` for modelled or delayed readings, `"Guaranteed"` / `"100%"` rain promises for estimated 15-minute model timing, `"Favourites"` / `"Bookmarks"` (use `"Places"`), and `"Telemetry"` / `"Metrics"` (use `"Readings"`).

## Do and don't
- Do: "Can't reach the weather sources" / "Check your connection. This place will appear as soon as it loads." (`app/src/main/res/values/strings.xml`)
- Do: "Rain update unavailable." / "Last update 2 h ago." (`app/src/main/java/uk/sume/brolly/ui/Headline.kt`)
- Do: "Your picked station is out of range right now, so the nearest is shown." (`app/src/main/res/values/strings.xml`)
- Do: "Take a brolly" / "Rain likely around 4:00 PM." (`app/src/main/java/uk/sume/brolly/ui/HomeForecast.kt`)
- Don't: "Snowing now" phrased as "Take a brolly" (`app/src/androidTest/java/uk/sume/brolly/WeatherTest.kt` guards this).
- Don't: claim finer than 15-minute rain timing (`roundTo15` in `app/src/main/java/uk/sume/brolly/ui/Headline.kt`).
- Don't: claim a cached reading is live or show model values as station readings.

## Languages
English is the sole language currently shipped (`app/src/main/res/values/strings.xml`). **Simplified Chinese** is the planned first translation (with Malay and Tamil noted in `PRODUCT.md` as additional Singapore languages).
