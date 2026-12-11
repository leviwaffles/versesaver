# Verse Saver (v2)

Kotlin + Jetpack Compose + Room. Landing page -> Sermon Notes / Saved Verses / Prayer Topics.

## Open it
Unzip, then Android Studio -> File > Open -> pick the folder that contains settings.gradle.kts.
Let Gradle sync (it downloads ML Kit), then Run. Needs Android Studio Koala or newer, JDK 17 (bundled).

## What changed in 2.29

- **Put verses in any order.** In a folder, press and hold a verse until it lifts, then drag it up or down and let go. The other verses slide out of the way, and the list scrolls by itself when you hold near the top or bottom, so you can cross even a very long verse. Pinned verses stay above the rest.
- Your folders keep the order they had; new verses still go to the top. Backups now include the order.

## What changed in 2.28

- **The Spiral Dial is in Layout**, in place of the Off / Upright / Inverted / Reflection buttons. A **Fibonacci spiral** switch shows or hides the spiral, and the dial below it turns and mirrors it. Pressing and holding the share menu's top bar still brings the dial up too.

## What changed in 2.27

- **Spiral Dial.** Press and hold the share menu's top bar for a dial that turns and mirrors the Fibonacci spiral on the card. The ring holds at each quarter turn; tap or flick the coin to flip it (**Upright** / **Inverted**), double-tap it for **Reflection**. It closes after 3 seconds without a touch, or swipe it down. The rotation and mirror are saved with the card's design and in setups.
- The spiral is in your accent color, reaches past the card at every angle, and turns around the card's center. A spiral drawn onto the card looks the same as the guide.

## What changed in 2.26

- **Setups, Sent and Preview.** Save the card's whole design under a name and put any verse in it; open and resend cards you've shared; see the exact image full screen with its size. Setups and favorite art are in **Back up everything**.
- **Pictures.** Drag and pinch the picture behind the words; Warm, Cool, Faded film and Black & white looks; film grain and vignette; text colors taken from the picture. Cards are sent as JPEG, so picture cards are several times smaller.
- **Lettering.** Nine typefaces, a large first letter, marked words (color, underline or marker), text and line colors, six shadow strengths in black or white.
- **Split and wallpaper.** A long passage as a set of matching cards; a card sized to your phone's screen, set as wallpaper from the share menu.
- **Text box.** Pull one side to move only that side; golden guidelines show whenever they're on; the share menu stays open when the phone turns and has a landscape layout; Setups and Preview stay put.
- **Backgrounds.** Ten more scenes (One cross, Swimming fish, Aura, Grain, Arch, Halo, Topo, Ripple, Olive, Dusk) and redrawn Crosses and Ichthys.
- **Find art.** Christian art only: other religions, mythology, nudes and tableware are left out, and Stained glass is church windows. Suggestions for the verse, subject galleries in a pop-up, and more as you scroll. The Cleveland Museum of Art joins the Art Institute and The Met.
- **Bible.** Any chapter; KJV, WEB and ASV are in the app (ebible.org, public domain) and work offline, for verse lookups too. **Read chapter** on opened verses, **Read ...** on a saved verse.
- **Search everything** (magnifier on the start screen) and **Mentioned in** on a saved verse: the notes and prayers that mention it.
- **Widget.** The verse for today on your home screen, in one of your setups.
- **Review blanks** is a button beside **Edit**, with a score, the missed answers and **Practice** at the end.
- **A quieter update line** instead of a card; ✕ hides it until the next version. The clock is readable over the share menu.

## What changed in 2.25

- **A roomier share menu.** **Close**, **Image | Text**, save and **Share** are in a top bar; the card fills the space below; one tool's settings show at a time, chosen from a strip at the bottom: **Background**, **Text**, **Layout**, **Effects**, **Shape**. Backgrounds are four groups: **Color** (with Paper, Night and your accent), **Gradient**, **Faith** and **Picture**.

- **Museum art.** **Picture → Museum art** searches public-domain works from The Met and the Art Institute of Chicago (needs internet). It opens on recommended art and loads more as you scroll; **Christian art only** is on by default. Tap a heart to keep a work under **Favorites** (kept on this phone, not in backups). The credit is written small on the card.

- **Place the words yourself.** Press and hold the card to drag the words' box or pull its corners, with golden-ratio guidelines and light snapping (each can be switched off). **Golden** and **Middle** place them for you. The **Fibonacci spiral** can be shown upright, upside down or both, as a guide or drawn on the card.

