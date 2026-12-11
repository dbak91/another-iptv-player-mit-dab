# Repository Rules (`another-iptv-player-mit-dab`)

## 1. Repository Identity

- This repository (`dbak91/another-iptv-player-mit-dab`) is the **public MIT-licensed** Android / Fire TV IPTV player (`applicationId = dev.android.anotheriptvplayer.mit`).
- Never confuse this checkout with `C:\Users\PC\source\repos\another-iptv-player` (`dbak91/another-iptv-player-custom`), and never modify the custom repo for MIT requests.

## 2. Dedicated Signed Release Folder & Naming Rule (Mandatory)

Every signed release APK intended for **VirusTotal scanning** or **GitHub Releases** MUST go into ONE dedicated folder at the repository root using ONE consistent naming convention:

- **Dedicated folder:**
  `releases\` (absolute: `C:\Users\PC\source\repos\another-iptv-player-mit-dab\releases\`)
- **Canonical filename format:**
  - `releases\another-iptv-player-mit-v<versionName>.apk`
  - `releases\another-iptv-player-mit-v<versionName>.apk.sha256`

### Strict Rules for Releases

1. **No other output folders:** Never create or write signed APKs into `dist\`, `apps\android\dist\`, `Desktop`, or temp directories, and never point the user to the raw Gradle output path (`apps\android\app\build\outputs\apk\release\app-release.apk`).
2. **One ready-to-upload APK in `releases\`:** Before placing a newly built signed APK into `releases\`, remove older `.apk` / `.sha256` files from `releases\` (prior versions remain archived on GitHub Releases). That way `releases\` always holds only the single current signed APK + `.sha256` for immediate VirusTotal / GitHub upload.
3. **Never skip signing:** Confirm `apps\android\keystore.properties` exists and verify the release build uses `signingConfigs.getByName("release")` before publishing or scanning.
4. **Always print the full Windows path in plain text:** When reporting a signed APK for VirusTotal or sideloading, output the exact full path (e.g. `C:\Users\PC\source\repos\another-iptv-player-mit-dab\releases\another-iptv-player-mit-v1.2.apk`) in plain text / a code block—never hide it behind a basename-only markdown link—along with its lowercase SHA-256 hash and exact byte size.
5. **Never commit `.apk` binaries to git:** `releases/` is git-ignored. Attach the `.apk` and `.sha256` from `releases\` only to the GitHub Release (`gh release create v<versionName>`).

## 3. Standard Release Command Sequence

```powershell
Set-Location C:\Users\PC\source\repos\another-iptv-player-mit-dab\apps\android
.\gradlew.bat testDebugUnitTest assembleRelease --console=plain

Set-Location C:\Users\PC\source\repos\another-iptv-player-mit-dab
New-Item -ItemType Directory -Force -Path releases | Out-Null
Remove-Item -Force releases\*.apk, releases\*.sha256 -ErrorAction SilentlyContinue

$ver = "1.2" # match versionName in apps/android/app/build.gradle.kts
$dst = "releases\another-iptv-player-mit-v$ver.apk"
Copy-Item -Force "apps\android\app\build\outputs\apk\release\app-release.apk" $dst
$hash = (Get-FileHash $dst -Algorithm SHA256).Hash.ToLowerInvariant()
"$hash  another-iptv-player-mit-v$ver.apk" | Set-Content -Encoding ascii "$dst.sha256"
```

## 4. Git Hygiene

- Stage modified files explicitly by name—never use `git add -A`.
