# Another IPTV Player — Android & Fire TV (MIT Fork)

A free, open-source native Android and Fire TV IPTV player for Xtream Codes and M3U/M3U8 playlists — live TV, movies, and series. No analytics, no telemetry, no ads.

- **Publisher Website:** [dbak91.co.uk](https://dbak91.co.uk/)
- **Android Package ID:** `uk.co.dbak91.anotheriptvplayer`
- **Releases:** [GitHub Releases](https://github.com/dbak91/another-iptv-player-mit-dab/releases/latest) (signed under `dbak91.co.uk`, with SHA-256 checksums)

> **Upgrading from v1.3 or earlier:** From v1.3.1 onward, this fork uses the `uk.co.dbak91.anotheriptvplayer` package ID and a dedicated `dbak91.co.uk` release signing key. Please uninstall any earlier `dev.android.anotheriptvplayer.mit` build before installing v1.3.1+.

This repository (`dbak91/another-iptv-player-mit-dab`) is an Android-only MIT fork of [`bsogulcan/another-iptv-player`](https://github.com/bsogulcan/another-iptv-player) with UX improvements and Fire TV bug fixes.

> **Note:** Not an IPTV provider — it hosts, sells, and distributes nothing. Bring your own Xtream Codes credentials or M3U/M3U8 playlist (URL or local file).

---

## Screenshots

| Home Dashboard (Default Background) |
| :---: |
| ![Home Dashboard with default background](screenshots/home-default.jpg) |

| Home Dashboard (Preset Background) |
| :---: |
| ![Home Dashboard with cartoon trophy preset](screenshots/home-preset-trophies.jpg) |

| Background Picker & Crop | Category Ordering |
| :---: | :---: |
| ![Background image picker dialog](screenshots/background-picker.jpg) | ![Category order dialog](screenshots/category-order.jpg) |

| Logo Setting & Club Crest Picker |
| :---: |
| ![Logo setting club crest picker](screenshots/logo-picker.jpg) |

---

## Enhancements & Bug Fixes

### Enhancements
- **Logo setting (8 unofficial club crests + custom upload)** — under **Settings > Appearance > Logo setting**, replace the home screen emblem (displayed above **Settings** on the main tile screen) and the in-app launch splash on restart. Choose from 8 built-in unofficial club crests:
  - **London FC Crest** (`london-fc-crest`)
  - **Manchester Blue Crest** (`manchester-blue-crest`)
  - **Manchester Red Crest** (`manchester-red-crest`)
  - **Merseyside Blue Crest** (`merseyside-blue-crest`)
  - **Merseyside Red Crest** (`merseyside-red-crest`)
  - **North East London Crest** (`north-east-london-crest`)
  - **Tyneside Crest** (`tyneside-crest`)
  - **West Midlands Village Crest** (`west-midlands-village-crest`)
  - Or **Upload your own image** — supports transparent cut-out PNGs as well as square images on a plain white background, with automatic edge flood-fill white background cut-out (toggleable in the dialog). *(Android's system launcher icon cannot be changed at runtime.)*
- **Multi-playlist support (up to 3 playlists)** — after picking Phone/Tablet or TV / Fire Stick on first launch, choose **Single Playlist** (standard flow) or **Multi-Playlist (up to 3)**. Add up to 3 Xtream or M3U playlists and pick either:
  - **Manual Switcher** — switch between playlists anytime from the top-right corner of the app.
  - **Attempt Merge** — combine 2 or 3 playlists into one unified Live TV / Movies / Series catalog with round-robin interleaving (each playlist's `#1` category/item comes before any `#2`, etc.), compact `#1` / `#2` / `#3` source badges on every category and channel/item, and a choice between **Attempt Fuzzy Match** (word-order-agnostic, typo-tolerant matching — e.g. `Entertainment UK` ↔ `UK Entertainment` — ignoring separators/quality tags while keeping distinct region tokens like `UK` vs `US` separate) and **Strict Exact Match Only** for category merging.
- **Live TV category custom sort ordering** — reorder categories so your favourites appear first.
- **Custom backgrounds & presets** — add your own background image (with pan/zoom crop) or choose from built-in presets (including 2–4 image rotation).
- **Staggered search filtering** — avoids re-filtering on every keystroke to keep older Firesticks smooth (filtering begins at the 4th character and updates every 2 additional characters).

### Bug Fixes
- **Xtream playlist save navigation** — fixed a Jetpack Navigation Compose `popUpTo` overload resolution issue (`Destination with route String cannot be found`) when saving a new Xtream playlist in single-playlist mode.
- **Fire TV D-pad navigation** — fixed remote navigation in the Movies, Series, and playlist setup screens.
- **Black screen on some videos** — fixed playback / hardware-codec fallback handling for older pre-4K Max Firesticks.
- **Screensaver during playback** — fixed the Android / Fire TV screensaver engaging mid-playback by keeping the screen awake while video is actively playing (while still allowing sleep when paused or completed).

---

## Features

- **Sources** — Xtream Codes (server URL, username, password) and M3U/M3U8 (remote URL or local file); Single Playlist or Multi-Playlist (up to 3) with top-right manual switching or merged catalog (fuzzy or strict exact category matching).
- **Content** — Live TV, movies, and series with rich detail views, stepped text search, recently added, and custom category ordering.
- **Playback** — Native `libmpv` engine (JNI): HDR tone-mapping, hardware/software codec fallback detection, PiP, background audio, offline downloads, continue watching, auto play next, touch gestures, and aspect-ratio modes.
- **TV & Remote** — Phone/Tablet and TV / Fire Stick mode with D-pad focus navigation across playlists, forms, browsing, and playback.
- **Tracks & Subtitles** — Per-item video/audio/subtitle memory; subtitle styling, timing offset, and external `.srt`.
- **Appearance** — Customizable background image (built-in presets, 2–4 image rotation, or device image picker with pan/zoom crop) and **Logo setting** (8 built-in unofficial club crests or custom image upload with automatic plain-white background cut-out).
- **Privacy** — 10+ languages, no ads, no analytics, no tracking.

---

## Building Android (`apps/android`)

1. Stage prebuilt `libmpv` `.so` libraries under `apps/android/app/src/main/jniLibs/<abi>/` (`arm64-v8a`, `armeabi-v7a`, `x86_64`):
   ```bash
   make -C apps/android/Vendor/libmpv-android
   ```
2. Ensure `apps/android/local.properties` points `sdk.dir` to your Android SDK (Android Studio generates this automatically).
3. Build and run unit tests:
   ```bash
   cd apps/android
   ./gradlew :app:testDebugUnitTest :app:assembleDebug   # gradlew.bat on Windows
   ```
4. Install on an Android device or Fire TV via ADB:
   ```bash
   adb install -r apps/android/app/build/outputs/apk/debug/app-debug.apk
   ```

---

## Repository Layout

- `apps/android/` — Native Kotlin + Jetpack Compose Android / Fire TV app
- `screenshots/` — App screenshots referenced in this README
- `shared/` — API contract docs and Xtream/M3U test fixtures
- `.github/` — Android CI workflow (`build-android.yml`)

---

## Links & Acknowledgements

- Upstream project: https://github.com/bsogulcan/another-iptv-player
- Website and user guides: https://another-iptv-player.com
- Contributing: [CONTRIBUTING.md](CONTRIBUTING.md)
- Privacy policy: [PRIVACY_POLICY.md](PRIVACY_POLICY.md)

Name inspired by [Another Redis Desktop Manager](https://github.com/qishibo/AnotherRedisDesktopManager).  
`libmpv` Android binaries built via media-kit's [`libmpv-android-video-build`](https://github.com/media-kit/libmpv-android-video-build).  
Xtream Codes API behavior documented by [JUL1EN094](https://github.com/AndreyPavlenko/Fermata/discussions/434).

---

## License

MIT License — see [LICENSE](LICENSE). Use only with a legal IPTV service you are authorized to access.
