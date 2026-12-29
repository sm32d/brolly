# Official severe-weather feeds

Rain alerts are separate from official warnings. The [Open-Meteo forecast API](https://open-meteo.com/en/docs) documents weather models and weather codes. I could not verify a worldwide official-warning endpoint there. Forecast thresholds must never be labelled as warnings from an authority.

## Recommended rollout

1. **Singapore.** The [Meteorological Service Singapore feed directory](https://www.weather.gov.sg/rss-feed) lists both [CAP alerts](https://www.weather.gov.sg/files/rss/rsscapalert/rsscapalert.xml) and a [heavy rain feed](https://www.weather.gov.sg/files/rss/rssHeavyRain_new.xml). Both returned HTTP 200 and XML in a December 2026 check. The first is an RSS index and the second uses Atom. Inspect a live warning and cancellation before relying on geographic coverage or treating these feeds as equivalent. Check the [MSS terms, section 4](https://www.weather.gov.sg/terms-of-use) for the non-commercial exception and restrictions on modification. Confirm reuse rights for notification excerpts before shipping.
2. **United States.** The [National Weather Service](https://www.weather.gov/documentation/services-web-alerts) supports redistribution and CAP 1.2. A request to [active alerts for a sample point](https://api.weather.gov/alerts/active?point=40.7128,-74.0060) returned HTTP 200 and GeoJSON. Use a descriptive User-Agent, bound the request rate, and respect the service’s polling guidance.
3. **Europe.** [MeteoAlarm](https://api.meteoalarm.org/) lists a public OGC EDR route via MeteoGate and country Atom feeds. Validate country coverage, terms and area matching for the public route. The authenticated redistribution service falls outside Brolly’s keyless scope.
4. **Other regions.** Use the [WMO source directory](https://severeweather.wmo.int/sources.html) to identify issuing authorities. The [WMO coverage notes](https://severeweather.wmo.int/note.html) describe missing or inaccessible feeds. Show unsupported coverage explicitly.

## Acceptance checks before enabling a country

- Validate the issuer, public status, effective time, expiry and geographic scope. Test points inside and outside each warning area and handle region codes when geometry is absent.
- Persist identifiers and references for updates and cancellations. Replace notifications for the same warning, remove expired alerts, and suppress exercises and tests.
- Show issuer, severity in words, local validity window and a link to the original bulletin. Distinguish a successful empty response from missing data.
- Use an independent opt-in channel. Android can defer background checks. Never promise urgent delivery or present Brolly as a replacement for official emergency channels.
