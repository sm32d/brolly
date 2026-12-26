# Design system

Status: confirmed

## Sources of truth
- Design intent, named rules, and component specs: `DESIGN.md` (updated to match shipped code; check source if anything newer diverges).
- Material 3 dark colour scheme, typography scale, and shape tokens: `app/src/main/java/uk/sume/brolly/ui/Theme.kt`.
- Authored stroke icons (`Glyph`), `FreshnessLine`, and `SkyGlyph`: `app/src/main/java/uk/sume/brolly/ui/Glyphs.kt`.
- Reading cards/rows, `StatusIcon`, `InfoSheet` modals, and index/range tracks: `app/src/main/java/uk/sume/brolly/ui/ReadingComponents.kt`.
- Live sky palettes, weather particle layers, scrims, and reduced motion: `app/src/main/java/uk/sume/brolly/ui/scene/SkyScene.kt`.
- Procedural skyline drawing kit (`Pen`) and city/town anchors: `app/src/main/java/uk/sume/brolly/ui/scene/Skylines.kt`, `app/src/main/java/uk/sume/brolly/ui/scene/MarinaBay.kt`, `app/src/main/java/uk/sume/brolly/ui/scene/SingaporeArt.kt`, and `app/src/main/java/uk/sume/brolly/ui/scene/CityDetail.kt`.
- String resources and accessible labels: `app/src/main/res/values/strings.xml`.

## Patterns
- Full-bleed live sky sits behind every place screen (`HomeFeed`), `WelcomeScreen`, and dimmed behind `PlacesScreen` and `SettingsScreen`.
- Navigation uses a `HorizontalPager` with `PlacesScreen` at page 0, vertical scrolling for forecasts and station readings inside each place, and `ModalBottomSheet` (`InfoSheet`) for explanations of freshness, temperature ranges, and air/UV index bands.
- Pressable controls use `Coral` (`#FF5A36`) reserved for interactive elements and focused inputs; data cues (`RainBlue`, index band tones, freshness shapes) stay distinct from actions.
- Freshness is shown via distinct icon/line geometry (`StatusIcon` and `FreshnessLine`), never colour alone.
- Loading and refresh feedback uses Material 3 Expressive `LoadingIndicator` and `PullToRefreshBox`.
- Large font scales (> `1.25f` in `ReadingComponents.kt`) stack metric values below labels to avoid crowding.

## Rules
- Follow the named rules in `DESIGN.md` (One Coral Rule, Dark Ground Rule, Tabular Rule, Plain Language Rule, Dim Don't Cover Rule, Soft Bottom Rule) unless overridden by newer code.
- Keep `48dp` minimum touch targets and `sp` type scaling with system font size (hero display numeral caps scale so controls remain reachable).
- Draw new icons in `Glyphs.kt` and new sky/landmark layers on Compose `Canvas` rather than adding stock icon dependencies or raster assets.
- Gate animations and sky motion on `rememberReducedMotion()`.
- Put all user-visible strings (including the `HomeViewModel` refresh-cooldown toast) in `app/src/main/res/values/strings.xml` and format measurements only via `Fmt` in `app/src/main/java/uk/sume/brolly/ui/Units.kt`.
- Approved follow-ups (not yet implemented in code): bundle **Space Grotesk** (SIL OFL 1.1) for the `92sp` hero numeral, disable lightning flashes completely under `MotionMode.Calm` / reduced motion, and extract remaining hardcoded Kotlin UI strings into `strings.xml` before Simplified Chinese localization.
