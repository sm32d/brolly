## Scope
Home / place scene screen of the Android app (Kotlin, Jetpack Compose). Mode: Operate. Primary visitor: commuter glancing outdoors.

## Brief
Audience, job: see what the weather is doing at a saved place, and what changes next, in one glance. Constraints: never blocked, cached data first, source and age on every reading, no account, Singapore first with per-country adapters. Chosen sketch: .impeccable/mocks/decision/feed.html (Storm Feed).

## Direction contract
THESIS: Each saved place is one full-screen live weather scene (sky, cloud, rain, lightning, haze driven by real readings), refusing the category default of a data card on a flat background.
OWN-WORLD: Full-bleed painted-layer sky that changes by condition (clear gold, overcast slate, storm navy); white glyphs and white text over a soft bottom scrim; a right rail of round translucent action glyphs; tabular numerals; light-weight giant temperature; one coral action colour reserved for pressable items. Sun, cloud, rain and lightning are authored Compose Canvas layers, not stock icons.
STORY: The visitor sees the place, the temperature and one sentence of answer at once, learns the next change and its source, and acts by saving the place, setting an alert, opening the map, or flicking to the next place.
FIRST VIEWPORT: Scene fills the screen edge to edge under the status bar. Page-dots top centre. Lower left: place label, temperature at roughly 82sp light, one-line condition, and a source line (station, state, age). Right rail: Save, Alert, Map, Share at 48dp targets. A visible 'next place' hint and a persistent Material bottom navigation bar (Places, Map, Alerts, Settings). Vertical snap between places with a visible fallback control; system Back always works.
FORM: Vertical full-bleed feed, position 2 of the dealt challengers (kind challenger, competitive), seed:5f9983acd16df579.
FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

## Unresolved
Name of the app; M3 Expressive vs custom component styling for dialogs and sheets; scene art detail level; tablet layout.
