# Folio Developer Notes for Android

A developer-focused notes app with an Apple-like glassmorphism interface: save
provider API keys in an encrypted vault, test them in one tap, chat with a
built-in agent that can read and update your notes, browse the web in a native
browser and save pages as notes, and update the APK over the air from Vercel.

![Folio for Android](docs/screenshot-list.png)

## APK

- `dist/folio-2.1.apk` — signed release APK (also copied to `dist/folio.apk`)
- `applicationId`: `dev.folio.notes`
- Version: **2.1** (`versionCode 3`)
- `minSdk`: 24 (Android 7.0), `targetSdk`: 34
- Permissions: `INTERNET`, `REQUEST_INSTALL_PACKAGES` (only used for OTA updates)
- Signing key: `folio-release.keystore` (password `folio123`, alias `folio`)
- SHA-256: see `sha256sum dist/folio-2.1.apk`

Install on a connected device:

```sh
adb install -r dist/folio-2.1.apk
```

Or copy `dist/folio-2.1.apk` to the phone and open it (allow installing from
unknown sources). The same signing key is used for every release, so OTA
updates install cleanly over an older build.

## Features

### Notes + glass UI
- Canvas-rendered dark glass interface with drifting accent glows, frosted
  card sheens, specular borders, springy press/selection animations, staggered
  card entrances, smooth list reordering and slide-in editor transitions.
- Notes list with search, pinned notes, seven tint colors, previews, dates,
  delete with Undo toast, and a floating glass dock for developer tools.
- **30 built-in glass themes** — from Amber Glass and Tokyo Night to
  Cyberpunk, Dracula, Catppuccin Mocha, Gruvbox Glow, Nord Frost, Opal, Magma,
  Sakura Dusk and Royal Gold. Each theme recolors the backdrop gradient, three
  ambient glows, accent buttons, glass cards, notes dock, editor glow, vault,
  agent, browser and updater. Open **Themes** from the glass dock and tap a
  preview card to apply instantly; selection persists in preferences.
- Editor has a one-tap **Agent** pill next to the tint palette; your message
  and reply are saved automatically alongside the note.

### Key Vault (encrypted API keys)
- Save keys for **OpenAI, Anthropic, Google Gemini, Groq, OpenRouter**, or any
  **OpenAI-compatible custom endpoint** (base URL + model editable).
- Keys are encrypted with **AES-256-GCM** using a key generated in
  **Android Keystore** (`folio_api_keys_v1`); only ciphertext is written to
  `files/api_keys.json`, atomically.
- One-tap **Test** sends a real, lightweight request to the provider (models
  endpoint / key info endpoint) and reports status, model count, or the exact
  HTTP error with latency.
- Copy, edit, delete, and re-test keys from glass cards.

### Folio Agent (built-in agent connected to notes and keys)
- Chat screen with key/model selector, note-context card ("Include note"
  toggle), quick prompt chips (Summarize note, Improve writing, Find TODOs,
  Explain code, Write README), and glass chat bubbles.
- Calls the provider directly with your saved key (no middleman):
  OpenAI/Groq/OpenRouter/Custom via `/chat/completions`, Anthropic via
  `/messages`, Gemini via `:generateContent`.
- Replies can be copied, **Appended to note** (when opened from a note), or
  **Saved as a new note**; multi-turn history is kept in memory per session.

### Web browser
- Native Android **WebView** browser with glass URL bar, back/forward-aware
  back handling, progress bar, page title, and an address-or-search bar.
- **Save to Note** extracts page title, URL, and readable text (up to 14k
  chars) into a new blue-tinted note.
- No external browser or browser library needed.

### Over-the-air updates (Vercel)
- **Server:** https://folio-dev-notes.vercel.app/api/update
- **APK URL:** https://folio-dev-notes.vercel.app/folio-2.1.apk
- The Updates screen checks the endpoint, compares `versionCode` with the
  installed build, downloads the signed APK with progress, verifies SHA-256,
  and opens Android's package installer via a private `ContentProvider`
  (`UpdateProvider`) with a temporary read grant.
- Endpoint is editable in the app and persisted in preferences.
- Server response format:

```json
{
  "app": "folio-android",
  "versionCode": 3,
  "versionName": "2.1",
  "minSdk": 24,
  "apkUrl": "https://folio-dev-notes.vercel.app/folio-2.1.apk",
  "sha256": "e78ed00bec3654d9597427306d6b037a2bff9cdf63d6a40a9c7816aae9905b51",
  "size": 123707,
  "notes": "What changed in this build"
}
```

To publish a new OTA build: bump `AppInfo.VERSION_CODE`/`VERSION_NAME` and the
manifest `versionCode`/`versionName`, update the APK filename in `bin/build`,
run `bin/build`, copy the new APK plus a fresh `api/update.js` into a deploy
directory, and run the Vercel deploy helper
(see `folio-best-practices.md` in `/data/workspace`).

First OTA install on Android 8+ asks you to allow "Install unknown apps" for
Folio once: tap **Download & Install**, grant the permission, come back, and
tap **Install update** again.

## Build

Requires JDK 17 and the Android SDK command-line tools with
`platforms;android-34` and `build-tools;34.0.0` (the build script prefers
`/usr/lib/jvm/java-17-openjdk/bin` because build-tools 34's `d8` crashes on
JDK 27):

```sh
ANDROID_HOME=$HOME/Android/Sdk bin/build
```

The script uses `aapt2`, `javac`, `d8`, `zipalign`, and `apksigner` directly —
no Gradle, AndroidX, or third-party libraries. The APK is about 121 KB.

## How it works

- `src/dev/folio/notes/FolioView.java` — main notes/editor canvas, animations,
  floating glass dock, editor Agent pill.
- `src/dev/folio/notes/NoteStore.java` — atomic JSON note storage.
- `src/dev/folio/notes/ApiKeyStore.java` — Android Keystore AES-256-GCM
  encryption + `api_keys.json` persistence.
- `src/dev/folio/notes/ProviderClient.java` — `HttpURLConnection` provider
  testing and chat/agent client (no SDK dependencies).
- `src/dev/folio/notes/VaultActivity.java` — Key Vault UI and key testing.
- `src/dev/folio/notes/AgentActivity.java` — built-in agent chat and note
  actions.
- `src/dev/folio/notes/BrowserActivity.java` — native WebView browser and
  Save to Note.
- `src/dev/folio/notes/UpdatesActivity.java`, `UpdateClient.java`,
  `UpdateProvider.java` — Vercel OTA check, verified download, installer
  hand-off.
- `src/dev/folio/notes/FolioTheme.java` — 30 glass palette definitions and
  theme persistence.
- `src/dev/folio/notes/ThemesActivity.java` — visual theme picker with
  miniature canvas previews of every palette.
- `src/dev/folio/notes/Glass.java` — shared glass palette, drawables, and
  drifting Aurora background used by the native tool screens.

## License

MIT — see LICENSE. The design mirrors the desktop Folio app built for Omarchy.
