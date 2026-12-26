# Google Play graphics

Upload the PNGs in `play/` in numeric order for the phone gallery.
The feature graphic has its own field in Play Console.

The editable layouts in `src/` use the shared umbrella drawing in `art.js`.
Replace full-height device captures in `../site/screenshots/` to update both
the website and the source images for the phone frames. Check for private
information and notification icons before publishing.

Render at 100% zoom with a device scale factor of 1 in Edge on Windows
with Arial and Georgia installed. Capture the viewport as a 24-bit RGB PNG
without transparency.

| Source | Viewport | Output |
| --- | --- | --- |
| `src/feature.html` | 1024 × 500 | `play/feature-graphic-1024x500.png` |
| `src/shot.html?1` through `src/shot.html?5` | 1080 × 1920 | Corresponding `play/phone-*.png` |

After editing the captions, colours or source images, regenerate the affected
PNGs and commit them with the source changes.
Vercel publishes only the `site/` directory. From the repository root, run
`Copy-Item store-assets/play/*.png -Destination site/play` after an export
and commit the website copies too.
