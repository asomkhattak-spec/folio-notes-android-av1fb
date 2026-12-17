# Folio Developer Notes for Android

A developer-focused notes app with an Apple-like glassmorphism interface: save
provider API keys in an encrypted vault, test them in one tap, chat with a
built-in agent that can read and update your notes, browse the web in a native
browser and save pages as notes, and update the APK over the air from Vercel.

![Folio for Android](docs/screenshot-list.png)

## APK

- `dist/folio-2.7.apk` — signed release APK (also copied to `dist/folio.apk`)
- `applicationId`: `dev.folio.notes`
- Version: **2.7** (`versionCode 9`)
- `minSdk`: 24 (Android 7.0), `targetSdk`: 34
- Permissions: `INTERNET`, `REQUEST_INSTALL_PACKAGES` (only used for OTA updates)
- Signing key: `folio-release.keystore` (password `folio123`, alias `folio`)
- SHA-256: see `sha256sum dist/folio-2.7.apk`

Install on a connected device:

```sh
adb install -r dist/folio-2.7.apk
```

Or copy `dist/folio-2.7.apk` to the phone and open it (allow installing from
unknown sources). The same signing key is used for every release, so OTA
updates install cleanly over an older build.

## Features

### Notes + glass UI
- Canvas-rendered dark glass interface with drifting accent glows, frosted
  card sheens, specular borders, springy press/selection animations, staggered
  card entrances, smooth list reordering and slide-in editor transitions.
- Notes list with search, pinned notes, seven tint colors, previews, dates,
  delete with Undo toast, and a floating glass dock for developer tools.
- **Developer templates sheet** — tap the ✦ button in the header to create
  notes from: Blank note, Code snippet, Bug report, API request, Checklist,
  Meeting notes, Project README, Reading notes, Daily dev log.
- **Three note kinds** — tap the kind pill in the editor footer to cycle
  `Aa Note` → `</> Code` → `☑ List`:
  - **Code** notes switch the editor to monospace with lightweight syntax
    highlighting (strings, comments, keywords, numbers) and code previews.
  - **Checklist** notes parse `- [ ]` / `- [x]` items into ☐/☑ previews with a
    completion count (`2/5`) on the note card.
  - Text notes keep the clean writing layout.
- **Live word count, edited time, search across templates/code/checklists**;
  JSON storage stays backward-compatible (`kind` field defaults to `text`).
- **More (⋯) sheet**:
  - **List / Grid view toggle** (two-column glass grid) persisted.
  - **Sorting** by last edited, date created, or title, persisted.
  - **Today's daily note** creates/opens a dated daily log.
  - **Archive** and **Recycle Bin** screens (restore / unarchive / delete forever).
  - **Trash / Recycle Bin**: soft delete with Undo toast, restore, and automatic
    30-day purge.
  - **Duplicate note**, **Undo / Redo edit history**, **Preview Markdown**,
    **Share note**, **Copy Markdown**, and **Share JSON backup** from the editor
    more sheet.
- **Editor footer stats** — compact words · characters · reading time plus the
  kind pill.
- **Clear borders & grouped actions (2.7)** — every card, input, button,
  search box, toast, dialog row and editor control now has a visible glass
  border; the More sheet and editor actions sheet are split into labelled
  sections (`CREATE`, `ORGANIZE`, `EXTRAS` / `EDIT`, `ORGANIZE`, `PREVIEW &
  SHARE`) with generous spacing so options are easy to find and tap.
- **Simple, compact 2.6 layout** — the 5-tab developer dock is gone. The
  notes feed now runs edge to edge; header has just **⋯ More** and **+ Compose**.
  Everything lives in one friendly **More sheet**: Templates, Today's daily
  note, Ask Agent, Grid/List view, Sort notes, Archive, Recycle Bin, Developer
  tools (Agent, Key Vault, Browser, Themes, Updates) and Share JSON backup.
  Updates screen hides server settings behind a small toggle; editor footer
  says `12 words · 1 min`; welcome note rewritten as a 4-step quick start.
- **UI polish pass (2.5)** — gradient "Folio" wordmark with today's date beside
  it, accent-tinted glass cards with diagonal sheen, colored tint scanner bars
  and accent borders on pinned notes, focus glow around search, view/sort
  status readout (`GRID · EDITED`), a floating glass strip behind the editor
  tint palette + Agent pill, gradient accent buttons with ripple, focus-lit
  glass inputs on every native screen, and **Focus / Zen mode** from the editor
  ⋯ sheet (hides toolbar chrome and expands the writing surface).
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