- **More for the text.** A five-stop **Darkness** slider (or Auto), **Glow**, a four-stop **Shadow**, text size in 5% steps, and golden-ratio spacing.

- **Fixed:** a background you had just picked could switch back to the previous one.

## What changed in 2.24

- **Right chapter, or none.** Looking up a chapter or verse that doesn't exist (like "Philippians 8:10") now says it can't find it. Before, the NET Bible quietly answered with chapter 1, which could be saved under the wrong label.

- **A calmer verse screen.** **Copy**, **Share**, **Move** and **Memorize** are four even tiles with an icon over each label, instead of four big filled buttons. **Edit** is a word in the top bar, as in notes and prayers.

- **Share menu touches.** The Background tab no longer repeats its own name as a heading, and the Darken and Blur sliders show their track even at 0%.

## What changed in 2.23

- **A new typing toolbar.** The bar above the keyboard has full-size, borderless buttons in groups (history, text style, lists, blanks) that slide sideways when there are more, and a **✓** on the right that hides the keyboard. The tool that's on gets a soft accent tint.

- **Choose All tools or Smart.** **Settings → Typing toolbar**: **All tools** (the default) shows every tool; **Smart** shows only what fits where you're typing — the indent and numbering buttons in a list, **Next** in a blank — and **Aa** swaps in bold, italic, underline, heading and plain text.

## What changed in 2.22

- **Review blanks.** Answers are checked the way a person would: case, punctuation, spacing, accents and a leading "the", "a" or "an" don't matter, and a one-letter typo still counts in longer words (numbers must match exactly). Autocorrect is off in the guess box. After each blank the panel says **Right**, **Not quite. It's "…"** or shows the answer, with a progress bar and a running count; **Check** is the main button and **Show answer** sits beside it. It ends with **5 of 7 right** and **Try missed again**.

- **Numbered lists carry on.** A new numbered list continues the count from the one before it, even with text or bullets in between, and keeps up when the earlier list grows. A toolbar button (**↺1** or **→4**) starts that list again at 1 or carries it on.

- **Verse stars wait.** The ✦ after a verse reference appears once the cursor leaves the line, instead of while you type, so it no longer moves the cursor or cuts off a word.

- **Share menu.** It stays open and steady while you drag a slider, and keeps its height when you switch between **Image** and **Text**. Swipe down on its top part to close it. The tabs are **Background**, **Lettering** and **Shape**; the settings fade at the bottom when there's more below; **Copy** is the quieter button next to **Share**.

- **Faith backgrounds.** Six pictures for verse cards (Cross at dawn, Three crosses, Crosses, Stained glass, Ichthys, Cross of light) in your accent or any color, with Shuffle and Darken. The verse is placed clear of each cross.

- **Smoother blur.** Blurring a photo background no longer turns it blocky.

## What changed in 2.21

- **Notes on the start screen.** The box at the bottom now has a **Notes** label, shows **Saved** briefly after you type, starts small when empty and sits quietly under the verse for today. With text in it, it opens in Read mode; **Edit** switches to typing. Its **⋮** menu can **Make a prayer** or **Start a sermon note** from what you wrote (the box empties once that is saved), or **Copy** it.

- **Undo after deleting.** Deleting a prayer, sermon note or verse no longer asks "Are you sure?"; a bar at the bottom offers **Undo** for a few seconds and puts it back exactly as it was.

- **Swipe on lists.** In a prayer category, sermon notes and a verse folder, swipe a row left to delete it (with Undo) or right to pin or unpin it. TalkBack offers the same two actions.

- **Clearer saving.** **Save** is always tappable; if a title or category is missing, that field turns red and says what it needs. Leaving something that can't be saved yet asks **Discard this prayer?** with **Keep Editing**, and Discard and Delete buttons are red.

- **Small touches.** A light tap when you mark a prayer prayed or answered, or save. Tabs and the Categories heading stay on one line with large text.

## What changed in 2.20

- **Choose light or dark.** **Settings → Appearance** has **Automatic** (matches your phone, the default), **Light** and **Dark**. Your choice is kept in backups.

