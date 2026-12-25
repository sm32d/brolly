---
name: Brolly
description: A live sky for every saved place, with one coral colour reserved for what you can press.
colors:
  coral: "#FF5A36"
  on-coral: "#2B0A02"
  ink: "#0B1230"
  sheet: "#121833"
  sheet-raised: "#1A2142"
  outline-quiet: "#2E3760"
  scrim-black: "#05060F"
  on-scene: "#FFFFFF"
  on-scene-soft: "#E6EBF5"
  on-surface: "#F2F5FB"
  on-surface-variant: "#C3CBE0"
  faint: "#8F9ABF"
  rain-blue: "#9CC7FF"
  window-gold: "#FFD98A"
  haze-veil: "#D9B77A"
typography:
  display:
    fontFamily: "sans-serif"
    fontSize: "92sp"
    fontWeight: 300
    lineHeight: "92sp"
    letterSpacing: "-2sp"
  headline:
    fontFamily: "sans-serif"
    fontSize: "26sp"
    fontWeight: 700
    lineHeight: "32sp"
    fontFeature: "tnum"
  title-lg:
    fontFamily: "sans-serif"
    fontSize: "21sp"
    fontWeight: 700
    lineHeight: "27sp"
    fontFeature: "tnum"
  title-md:
    fontFamily: "sans-serif"
    fontSize: "17sp"
    fontWeight: 600
    lineHeight: "23sp"
    fontFeature: "tnum"
  body-lg:
    fontFamily: "sans-serif"
    fontSize: "19sp"
    fontWeight: 500
    lineHeight: "26sp"
    fontFeature: "tnum"
  body:
    fontFamily: "sans-serif"
    fontSize: "15sp"
    fontWeight: 400
    lineHeight: "21sp"
    fontFeature: "tnum"
  label-lg:
    fontFamily: "sans-serif"
    fontSize: "14sp"
    fontWeight: 600
    lineHeight: "20sp"
    letterSpacing: "0.2sp"
    fontFeature: "tnum"
  label-md:
    fontFamily: "sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.3sp"
    fontFeature: "tnum"
  label-sm:
    fontFamily: "sans-serif"
    fontSize: "11sp"
    fontWeight: 500
    lineHeight: "14sp"
    letterSpacing: "0.3sp"
    fontFeature: "tnum"
rounded:
  xs: "10dp"
  sm: "16dp"
  md: "22dp"
  lg: "28dp"
  xl: "36dp"
  pill: "50%"
spacing:
  hairline: "1dp"
  xs: "4dp"
  sm: "8dp"
  md: "14dp"
  lg: "24dp"
  rail-clearance: "92dp"
  touch-min: "48dp"
components:
  chip-reading:
    backgroundColor: "{colors.scrim-black}"
    textColor: "{colors.on-scene}"
    typography: "{typography.label-lg}"
    rounded: "18dp"
    padding: "7dp 12dp"
  rail-button:
    backgroundColor: "{colors.scrim-black}"
    textColor: "{colors.on-scene}"
    rounded: "{rounded.pill}"
    size: "52dp"
  hint-link:
    textColor: "{colors.on-scene}"
    typography: "{typography.label-lg}"
    rounded: "24dp"
    height: "48dp"
  button-retry:
    backgroundColor: "{colors.coral}"
    textColor: "{colors.on-coral}"
    typography: "{typography.label-lg}"
    height: "52dp"
  action-remove:
    textColor: "{colors.coral}"
    typography: "{typography.label-lg}"
    rounded: "24dp"
    height: "48dp"
  field-search:
    backgroundColor: "{colors.sheet}"
    textColor: "{colors.on-scene}"
    rounded: "{rounded.lg}"
  reading-row:
    textColor: "{colors.on-scene}"
    typography: "{typography.title-lg}"
    padding: "12dp 24dp"
---

# Design System: Brolly

## Overview

**Creative North Star: "The Live Sky"**

Every saved place is a full-screen, painted-and-animated sky that is driven by that place's real readings. The interface is set straight onto the sky in white, over a dark reading scrim. There is no card and no bottom bar; secondary explanation modals use `InfoSheet` (`ModalBottomSheet`). The weather is the surface; the type is written on it. The product is used outdoors, one-handed and in glances, so the first viewport answers one question (what is it doing, what changes next) and everything else is one step deeper.

The system is dark-first and atmospheric but not decorative: sky colour, cloud, rain, haze, lightning and lit windows all encode a real value (condition, intensity, wind, PSI, day or night). One saturated colour, coral, is spent only on things you can press, so it never competes with the sky for meaning. Freshness and source are drawn as line forms, never as colour alone.

Everything visual is authored in code: scene layers are Compose Canvas, icons are drawn strokes, the freshness mark is a drawn line. There are no raster assets and no imported icon set.