### Folio Agent (redesigned chat + real tools)
- Rebuilt interface: glass header with gradient orb, live status pill, model/key
  chip and note-context toggle, animated chat bubbles with Markdown rendering
  (code blocks, bold, bullets, links), bouncing typing dots, custom rotating
  tool spinners, and a floating glass composer with spring press animations.
- **Tool calling loop** works with OpenAI-compatible, Anthropic, and Gemini
  function calling. Replies can be copied, **Appended to note**, or **Saved as
  a new note**; multi-turn history is kept per session.
- Tools available to the agent:
  - `write_file`, `read_file`, `list_files` — persistent workspace files in
    `filesDir/agent_workspace`
  - `create_website` — builds an HTML/CSS/JS site in the workspace and shows a
    stylized preview card with **Open live preview** (native WebView preview
    screen)
  - `ask_user` — pauses the agent and renders an interactive **Question Box**
    with option pills and a custom answer field
  - `search_news` — curated latest-news briefing: pulls candidates from Google
    News RSS + Hacker News, ranks them for **query relevance, source authority
    and freshness**, removes near-duplicates, caps 2 stories per source, filters
    clickbait, and returns only the top 6 (max 10) stories with sources, dates,
    and links instead of dumping hundreds of headlines. The agent prompt tells
    it to summarize only the best 3–6 stories.
  - `web_search` and `fetch_url` — DuckDuckGo search and readable page
    extraction for docs/articles
- Tool calls render as animated glass cards with running spinner → check/error
  state and live result summaries.

### Web browser
- Native Android **WebView** browser with glass URL bar, back/forward-aware
  back handling, progress bar, page title, and an address-or-search bar.
- **Save to Note** extracts page title, URL, and readable text (up to 14k
  chars) into a new blue-tinted note.
- No external browser or browser library needed.

### Over-the-air updates (Vercel) — single-tap install
- **Server:** https://folio-dev-notes.vercel.app/api/update
- **APK URL:** https://folio-dev-notes.vercel.app/folio-2.7.apk
- The Updates screen checks the endpoint, compares `versionCode` with the
  installed build, downloads the signed APK with progress, verifies SHA-256,
  and **automatically opens Android's package installer** as soon as the
  download completes — no second "Install update" tap. If the install
  permission is missing it opens the permission screen once and continues
  automatically when you return. Installer hand-off uses a private
  `ContentProvider` (`UpdateProvider`) with a temporary read grant.
- Endpoint is editable in the app and persisted in preferences.
- Server response format:

```json
{
  "app": "folio-android",
  "versionCode": 9,
  "versionName": "2.7",
  "minSdk": 24,
  "apkUrl": "https://folio-dev-notes.vercel.app/folio-2.7.apk",
  "sha256": "3860f5776fc31d628df5a845b37237f1643b9e7eadd26eb9b9009d174a15d596",
  "size": 177090,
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
no Gradle, AndroidX, or third-party libraries. The APK is about 173 KB.

## How it works

- `src/dev/folio/notes/FolioView.java` — main notes/editor canvas, animations,
  floating glass dock, editor Agent pill.
- `src/dev/folio/notes/NoteStore.java` — atomic JSON note storage.
- `src/dev/folio/notes/ApiKeyStore.java` — Android Keystore AES-256-GCM
  encryption + `api_keys.json` persistence.
- `src/dev/folio/notes/ProviderClient.java` — `HttpURLConnection` provider
  testing and chat/agent client (no SDK dependencies).
- `src/dev/folio/notes/VaultActivity.java` — Key Vault UI and key testing.
- `src/dev/folio/notes/AgentActivity.java` — redesigned agent chat UI,
  animated bubbles/tool cards, Question Box, website preview cards.
- `src/dev/folio/notes/AgentEngine.java` — provider-agnostic tool-calling loop.
- `src/dev/folio/notes/AgentTools.java`, `AgentData.java` — workspace files,
  websites, questions, news search, web search, page fetching.
- `src/dev/folio/notes/MarkdownRenderer.java` — Markdown spans for replies.
- `src/dev/folio/notes/WebPreviewActivity.java` — live WebView preview of agent
  websites.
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
