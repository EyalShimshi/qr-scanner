# SPEC-05 — Quality and release

## 1. Test strategy

| Layer | What | Where |
|---|---|---|
| Unit (JVM) | Every parser (Wi-Fi escapes, vCard folding and QP, MECARD, BIZCARD, events and time zones, mailto/MATMSG, SMS forms, geo, otpauth, EPC, Swiss, UPI, EMVCo/Pix with the BCB test vector and CRC, crypto, FIDO, DPP, Matter, HC1, BCBP, AAMVA, GS1 HRI and raw, product codes, ISBN/ISSN, UPC-E); `UrlSafety`; `PayloadBuilder` (and build → parse round trips); `BarcodeInput` and `Gs1Input` (ISBN, GTINs, GS1 data, Code 32 and PZN check digits, Full ASCII lengths); `CodeEncoder` → ZXing reader round trips for the formats ZXing writes, including Hebrew in 2D codes; QR Scanner's own encoders (`create/symbols/`) against zint's reference symbols and, where ZXing reads the format, read back by it; `ViewMapping` (and its inverse, back to frame pixels); `ScanGate`; `ZoomDial` (Edge Zoom's logarithmic dial, notches, lens stops); `ReadingAssist` (when to hint, focus and zoom); `PlaceRules` (which location reading becomes a scan's place); `BackupFormat` (round trips, leftovers after the end, history files, files that aren't backups, fingerprints) and `BackupMerge` (known scans, stars and places, taken ids, the 10,000 limit); history JSON (unknown fields, defaults, places kept and impossible ones dropped, a rescan keeping its place); CSV quoting; the pickers (contact fields, email completions, Wi-Fi names and security); the maps (`MapStyles`: labels in the app's language, the dark map's colors, every color format the styles use, sources named anew, the ground color; `MapLoad`: holes, tiles still coming, the reload pauses; `MapRetry`: which requests go again; Web Mercator coordinates; `MapMarkers` grouping and framing); update rules (newest build, own files only, daily checks) | `app/src/test` |
| Created codes | Samples of every barcode template, drawn as the app draws them (`CreatedCodesTest`), read back by zxing-cpp 3.2.3, the reader the app scans with; text and format must match | `app/build/created-codes`, `.github/scripts/read-created-codes.py` |
| Resources | Every English string has a Hebrew translation with the same placeholders | `StringsTest` |
| Launch (emulator) | The shrunk release APK installs over the previous build and fresh; opens from the launcher, every shortcut action, the tile and the share sheet; survives rotation; creates a code from shared text and checks it ("Scans correctly"), saves it and scans the saved image (share and "Open with"); the result shows full screen with the camera off (Android's app-ops record), and *Scan again* and Back return to the camera; drags up the camera's right edge with injected touches (`input motionevent`) and expects the zoom chip, keeping a screenshot of the bulge; on the dark theme, checks four elements drawn on the background for light pixels (`light-pixels.py` on a raw screenshot); chooses a place on the map and gets a code that scans; fills in the emulator's Wi-Fi network (*AndroidWifi*); answers *Save where you scan?* on the first open (*Turn on*, location already granted by `install -g`) and opens History's map (*No places yet*: its scans come from pictures and created codes, which get no place); backs up to a file through Android's file picker (*Save* in Downloads) and finds it, gives its scans places, clears the history, restores the file through the picker (leaving the app after *Clear history* must not have emptied it) and sees the places on History's map (screenshots, light and dark), switches the app to Hebrew (`cmd locale set-app-locales`) and expects the markers where they were in English, whole on the screen (screenshot), then stops backing up; turns on *Back up with Android*, backs up to the emulator's local transport with encryption (`bmgr backupnow`), installs again and finds the history (`bmgr restore` if Android didn't restore at install); opens Settings; fails on a crash | `.github/scripts/smoke-test.sh` |
| Manual (owner) | Real camera, real codes: the round summary's checklist | Phone |

## 2. Static checks

- R8 full mode on release builds; missing rules are printed in the build summary.
- Before every push (BUILD-PLAYBOOK Appendix D): XML well-formedness, apostrophes in strings, git status.
- CI prints the APK's permissions and **fails on any permission not on the list**: camera, vibration, internet, network state (MapLibre, D-42), contacts, fine and coarse location, Wi-Fi state (D-26, D-28, D-30). `REQUEST_INSTALL_PACKAGES` is never on it (D-29). It also checks the 16 KB alignment of native libraries.

## 3. CI/CD

`.github/workflows/build.yml`, on every push to `main` (documentation-only pushes skip it) and on demand:

1. JDK 21, Gradle 9.5.0.
2. Restore the release key from secrets (without them, as in forks: a throwaway debug key, with a warning; tags require the release key).
3. `gradle assembleRelease`; errors go to the run's Summary in a copyable box.
4. Permission and alignment checks.
5. Unit tests; failures go to the Summary. Then the created codes are read with zxing-cpp (Python 3.13, `zxing-cpp==3.2.3`, Pillow); a table of what each read goes to the Summary, and the images are kept as an artifact.
6. Smoke test on an Android 14 emulator (Pixel 6 profile, x86_64, KVM), over the newest published build and fresh; its screenshots (the dark theme, the map), the screen text and the log are kept as an artifact.
7. Only then: publish a pre-release `build-<run>` with `qr-scanner-<run>.apk` and `mapping-<run>.zip`; its notes are `.github/release-notes.md` (the round's summary).

`create-signing-key.yml` (once) and `decode-crash.yml` (decodes obfuscated crash reports in new `Crash:` issues) come from Open Tiles.

## 4. Versioning

- `versionCode` = the CI run number; `versionName` = `0.<minor>.<run>` for development builds; a tag `vX.Y.Z` names an official release.
- `minorVersion` in `app/build.gradle.kts` goes up every round (v0.1 → 1).

## 5. Signing

One RSA-4096 key, made by *Create release signing key*, kept in the encrypted secrets `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD` (D-11). Builds from forks can't read them. Lost key = users must reinstall: the owner keeps the keystore in a password manager.

## 6. Distribution

| Channel | Status |
|---|---|
| GitHub Releases | Every build as a pre-release; tags as releases |
| Obtainium | Add `https://github.com/EyalShimshi/qr-scanner`, turn on *Include prereleases*; keep *Verify the 'latest' tag* off |
| F-Droid | Eligible (no proprietary code, no network); needs 3 months of public history, fastlane metadata, and ideally reproducible builds. Not submitted |
| IzzyOnDroid | Not possible: its inclusion policy rejects apps created with generative AI |
| Google Play | Not planned (would need targetSdk 37 from Aug 2027 and a developer account) |
| **Developer verification** | Before sharing widely: register `io.github.eyalshimshi.qrscanner` and the key's SHA-256 in the Android Developer Console (global rollout from 2027; `adb` installs exempt) |

## 7. Crash reporting and diagnostics

- An uncaught-exception handler saves `QR Scanner <version> (<build>)`, the device, Android version and stack trace to `files/last_crash.txt`.
- The next launch offers *Copy details* / *Report on GitHub* (a pre-filled issue titled `Crash: …`, the report shortened to fit a URL) / *Close*. Nothing is sent automatically.
- *Decode crash report* comments the de-obfuscated trace on the issue.
- Settings → Performance shows the camera start time, the frame decode time and the time to find a code.

## 8. Licensing and notices

- The app: GPL-3.0-or-later.
- Bundled: zxing-cpp (Apache-2.0), ZXing (Apache-2.0, with its NOTICE), AndroidX/CameraX (Apache-2.0; camera-core includes libyuv, BSD-3-Clause), Kotlin and kotlinx (Apache-2.0), Material Icons (Apache-2.0). Apache-2.0 is compatible with GPLv3.
- **Settings → Open-source licenses** lists each with its copyright line and license; `THIRD_PARTY_NOTICES.md` in the repository does the same.
- "QR Code is a registered trademark of DENSO WAVE INCORPORATED." in About and the README.

## 9. Privacy

| Data | Where | Leaves the phone? |
|---|---|---|
| Camera frames | Memory only, analysed and dropped | Never |
| History (with scan places) | `files/history.json` | Only when you share, export or back it up: to the backup file you chose (D-40), or Android's end-to-end encrypted backup while *Back up with Android* is on (D-41) |
| Settings | SharedPreferences | Only the portable ones, inside a backup (as above) |
| Crash report | `files/last_crash.txt` | Only if you tap *Report on GitHub* (opens the browser) |
| A chosen contact, the Wi-Fi network's name | In the editor's fields only | Only in the code you share |
| Map tiles | MapLibre's cache in the app's files | No: they come from OpenFreeMap, which sees which areas are shown |
| Update check | `shared_prefs/updates.xml` (the newest build offered) | No: only the request for GitHub's list of releases is sent |

The app uses the internet only for the update check and the map's tiles (D-28); place search goes through Android's geocoder. What is scanned or created is never sent.

## 10. Operations

- Owner tests every round on the phone; problems become issues (playbook §8).
- Library updates: check zxing-cpp releases when the toolchain reaches Kotlin 2.4 (D-15); CameraX and Compose with the toolchain.
