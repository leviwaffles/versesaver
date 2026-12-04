# Verse Saver 2.22: smooth share sliders + Faith backgrounds

Work in this project (Verse Saver, Kotlin + Compose, currently 2.21 / versionCode 23). Customize the existing app; do not rebuild anything. Keep IBM Plex Mono for UI text and IBM Plex Serif for scripture, the accent rules, and everything already in the share sheet.

Files involved: `app/src/main/java/com/versesaver/app/ui/components/ShareVerseSheet.kt`, `app/src/main/java/com/versesaver/app/share/VerseImage.kt`, `app/src/main/java/com/versesaver/app/data/SettingsRepository.kt`, `data/Backup.kt` (only if share settings are backed up there).

## 1. No flicker when moving sliders in the share sheet

Today, dragging any slider in the share sheet (text size, space around the text, photo darken/blur, colour hue/strength/lightness, and so on) makes the preview flicker. First read `ShareVerseSheet.kt` and `VerseImage.kt` and find the real cause. The usual causes are below; fix every one that applies:

- **The preview goes blank between renders.** If the preview bitmap is set to `null`, or shows a placeholder, before a new one is ready (for example `produceState`/`LaunchedEffect` keyed on the settings that resets the value, or `remember(settings) { mutableStateOf(null) }`), the old image disappears for a frame. Keep showing the last finished bitmap until the new one is ready, then swap it in one step. Never show an empty or loading state after the first render.
- **Every slider tick starts a full render.** Collect the settings as a flow and use `mapLatest`/`collectLatest` on `Dispatchers.Default`, so a render still running is cancelled when a newer value arrives. Never run renders on the main thread.
- **The background is redrawn on every tick.** Split the image into layers. The background (photo with darken + blur, gradient, colour, or a Faith picture) is cached and only rebuilt when a background setting changes. Text size, alignment, padding, text colour and the reference line only redraw the text over the cached background. Cache the blurred photo by (photo uri, blur, size), and apply darkening as a cheap overlay instead of re-blurring.
- **Drag at preview size, finish at full size.** While a slider is being dragged, render at the preview's on-screen pixel size, not at the export size (1080×1920 for Story). Do the full-size render only for **Save image** / **Share image**. `onValueChangeFinished` can trigger one sharp re-render of the preview if needed.
- **Transitions on the image.** If the preview `Image` sits in `Crossfade`, `AnimatedContent`, or anything keyed on the bitmap or the settings, remove that for setting changes. Swapping the bitmap should be instant. The preview's size must not change while dragging either (fixed aspect-ratio box), so nothing below it jumps.
- **The sheet itself recomposing.** Read slider state inside the slider and pass values up with lambdas so the whole sheet doesn't recompose on every tick. Use `remember` for paints, typefaces and layouts that don't change.

Done when: dragging any slider quickly back and forth on Photo, Gradient, Color and a Faith background shows a steady preview that follows the thumb, with no blank frames, blinking or jumps, on a mid-range phone.

## 2. Faith backgrounds

Add a **Faith** choice to the share sheet's **Background** row, after Photo. Its pictures are the Christianity-inspired art from my Themed Launcher, **only the ones without a verse drawn on them**, because the shared verse is the card's text:

Cross at dawn · Three crosses · Crosses · Stained glass · Ichthys · Cross of light

The drawing code is ready in `FaithArt.kt` (next to this prompt). Move it to `app/src/main/java/com/versesaver/app/share/FaithArt.kt` unchanged (package `com.versesaver.app.share`). It is ported from Themed Launcher's `ArtRenderer` and draws everything in cream (#FCFBF4) and the accent, with tones mixed between them in Oklab, so the pictures follow the app's current accent the same way the launcher's do.

- `FaithArt.NAMES`: the six names, in order. Save the chosen **index** in SettingsRepository alongside the other share settings, and include it in backups if share settings are backed up.
- `FaithArt.render(style, accent, width, height)`: returns the picture and caches it. Call it off the main thread. Never recycle the returned bitmap; it's shared through the cache.
- `FaithArt.middleTone(style)`: 0 means the middle of the card is cream, 1 means it's deep accent. Use it for **Auto** text colour (above 0.5 gives light text, otherwise dark text), together with the existing contrast check.

UI:
- When **Faith** is chosen, show a horizontal row of small thumbnails (same height and corner radius as the other share chips, at least 44 dp, the chosen one with ✓ and a heavier border, and TalkBack reads the name and "selected"). Render the thumbnails at thumbnail size off the main thread. They can show the cream colour until ready, but must not flicker afterwards.
- Under the thumbnails, reuse the **Darken** slider that Photo already has. It lays a soft scrim behind the text so the verse stays readable over the crosses. It works like Photo's: the overlay is drawn on the cached picture and never re-renders the art.
- The picture fills the whole card for each size (Square, Portrait, Story): render at the card's exact pixel size, so nothing is stretched.
- The accent the pictures use is the main accent (including when "Match launcher color" is on). If the accent changes, the cache key changes and the picture redraws once.
- Remember the last Faith picture, like the other share choices.

## 3. Release

- Bump to **2.22** (versionCode 24).
- Add a "What changed in 2.22" section at the top of README.md, in the same style as the others:
  - **Smooth sliders.** Moving any slider in the share sheet updates the preview steadily, with no flicker.
  - **Faith backgrounds.** Share images can use six pictures from Themed Launcher: Cross at dawn, Three crosses, Crosses, Stained glass, Ichthys and Cross of light, drawn in your accent color, with Darken to keep the verse readable.
- Build, fix any warnings that the change introduced, then publish with `updates/release.sh 2.22 "Smooth share sliders and Faith backgrounds"`.
