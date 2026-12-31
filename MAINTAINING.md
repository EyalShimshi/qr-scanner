# Maintaining QR Scanner

Notes for the owner and future maintainers: how builds are made and released, the signing key, crash reports and the rules for changing the app. The process behind all of this is [BUILD-PLAYBOOK.md](BUILD-PLAYBOOK.md); what the app does and why is in [SPEC.md](SPEC.md).

## Builds

Nothing is compiled on a computer: every push to `main` runs **Actions → Build APK** ([build.yml](.github/workflows/build.yml)), which:

1. builds the shrunk release APK, and writes any compile errors to the run's **Summary** page in a box to copy;
2. checks the APK: its permissions must be on QR Scanner's list (camera, vibration, internet, contacts, location, Wi-Fi state; a library can add others, and CI names them), and its native code must be aligned for 16 KB memory pages;
3. runs the unit tests (failures also go to the Summary), then reads the codes the tests drew, a sample of every kind Create makes, with zxing-cpp, the reader the app scans with ([read-created-codes.py](.github/scripts/read-created-codes.py)); a table of what each read goes to the Summary, and a code that reads differently fails the run (the images are kept as the `created-codes-<run>` artifact);
4. opens the APK on an Android 14 emulator ([smoke-test.sh](.github/scripts/smoke-test.sh)): over the newest published build and fresh, from every entry point; it creates a QR code from shared text, waits for *Scans correctly*, saves the code and scans the saved image, checks that the camera is off while the result shows, and returns with *Scan again* and Back. On the dark theme it checks that text and icons drawn on the background are light, then it chooses a place on Create's map and fills in the emulator's Wi-Fi network. If anything crashes or doesn't show, the run fails and keeps a screenshot, the screen's text and the log as an artifact;
5. only then publishes a pre-release `build-<run>` with `qr-scanner-<run>.apk`, `mapping-<run>.zip`, and [.github/release-notes.md](.github/release-notes.md) as its notes.

Pushes that change only Markdown files don't start a build. To build anyway: **Actions → Build APK → Run workflow**.

**Versions:** the version code is the run number, so each build installs over the previous one. The version name is `0.<minor>.<run>`; raise `minorVersion` in [app/build.gradle.kts](app/build.gradle.kts) every round, and rewrite `.github/release-notes.md` with the round's summary.

**Official releases:** push a tag such as `v1.0.0`. The build is then named `1.0.0` and published as a regular release; it requires the release key.

## Signing key

Every build must be signed with the same key, or Android refuses to install it over the previous one. The key lives only in encrypted **repository secrets**, which builds of pull requests from forks can't read.

**Create it once (about 3 minutes):**
1. Open **Actions → Create release signing key → Run workflow**.
2. When it finishes, download the **release-signing-key** artifact from the run's page and unzip it.
3. Open **Settings → Secrets and variables → Actions → New repository secret** and add:
   - `RELEASE_KEYSTORE_BASE64` with the contents of `RELEASE_KEYSTORE_BASE64.txt`;
   - `RELEASE_KEYSTORE_PASSWORD` with the contents of `RELEASE_KEYSTORE_PASSWORD.txt`.
4. Keep `qr-scanner-release.keystore` and the password somewhere safe and private, such as a password manager. If the key is lost, users must uninstall to update.
5. Delete the artifact from the run's page (it also expires after a day).
6. Run **Actions → Build APK → Run workflow**, or push, to get a build signed with the key.

Without the secrets (in a fork, for example), builds are signed with a throwaway debug key and can't update other builds.

**Developer verification:** from 2027 Google requires apps installed outside Google Play on certified phones to be registered. Before sharing widely, register the package `io.github.eyalshimshi.qrscanner` and the key's SHA-256 fingerprint in the [Android Developer Console](https://developer.android.com/developer-verification/guides/open-source-app-registration). The key workflow prints the fingerprint in its log. Installs with `adb` are exempt.

## The website