- **Uncrowded note and prayer bars.** Reading a note shows just **Edit** (and **Save** when there are changes) plus a **⋮** menu with **Review blanks** and **Delete note**; prayers put **Pin** and **Delete prayer** in that menu. Delete is in red and no longer sits beside Edit. The bar has no title, since the note's title is just below it.
- **Easier share options.** Paper, Night, Gradient and the other choices are 44 dp tall, the chosen one has a ✓ and a heavier border, and TalkBack says which is selected.
- **Matching share buttons.** "Save to photos" is now **Save image**, one line and the same height as **Share image**.
- **A Close button on the share sheet** (✕, top right).
- **Today's date on the start screen** instead of the app's name.
- **Blanks count on its own line** under a note's title, so the date line no longer breaks with one word left over.

## What changed in 2.19

- **The share sheet stays put.** Swiping down no longer closes it, so moving the sliders can't dismiss it by accident. Tap outside it or press Back to close it. The grab handle at the top is gone.

## What changed in 2.18

- **A verse for today.** The start screen opens with one of your saved verses, a different one each day. Tap it to open the verse, or **Share** it. Before you've saved any, it shows Psalm 119:105 and a **Save a verse** button. Sermon Notes, Saved Verses and Prayer Topics sit below it as one quiet list.
- **Scripture in a serif.** The words of scripture (verse cards, an opened verse, verses opened in notes, Memorize, and shared images) are set in IBM Plex Serif. Notes, titles and buttons stay in IBM Plex Mono.
- **A quieter top bar.** The bar at the top is now the page color with a plain title; Save, Edit and the other actions are in your accent color.
- **Verse cards match opened verses.** A thin accent line on the left, a light tint, a small bold reference, and the verse in serif.
- **Dark mode follows your phone.** Verse Saver is light or dark when your phone is (Settings → Display), and the dark look is warmer. The Dark mode switch in the app's Settings is gone.
- **Friendlier empty screens.** An empty folder, category or list shows a short verse and the one thing to do next.
- **Marking a prayer answered** shows a small check that settles in once. With the phone's Remove animations setting on, it just appears.
- **Readable in every accent color.** Text on accent-colored bars and buttons is now white or near-black, whichever reads better, and accent-colored text (links, text buttons, opened verses) is darkened just enough to read on the page. Coral, gold, rose, blue, teal and lavender buttons were below the 4.5:1 contrast text needs; the default green was too in dark mode.
- **Notes follow your font size.** Sermon notes and prayers now grow with the phone's font size setting, like the rest of the app.
- **Easier to tap.** Save, Share and ✕ on an opened verse, and the verse stars, each have a tap area of at least 44 px. Verse numbers are a little larger.
- **A calmer share sheet.** Choose **Image** or **Text** at the top. For an image, the preview stays in view while you change **Background**, **Text** or **Size** below it, and **Save to photos** and **Share image** are always at the bottom.

## What changed in 2.17

- **Backgrounds for shared images.** Share as image now has Paper, Night, Accent, Color, Gradient and Photo backgrounds:
  - **Color**: pick a ready-made color, or **+** to mix any color (hue, strength, lightness).
  - **Gradient**: pick the two colors and a direction (down, diagonal, across, or a glow from the middle).
  - **Photo**: choose a photo from your phone, then darken and blur it so the words stand out.
  - Text color (auto, light, dark), centered or left-aligned, text size, space around the text, and whether to draw the line under the reference. Your choices are remembered.
- **The verse fills the card.** The text is now as large as fits inside the card, instead of stopping at a set size.
- **Save keeps the note open.** Saving a sermon note or prayer switches it to Read mode and stays on it. Leaving without saving still asks first.
- **Save a verse from a sermon.** An opened verse in a note has **Save**: pick a Saved verses folder (or make a new one), and the verse goes in with the note's title as its note.
- **Updates inside the app.** From 2.17 on, new versions show an **Update available** card on the start screen; tap **Update** and Android installs it over the app, keeping your data. **Settings → App updates** shows your version and can check now. The first time, Android asks you to allow Verse Saver to install apps.

### Publishing an update (for the developer)

```bash
updates/release.sh 2.18 "What's new in one line"
```

It bumps the version, builds and checks the release APK, uploads it to the `versesaver-updates` Cloudflare Worker (in 20 MB pieces, with `latest.json`), checks the live copy, and copies `VerseSaver-<version>-release.apk` here.

## What changed in 2.16

