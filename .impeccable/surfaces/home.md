---
version: 1
slug: "home"
primary_target: "home"
related_targets: []
---

## Scope
Home / place scene screen of the Android app (Kotlin, Jetpack Compose). Mode: Operate. Primary visitor: commuter glancing outdoors.

## Brief
Audience, job: see what the weather is doing at a saved place, and what changes next, in one glance. Constraints: never blocked, cached data first, source and age on every reading, no account, Singapore first with per-country adapters. Chosen sketch: .impeccable/mocks/decision/feed.html (Storm Feed).

## Direction contract
THESIS: Each saved place is one full-screen live weather scene (sky, cloud, rain, lightning, haze driven by real readings), refusing the category default of a data card on a flat background.
OWN-WORLD: Full-bleed painted-layer sky that changes by condition (clear gold, overcast slate, storm navy); white glyphs and white text over a soft bottom scrim; a right rail of round translucent action glyphs; tabular numerals; light-weight giant temperature; one coral action colour reserved for pressable items. Sun, cloud, rain and lightning are authored Compose Canvas layers, not stock icons.
STORY: The visitor sees the place, the temperature and one sentence of answer at once, learns the next change and its source, and acts by saving the place, setting an alert, opening the map, or flicking to the next place.
FIRST VIEWPORT: Scene fills the screen edge to edge under the status bar. Page-dots top centre. Lower left: place label, temperature at roughly 82sp light, one-line condition, chips (air, UV, rain) and a source line (station or model, freshness line, age). Right rail: Add place and Share at 48dp targets (Alert and Map are not built yet). Two tappable hints along the bottom: "Readings" (up) and the next place's name (right). No bottom navigation bar: it was dropped in the build because the feed plus hints carries all v1 navigation. System Back always works.
FORM (as built, supersedes the original vertical-feed form): places are a horizontal pager (swipe sideways; dots say so); detail is vertical (scrolling down inside a place slides the same page up onto the readings: next 24 hours with rain bars, then every station reading grouped by kind with freshness line, source and age, then a sources footer built from the readings shown). Add place is a full-page overlay in the same night-sky world, not a sheet. Chosen position 2 of the dealt challengers (kind challenger, competitive), seed:5f9983acd16df579.
FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

## Decisions (user, after the direction pick)
- Components: custom styling is the default, matching the custom Storm Feed world. Adopt Material 3 Expressive pieces where they fit, such as the new loading indicator (morphing-shape spinner) for fetches and refresh.
- Scene art and motion: top priority. Best-in-class UI, animation and transitions are the bar; scene art is full detail, not a placeholder.
- Tablet: not required for v1; adopt an adaptive layout if cheap.

- Name: Brolly (user choice).
- Navigation: places left/right, detail up/down on the same page; no bottom sheet and no bottom nav (user steer, after seeing the first build).

## Unresolved
Brolly availability and trademark not checked. Alerts, map, units toggle, other country adapters, tablet layout, bundled display font (system sans is used), not built.