The app's page is [www.shimshii.com/qr-scanner](https://www.shimshii.com/qr-scanner/), and the homepage has a QR Scanner card. Both live in the site's repository, [EyalShimshi.github.io](https://github.com/EyalShimshi/EyalShimshi.github.io) (GitHub Pages; the DNS for shimshii.com is on Cloudflare):

- `qr-scanner/`: `index.html` (every text in Hebrew and English), `style.css` (the app's dark Material colors), `app.js` (language, the top bar, and the download button) and `icon.svg` (the launcher icon);
- `index.html` and `css/style.css` at the root: the homepage card (class `qr`).

A new build needs no change there: `app.js` asks GitHub for the newest `build-N` release with `qr-scanner-N.apk` and points the download button at it, with the version from the release's title (`QR Scanner 0.2.N`). If GitHub doesn't answer (offline, or its limit of 60 requests an hour), the button opens the Releases page. Change the page when the app's features or install steps change, and keep the certificate fingerprint in its FAQ in step with the signing key.

## Updates inside the app

QR Scanner checks GitHub's list of releases once a day (`update/AppUpdates.kt`, `update/UpdateRules.kt`; Stips+'s design, SPEC.md D-29). A newer `build-N` with `qr-scanner-N.apk` is announced once with a message, marked with a dot on the settings buttons, and offered at the top of Settings and in *Settings → About*. *Update* opens the APK in the browser (never in GitHub's app), the browser downloads it, and Android's installer installs it over the app because it's signed with the same key.

- QR Scanner never downloads or installs APKs itself and must not hold `REQUEST_INSTALL_PACKAGES`: Play Protect treats apps that do as malware that drops other apps.
- Automatic checks can be turned off in *Settings → About → Check for updates*. GitHub allows 60 requests an hour per address; a check that gets no answer is retried an hour later.
- **A store build** (F-Droid, Google Play) must set `UpdateRules.SELF_UPDATE = false`: stores update apps themselves, and Google Play's policy forbids updating any other way.

## The map

Every map (Create → Place → *Choose on the map*, History's map, a scan's place in its details) is `VectorMap` (`ui/components/VectorMap.kt`, SPEC.md D-42): MapLibre Native drawing OpenFreeMap's vector tiles with the styles bundled in `app/src/main/assets/map` (Liberty for light, Dark for dark). `MapStyles` prepares them when a map opens: labels in the app's language, and on the dark map every color lifted onto the app's surface color and brightened, so streets and labels stay readable (tested in `MapStylesTest`).

- **The emulator draws no labels or icons** on the maps: MapLibre's OpenGL renderer and the emulator's software GPU don't get along (maplibre/maplibre-native#3648). Phones draw them; check labels on a phone.
- **Loading:** MapLibre never asks again for a tile whose download failed while the style stays. `MapNetwork` gives it an OkHttp client that tries each request up to 3 times (`MapRetry`); `VectorMap` follows the tiles (`MapLoad`, from `addOnTileActionListener`) and sets the style again with its sources renamed (`MapStyles.renamed`) while holes are left. A veil hides the map until its streets are in. If a map loads badly on a phone, Settings → Performance shows the last map's times, tiles and reloads; `adb logcat -s QrScannerMap` shows the same as it happens.
- **Overlays on a map** (History's markers) go at `screenPoint` positions with `Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { … }`: the map never mirrors, so neither the corner they start from nor the offset may (a Box's start is the right edge in Hebrew).
- **Refreshing the styles:** `curl -L -o app/src/main/assets/map/liberty.json https://tiles.openfreemap.org/styles/liberty` (and `dark`). Check a light and a dark map afterwards (the smoke test keeps `history-map.png` and `history-map-dark.png`).
- **Credits:** *© OpenFreeMap © OpenMapTiles © OpenStreetMap* stays visible on every map (`MapAttribution`); MapLibre's own logo and attribution button are off. The licenses screen and `res/raw/notices.txt` list MapLibre, the styles and the data.
- **Updating MapLibre:** use `org.maplibre.gl:android-sdk-opengl` (the plain `android-sdk` now requires Vulkan), and check that the APK still installs and the native library stays 16 KB aligned (CI does both).
- MapLibre caches tiles itself (in the app's files, up to its default size). OpenFreeMap is free with no key and no limits it enforces; if it ever goes away, another OpenMapTiles-schema source can replace the URLs in the styles.

Without a connection the map shows *The map needs an internet connection*; the coordinate fields still work. Place search uses Android's `Geocoder`, which some phones don't have (the search field then isn't shown).

## Backups

Two kinds (SPEC.md D-40, D-41; the file format is SPEC-04 §6):

- **The backup file** is whatever the user chose in Android's file picker; QR Scanner holds lasting access to it and rewrites it when the app goes to the background after a change. Adding a setting that makes sense on another phone? Add it to `BackupSettings` and both `SettingsRepository.backupSettings()` and `applyBackupSettings()`. A changed stored field must still read old backups.
- **Android's backup** takes only `files/system-backup/backup.json.gz`, which `SystemBackupAgent` writes just before a backup while *Back up with Android* is on. Never widen `res/xml/backup_rules.xml` or `data_extraction_rules.xml` to the history or the settings files. To try it on a phone or emulator by hand:

```bash
adb shell bmgr enable true
adb shell bmgr transport com.android.localtransport/.LocalTransport
adb shell settings put secure backup_local_transport_parameters is_encrypted=true
adb shell bmgr backupnow io.github.eyalshimshi.qrscanner
adb uninstall io.github.eyalshimshi.qrscanner && adb install qr-scanner-<number>.apk   # restores at install
adb shell bmgr transport com.google.android.gms/.backup.BackupTransportService         # back to Google's
```

## Crash reports

Release builds are shrunk and obfuscated, so stack traces name classes like `a.b.c`.

- After a crash, the app offers *Copy details* and *Report on GitHub* on its next launch. The report starts with `QR Scanner <version> (<build>)` and holds only technical details; nothing is sent automatically.
- A new issue titled `Crash: …` runs **Decode crash report** ([decode-crash.yml](.github/workflows/decode-crash.yml)), which comments with the original names, using the build's `mapping-<build>.zip` from its release. To decode again: **Actions → Decode crash report → Run workflow** with the issue number.
- The smoke test decodes crashes on the emulator the same way, in the run's Summary.

## Changing the app

- Follow the compile-first-time rules (BUILD-PLAYBOOK §4): verify library APIs in their sources, and list what you couldn't verify.
- Every user-visible string goes in [values/strings.xml](app/src/main/res/values/strings.xml) **and** [values-iw/strings.xml](app/src/main/res/values-iw/strings.xml) (Hebrew, gender-neutral), with the same placeholders; `StringsTest` checks this.
- New code types: a parser in `content/`, its place in `ContentParser`'s detection order (SPEC-04 §2), a presentation in `ui/components/Presenter.kt`, actions in `actions/ContentActions.kt`, and unit tests with real examples.
- Icons: [AppIcons.kt](app/src/main/java/io/github/eyalshimshi/qrscanner/ui/components/AppIcons.kt) holds Material icon paths, so the app doesn't need the large icons library.
- Permissions: only the camera, vibration, internet and network state, contacts, location and Wi-Fi state (SPEC.md D-26, D-28, D-30); CI fails the build if a library adds another. Contacts and location are asked for only when the button that needs them is tapped, never at start. Media3, which CameraX pulls in, adds `ACCESS_NETWORK_STATE`; the manifest removes it. Never add `REQUEST_INSTALL_PACKAGES` (see *Updates*).
- The internet is for update checks and the map only (D-28). A new network call needs a line in the README's *Privacy* section and, if it isn't essential, a switch to turn it off (DESIGN-PHILOSOPHY §11).

**Quick checks before pushing** (BUILD-PLAYBOOK Appendix D, PowerShell, in the repository folder):

```powershell
# Every resource file is well-formed XML (prints the broken ones)
Get-ChildItem app/src/main/res -Recurse -Filter *.xml | ForEach-Object {
  $file = $_.FullName
  try { [xml](Get-Content $file -Raw -Encoding UTF8) | Out-Null } catch { "Broken XML: $file" }
}
# An apostrophe in a string must be escaped as \' (prints the offending lines)
Select-String -Path app/src/main/res/values*/strings.xml -Encoding UTF8 -Pattern '<string[^>]*>(?!")[^<]*(?<!\\)'''
```

## Library updates

- **zxing-cpp** stays at 3.1.1 until the Kotlin toolchain reaches 2.4: newer versions are compiled with Kotlin 2.4 (SPEC.md D-15).
- Update AGP, Kotlin, Compose and CameraX together, from a combination that an official sample builds with.
- After any update, check the build's Summary for R8's missing rules and the APK check.

## Security

- **Settings → Actions → General:** require approval for workflows from outside contributors.
- Never add a `pull_request_target` workflow that checks out a pull request's code: it would run with the secrets.
- No secrets in the repository or its history; `.gitignore` excludes keystores.

## Working on a network share

The repository sits on a network share, so git needs `-c "safe.directory=%(prefix)///rfintfs/users/EYALS1/qr-scanner"` on each command (or a one-time `safe.directory` entry, if you choose to add one).