- **Read and Edit mode.** Saved sermon notes and prayers open in Read mode: tapping the text, a star or an opened verse never brings up the keyboard, and you can still select and copy. Tap **Edit** in the top bar to type, and **Read** to switch back. New notes and prayers open in Edit mode. Delete and Review are in Read mode.
- **Verse numbers in opened verses.** A passage like Philippians 4:6-7 shows a small number before each verse; a range that runs into the next chapter shows the chapter too (3:36 … 4:1). Sharing a verse still sends the text without numbers.

## What changed in 2.15
- Backup & export (Settings): "Back up everything" saves one VerseSaver-backup-YYYY-MM-DD.json (verses, folders,
  notes with blanks, categories, prayers with answers, memory progress, prayer log, the start-screen box and
  settings; never API keys). "Restore from backup" replaces everything (after a safety copy kept inside the app)
  or adds to what you have, skipping exact duplicates. "Export as readable files" saves a zip of Markdown files.
  A "Last backup" line shows under the buttons, with a quiet reminder after 30 days.
- Share verses as text or as an image card (Paper, Accent, Night, Minimal; Square, Portrait, Story), from the
  verse screen, the menu on a verse card, and "Share" on an opened verse in a note. Share or Save to Photos.
- Memory mode: Memorize a verse or a whole folder. Read, First letters, Fade, Recall, then rate it
  Missed / Hard / Good / Easy (SM-2 style: 1, 3, 7, 16 days and on). "Review · N due" on Saved Verses;
  memorized verses (21+ days) get a check, and folders show "Memorized x of y".
- Daily prayers: Today at the top of Prayer Topics, picked once a day (least recently prayed first, answered
  ones never), tap the circle or swipe right to mark prayed, "Pray another". Settings > Daily prayers sets how
  many, which categories, pinned every day, and an optional reminder. The editor shows "Prayed N times · last ...".
- Answered prayers: Mark answered (date, how, an optional verse with its star). Answered tab with a timeline by
  month. The start screen shows "Today x / y" and "N answered" under Prayer Topics.
- Last Sunday: Monday to Saturday the start screen shows a line from your latest sermon note (a different one
  each day, filled-in blanks first); tap it to open the note at that line, x to hide it. Optional weekly
  notification in Settings > Last Sunday.
- Fill-in blanks in sermon notes: old "________" become real blanks you can tap and type into (Enter jumps to the
  next one). A "__" toolbar button makes the selected text a blank, or adds an empty one. "x of y blanks filled"
  under the title, and "Review" covers the answers so you can guess or reveal them, with a score at the end.
- Database version 6 adds the memory_progress and prayer_log tables and three columns on prayers; nothing else
  changes. Real IBM Plex Mono medium, italic and semibold fonts replace the stand-ins.

## What changed in 2.14
- Pin sermon notes, sermon categories, prayer categories, verse folders and verses: ⋮ on a card > Pin.
  Pinned ones go to the top of their list, tinted, with a small pin before the name. ⋮ > Unpin undoes it.
- Database version 5 only adds a `pinned` column (default 0) to those tables; everything is kept.

## What changed in 2.13
- An opened verse goes right under its own line, even when that line shares a paragraph with many
  lines below it (it used to land after the whole paragraph).
- Copyright lines moved out of opened verses into Settings > Translation credits.
- Opened verses no longer show the row of translation buttons; they use the translation picked in
  Settings > Bible translation.
- Tapping a star, or an opened verse, while the keyboard is down no longer opens the keyboard.
- The NIV (YouVersion) and More translations (API.Bible) sections are gone from Settings. The five
  free translations (NET, BSB, KJV, WEB, ASV) remain.
- NLT (New Living Translation) added, from Tyndale's NLT API (api.nlt.to) with its public TEST key
  (up to 50 verses per lookup, 500 lookups a day), with Tyndale's copyright line.

## What changed in 2.12
- Opened verses glide open and shut (and resize smoothly when the text loads or the translation changes),
  pushing the text below down instead of jumping. Switching translation keeps the old wording greyed until
  the new one arrives.
- The star now sits right after its reference (not inside it). The cursor never rests between a reference
  and its star, so Enter starts the new line after the star. An opened verse stays right under its
  reference's line when lines are added around it, and slides shut if its reference is deleted.

## What changed in 2.11
- Settings > NIV (YouVersion): paste a YouVersion Platform app key (platform.youversion.com, accept the
  NIV license there), tap Check key. NIV (version 111) then joins the translation list and the buttons on
  opened verses, with its copyright line. Calls go to api.youversion.com/v1 with the X-YVP-App-Key header;
  ranges across chapters are read chapter by chapter.

