# Contributing to Another IPTV Player (Android MIT Fork)

Thank you for considering contributing!

For development and testing with the Xtream Codes API, you can use the mock server repository: [xtream-codes-mock-server](https://github.com/bsogulcan/xtream-codes-mock-server) and the sample payloads in `shared/fixtures/`.

## How to Contribute

1. Fork the repository and clone your fork.
2. Create a new branch for your feature or bugfix.
3. Make your changes inside `apps/android/`.
4. Run unit tests and verify the debug build:
   ```bash
   cd apps/android
   ./gradlew :app:testDebugUnitTest :app:assembleDebug
   ```
5. Submit a Pull Request with a clear description.

## Code Style

- Follow standard Kotlin / Jetpack Compose conventions used in `apps/android/`.
- Preserve D-pad focus navigation (`TvFocus.kt`) for Fire TV / Android TV compatibility.
- Write clear, concise commit messages.