**Key Characteristics:**
- Full-bleed live sky per place, parallax on the horizontal pager; detail scrolls up over the same sky, dimmed.
- White type directly on scene, protected by scrims and translucent pills; no cards.
- Coral is the single action colour. Nothing decorative is coral.
- Light, giant hero numeral (no tabular figures on it); tabular figures everywhere else.
- Source, station and age on every reading, with freshness as line form.
- **Motion:** entrance stagger, press spring, `PullToRefreshBox`, and ambient sky; gated off by `rememberReducedMotion()` when system animator scale is 0 **or** `MotionMode.Calm` is selected in Settings.

## Colors

A night-navy base with one hot coral, over a family of sky palettes that change by condition and by day or night.

### Primary
- **Brolly Coral** (#FF5A36, `coral`): the only action colour. Used for the Retry button fill, the Remove text action, the focused search-field border and cursor. Its rarity is the point. Text on it is Coral Soot (#2B0A02, `on-coral`).

### Neutral
- **Night Ink** (#0B1230, `ink`): window background, pager backdrop, deepest end of the Add place gradient.
- **Sheet Navy** (#121833, `sheet`): Material surface; present in the scheme, rarely seen because the sky replaces surfaces.
- **Raised Navy** (#1A2142, `sheet-raised`) and **Quiet Outline** (#2E3760, `outline-quiet`): scheme roles for raised surface and outline-variant.
- **Reading Scrim** (#05060F, `scrim-black`): the near-black used at varying alpha under every piece of text on the sky: bottom scrim (0.5 at 62% height to 0.82 at the bottom), top fade (0.34 minimum), chip and rail-label pills (0.34 to 0.4), and the readings dim (0.72 at full depth).
- **Scene White** (#FFFFFF, `on-scene`) and **Scene Mist** (#E6EBF5, `on-scene-soft`): primary and secondary text on the sky.
- **Surface Text** (#F2F5FB, `on-surface`), **Soft Slate** (#C3CBE0, `on-surface-variant`) and **Faint Slate** (#8F9ABF, `faint`): text on the Add place page, legend and sources footer.

### Tertiary (data hues, not actions)
- **Rain Blue** (#9CC7FF, `rain-blue`): hourly rain bars and amounts only.
- **Window Gold** (#FFD98A, `window-gold`): lit skyline windows at night.
- **Haze Veil** (#D9B77A, `haze-veil`): the haze overlay, alpha up to 0.5, scaled from PSI.

Sky palettes (gradient top/mid/bottom, cloud, cloud shade, two skyline tones) exist for Clear, Partly cloudy, Overcast, Drizzle, Rain, Thunder, Haze and Snow in day, and a night variant: a fixed deep indigo for clear and partly cloudy, and the day palette lerped toward Night Ink (62% sky, 55% bottom, 40% ground) for the rest. They are carried in the sidecar.

### Named Rules
**The One Coral Rule.** Coral marks only what can be pressed or is the focused input. Sun gold, rain blue and window gold are data, never actions. If a new element is coral and not tappable, it is wrong.

**The Dark Ground Rule.** Text on the sky always sits on a dark, even ground: bottom scrim, top fade, or a translucent scrim-black pill. The scene is never made lighter to be prettier at the cost of the text.

## Typography

**Display Font:** system sans-serif (Roboto on Android), no bundled face
**Body Font:** system sans-serif
**Label Font:** same family

**Character:** Plain, legible and quiet, so the sky does the talking. Weight carries hierarchy: the hero numeral is Light, titles are Bold or SemiBold, body is Normal to Medium. All sizes are `sp` and follow system font size.

### Hierarchy
- **Display** (Light 300, 92sp, 92sp line, -2sp tracking, no tnum): the hero temperature only. Capped at 1.3x font scale so the hint row stays on screen. The degree sign beside it is Light 40sp.
- **Headline** (Bold 700, 26sp, 32sp): place name on the hero and the readings header; Add place title.
- **Title Large** (Bold 700, 21sp, 27sp): section titles (Next 24 hours, Readings for ...), reading values, place names in the Add list.
- **Title Medium** (SemiBold 600, 17sp, 23sp): reading group names, temperature in hourly columns.
- **Body Large** (Medium 500, 19sp, 26sp): the one-sentence headline answer, station names.
- **Body** (Normal 400, 15sp, 21sp): legend lines, region text, error text.
- **Label Large** (SemiBold 600, 14sp, 0.2sp): chips, hints, Remove, Retry.
- **Label Medium** (Medium 500, 12sp, 0.3sp): source and age lines, region and country, footer.
- **Label Small** (Medium 11sp, 0.3sp): rail button labels, hourly rain amounts.

### Named Rules
**The Tabular Rule.** Every style carries `tnum` except the hero numeral, which is set loose and light. Numbers in columns and live-updating values must not jitter.

**The Plain Language Rule.** Air and UV are spoken as words (Good, High) beside the number; the number never stands alone.

## Layout

A horizontal pager starting with **Places** at page 0, followed by each saved place; each place is one vertical `LazyColumn` of two parts: the hero (fills the viewport) and the forecast/readings details (set on the same dimmed sky). No bottom navigation bar. **Settings** is a full-page overlay over the current place's dimmed sky. **Welcome** is shown when no saved places exist.

- **Hero anchor:** place stack sits bottom-left with 24dp start margin and 92dp end clearance so it never runs under the right rail; 12dp above the navigation-bar inset.
- **Right rail:** vertically centred on the end edge, 14dp from the edge, 18dp between buttons, 40dp bottom offset.
- **Page dots:** top centre, 14dp below the status bar, 7dp tall, active dot 22dp wide.
- **Spacing in use:** 4, 8, 10, 12, 14, 18, 24, 26, 32, 36, 40dp. The 24dp screen margin is the constant; sections separate by 26 to 36dp.
- **Readings:** list rows with a 24dp margin, a 1dp hairline divider (white at 0.14), 12dp vertical padding; the hourly strip is a horizontal row of 58dp columns.
- **Targets:** every tappable is at least 48dp (hints 48dp high, Remove 48dp, rail button 52dp circle, page close 48dp).
- **Reveal stagger:** the hero rises 22dp and fades in, 520ms, delays 0 / 70 / 140 / 210 / 280 / 340ms (rail 120 and 180). Starts only when the page settles.
- **Back:** from readings returns to the sky first, then leaves the app.
- **Responsive:** phone only for v1. Tablet layouts are in scope for a future release. Long text uses ellipsis; chips wrap in a FlowRow; the hero numeral is capped at 1.3x; metric summaries in `ReadingComponents.kt` stack values below labels when `fontScale > 1.25f`.

## Elevation & Depth

Depth is by layered atmosphere, not shadow. The scene has far-to-near layers (gradient, stars, sun or moon, cloud, weather, haze, two skylines), each with its own parallax. The UI rides on top. When readings rise, the sky is dimmed by a 0.72-alpha scrim-black rather than covered by a surface, so the readings read as the next layer of the same world.

There are no elevation shadows. The only shadow in the build is a soft text shadow (scrim-black at 0.8 alpha, 2dp y-offset, 6 blur) behind the rail labels.

### Named Rules
**The Dim, Don't Cover Rule.** New content over the scene arrives by dimming the sky and setting type on it, never by sliding an opaque card over it.

**The Soft Bottom Rule.** Clouds end in a fading gradient (shade at 12% alpha) so there is no hard shared horizon, and cloud scale is capped.

## Shapes

Round, friendly and sparing. Corners come from a 10 / 16 / 22 / 28 / 36dp scale (extra-small to extra-large); chips use 18dp, hint links 24dp, the search field 28dp, rail buttons are 52dp circles, page dots are capsules. Rain bars are 8dp wide with 4dp radius. Freshness is a 2.2dp vertical stroke. All icons are authored strokes at 8.5% of icon size with round caps and joins, 24dp or 22dp, never filled. There are no outlines on the hero; the only borders are a 1dp white 0.22 outline on chips and a 1dp quiet outline on the search field when unfocused.

## Components

### Reading chip
Translucent pill on the scene. Scrim-black at 0.34 alpha, 1dp white 0.22 border, 18dp corner, 12dp by 7dp padding, Label Large in Scene White. Shows Air (scale and value), UV (word) and Rain (mm/h) and wraps to a new line when long. Not tappable, so never coral.

### Rail button
Round glyph button on the right rail: 52dp circle at scrim-black 0.4, 24dp white drawn glyph, a label pill beneath (Label Small, scrim-black 0.4, 10dp corner, soft text shadow). Press scales to 0.86 with a medium-bouncy spring; no ripple. Share and quick navigation live alongside the leftmost Places page (which hosts Settings). Rain map and push alerts are planned for the future.

### Hints
Text-and-chevron links along the bottom of the hero: previous place's name (flipped chevron right, leading), Forecast (chevron up, centre), and next place's name (chevron right, trailing). 48dp minimum height, 24dp corner, Label Large in Scene White, name capped at 130dp wide. They are the in-scene navigation and the reason there is no bottom bar.

### Freshness indicators (`FreshnessLine` and `StatusIcon`)
Freshness is never encoded by colour alone:
- **`FreshnessLine`** (`Glyphs.kt`): a short vertical stroke used in the Settings freshness key — solid is measured, dashed is estimated, short (half height) is stale.
- **`StatusIcon`** (`ReadingComponents.kt`): a circle glyph beside reading rows — filled centre dot is measured (`Live`, white), dashed circle is estimated (`Model`, `RainBlue`), clock hands is delayed (`Delayed`, amber `#FFBD65`), horizontal bar is out of date (`Stale`, faint slate).

### Info sheets (`InfoSheet`)
Material 3 `ModalBottomSheet` (`#16192B`, 28dp top corners) used only for secondary explanations: `RangeHelp` (multi-day temperature range bar legend), `ReadingsInfo` (freshness icon key and active sources), and `IndexScale` (Air quality / UV band breakdowns).

### Page dots
Capsules, 7dp tall; the active one is 22dp wide and 0.95 white, others 7dp at 0.65, plus a pill indicator showing `Places` on page 0 or `N / count` on place pages. Sprung width change.

### Reading row
Freshness line, station name (Body Large), source and age (Label Medium, soft slate), value right-aligned (Title Large). Grouped by kind (temperature, rain, air, UV, humidity), measured before modelled inside a group. Rows are information, not buttons. A sources footer lists only the sources present.

### Hourly strip
Columns 58dp wide: hour, drawn sky glyph (34dp), temperature, then a 56dp slot containing a rain bar that grows from 6dp to 56dp by amount up to 4 mm, and its mm label. Dry hours show a 2dp hairline.

### Places (page 0)
The leftmost page of the `HorizontalPager` over the dimmed active sky. Hosts `PullToRefreshBox`, an optional `"Use my location"` row, the pill search field (28dp, drawn search glyph, coral focus), local saved matches plus Open-Meteo search results, saved place rows (tap to open, drag grip to reorder, swipe left to remove with a 5-second coral `Undo` bar; the last place cannot be removed), and a link to **Settings** (units, motion mode, freshness bars, about/licences). Loading uses the Material 3 Expressive `LoadingIndicator` in white.

### Loading and error
`LoadingIndicator` (M3 Expressive, morphing shape), white, 44dp in the top-right while refreshing, 72dp centred with a line of copy on first load. `PullToRefreshBox` is wired on both `PlacesScreen` and each `PlacePage`. The error state is one title, one body line and a coral Retry button, 52dp high. A failed refresh or disconnected device with cached data shows an Offline pill (with `Glyph.Offline`) below the dots.

### The Sky Scene (signature)
Canvas stack, painted back to front: vertical gradient; stars (70, twinkling, at night except in rain and thunder); sun with rotating rays and pulsing glow, or a cratered moon; parallax cloud silhouettes (2 to 9, count by condition; near clouds move faster and drift with wind); rain (70 to 260 streaks by mm/h, slanted by wind) with ground ripples when heavy; snow (90 flakes); lightning on a 7.5s cycle with a two-pulse flash and a jagged bolt; haze veil scaled by PSI; two skyline layers (windows lit at night, twinkling); bottom reading scrim. Palettes animate between conditions in 900ms. The shift value from the pager drives parallax in all layers.

## Do's and Don'ts

### Do:
- **Do** keep coral (#FF5A36) for pressable things and the focused field only.
- **Do** put a dark ground (scrim, fade or scrim-black pill at 0.34 to 0.5 alpha) under any text that sits on the sky.
- **Do** show source, station and age on every reading, with the freshness line form (solid, dashed, short) beside it.
- **Do** keep 48dp minimum touch targets and sp type that scales with system font size, capping only the hero numeral at 1.3x.
- **Do** author new scene elements as Canvas layers with their own parallax, and gate ambient motion behind the reduced-motion check.
- **Do** draw new icons in Glyphs.kt in the existing single stroke weight with round caps.
- **Do** keep all copy in string resources.
- **Do** say air and UV in words as well as numbers.

### Don't:
- **Don't** put weather data on a flat card over a flat background; the sky is the surface.
- **Don't** add a bottom navigation bar; use `InfoSheet` (`ModalBottomSheet`) only for secondary explanations (freshness, range bars, index scales), not primary weather content.
- **Don't** make a row a button when it holds a destructive action; the destructive control is its own labelled 48dp target.
- **Don't** encode freshness or air level in colour alone.
- **Don't** use stock or imported icons.
- **Don't** apply tabular figures to the hero numeral.
- **Don't** imitate NEA or government branding.

### Known gaps carried by the build (not canonized as rules)
- System sans only. No bundled display face yet (approved: bundle **Space Grotesk**, SIL OFL 1.1, for the 92sp hero numeral).
- Several UI strings remain hardcoded in Kotlin (`HomeForecast.kt`, `ReadingComponents.kt`, `Headline.kt`, `HomeViewModel.kt`); approved to move to `strings.xml` before Chinese localization.
- Lightning flashes are not yet disabled under `MotionMode.Calm` / reduced motion (approved direction: disable completely).
- Not built yet (future scope): rain map, push notifications/alerts, tablet layouts, dengue clusters, other-country adapters.
- The finish review had no detector run and the build has no raster assets (code-led, no generated images).