## What changed in 2.10
- Settings > More translations (API.Bible): paste your own api.bible key, tap Check key, tick the
  translations it allows (e.g. NIV). They join the translation list and the buttons on opened verses.
  Licensed text shows its copyright line. The key stays in the app's private settings and is only
  sent to rest.api.bible. View tracking (FUMS) is only required for web apps, so it isn't sent.

## What changed in 2.9
- Bible translations: NET (labs.bible.org) plus BSB, KJV, WEB and ASV (bible-api.com, public domain,
  no key; it rate-limits, so a busy answer is retried once). Default chosen in Settings > Bible translation.
- Opened verses show a row of translation buttons to switch just that verse.
- "Fill verse" uses the translation typed in the Translation field if the app knows it, else the default.

## What changed in 2.8
- Saved Verses search now also searches your notes on each verse, and groups results:
  "In references", "In verse text", "In your notes", with matches in yellow and each verse's folder shown.

## What changed in 2.7
- The formatting bar only shows while the keyboard is up; closing the keyboard hides it.

## What changed in 2.6
- All 11 formatting buttons (undo, redo, B, I, U, H, bullets, numbers, indent left/right, clear) fit
  across the bar on both the note editor and the start screen, so there's no sideways scrolling.

## What changed in 2.5
- Search in Sermon Notes (magnifier in the top bar): "In titles" first, then "In notes" with a line
  for each place the text appears. Tapping a line opens the note scrolled to that spot, marked in yellow.
- Verse stars on the start screen: an opened verse now scrolls into view instead of opening under the keyboard.

## What changed in 2.4
- Verse references in notes ("John 3:16", "Phil. 4:6-7", "1 Cor 13:4", "Mt. 2:1-12") get a four-pointed star.
  Tap it to open the verse (NET, from labs.bible.org, needs internet) under that line; tap again or the x to close.
  Stars and opened verses are display only and are never saved into the note.
- Undo / redo buttons at the start of the formatting bar (covers typing, formatting and indents).
- No big blank area under a note after the keyboard closes; short notes stay scrolled to the top.
- Stars and opened verses use the main accent; icons on a light secondary accent turn dark.
- Signing: key from ~/.android/keys/VerseSaver.properties (pc-debug.keystore, same as the phone's copy).

## What changed in 2.3
- Typing line always stays above the keyboard + toolbar; closing the keyboard no longer moves the text.
- "Uncategorized" is not a category any more (DB version 4 removes it); notes without one are listed
  loose under an Uncategorized header at the bottom of "By category".
- Secondary accent (Settings): + button, tabs, tints, checkboxes, text cursor. Defaults to the main accent.
- Leaving an editor with changes asks Save / Discard / Cancel.
- Indent moves whole lines in small 24px steps (lists still nest).

## What changed in 2.2
- Accent color follows Themed Launcher (content://com.themedlauncher.accent) and updates live.
  Settings > "Match launcher color" (on by default); turn it off to use the picker again.
- Editors keep the line you're typing visible above the keyboard and formatting toolbar.
- Command-line builds: Gradle 8.7 needs JDK 17-21 (e.g. JAVA_HOME=~/.jdks/jbr-21.0.11), not Studio's JDK 25.

## What changed in 2.1
- App icon: your uploaded pink open-book icon (cross + bookmark) as the adaptive launcher icon.
- Landing page box: no title, grows with your text, formatting toolbar sits above the keyboard (never over the text).
- Sermon notes: category is optional (no category -> "Uncategorized"); a note can be in several categories (checkboxes).
- Dark mode toggle in Settings.
- Database version 3: existing sermon notes keep their category (migrated automatically).

## Updating over your current install
Keep the same applicationId (com.versesaver.app) and press Run. Do NOT uninstall first.
The database upgrades from version 1 to 2 and only adds new tables, so saved verses are kept.

## Replace the stand-in fonts
app/src/main/res/font/ibm_plex_mono_{regular,italic,medium,semibold,bold}.ttf are stand-ins
(regular/medium/italic = Regular, semibold/bold = Bold). Overwrite them with your real five files, same names.

## New dependency
com.google.mlkit:text-recognition:16.0.1 (on-device OCR, model bundled, works offline).
