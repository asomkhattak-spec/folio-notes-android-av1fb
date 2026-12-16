# Folio for Android

The Android companion to the Folio notes app: a single-activity, custom-rendered
Jetpack-free notes app with the same dark glass look, drifting accent glows,
tint palette, pinning, search, autosave, reversible delete, and springy
animation — sized for a phone.

![Folio for Android](docs/screenshot-list.png)

## APK

- `dist/folio-1.0.apk` — signed release APK (also copied to `dist/folio.apk`)
- `applicationId`: `dev.folio.notes`
- `minSdk`: 24 (Android 7.0), `targetSdk`: 34
- No runtime permissions; notes stay in the app's private storage
- Signing key: `folio-release.keystore` (password `folio123`, alias `folio`)

Install on a connected device:

```sh
adb install -r dist/folio-1.0.apk
```

Or copy `dist/folio-1.0.apk` to the phone and open it (allow installing from
unknown sources).

## Screens & gestures

- **Notes list** — large title, search field, note cards with previews, dates,
  pin marks and tint dots. Cards lift under your finger, animate when order
  changes, and cascade in on launch. Pull to scroll with fling momentum.
- **Compose (+)** — bounces, clears an active search, creates a note, slides
  the editor in, then raises the keyboard with the title focused.
- **Editor** — back, save badge, pin, delete, seven tint dots, big title and
  body fields, word count and edited date. Edits autosave after 450 ms and
  flush on back/pause. Pinning or retinting animates in place.
- **Delete + Undo** — deleting slides the editor away and raises a glass toast
  with a 5-second Undo progress line; Undo restores the note and animates the
  list back into place.
- **Empty states** — floating note cards and a glowing sparkle for an empty
  notebook, or a clear-search prompt when a query has no matches.
- **Search** — live filtering as you type; clear button snaps in when text is
  present.

## Build

Requires a JDK 17 and the Android SDK (command-line tools) with
`platforms;android-34` and `build-tools;34.0.0`:

```sh
# once, if you do not have the SDK yet:
sdkmanager "platforms;android-34" "build-tools;34.0.0"

ANDROID_HOME=$HOME/Android/Sdk bin/build
```

The build script compiles resources with `aapt2`, Java with `javac`, dexes with
`d8`, zipaligns, and signs the APK with `apksigner`. No Gradle or third-party
libraries are needed.

## How it works

- `src/dev/folio/notes/NoteStore.java` owns the JSON file in `filesDir`
  (`notes.json`), with temp-file + rename atomic saves and a corrupt-file
  backup before the first recovery save.
- `src/dev/folio/notes/FolioView.java` is one hardware-accelerated canvas view
  drawing the glass panels, ambient glows, cards, empty states, toast, and
  controls, with animated press/transition/ordering values driven by
  `ValueAnimator` and `OverScroller`.
- Three transparent native `EditText`s sit over the canvas for search, title,
  and body so text selection, cursor handles, IME actions, and the system
  keyboard behave natively.
- `src/dev/folio/notes/MainActivity.java` hosts the view, wires the dark status
  and navigation bars, flushes saves on pause, and maps the system Back button
  to the in-app navigation state.

## License

MIT — see the parent Folio project's LICENSE. The design mirrors the desktop
Folio app built for Omarchy.
