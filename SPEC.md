# QR Scanner — Specification

> **A free, open-source Android app that scans every kind of QR code and barcode, keeps a private history, and creates codes on the spot. No ads, no tracking, and what you scan never leaves the phone.**

| | |
|---|---|
| **Status** | v0.4, round 4 (build 22): Edge Zoom, reading hard codes, scan places on a map, backups; round 4.1 (hotfix): Kav-like vector maps with their own theme |
| **Date** | 2026-12-13 |
| **License** | GPL-3.0-or-later |
| **Distribution** | GitHub Releases (APK, Obtainium) |
| **Process / look** | [BUILD-PLAYBOOK.md](BUILD-PLAYBOOK.md) / [DESIGN-PHILOSOPHY.md](DESIGN-PHILOSOPHY.md) |

---

## Documents

| # | Document | Contents |
|---|---|---|
| 01 | [Product](SPEC-01-product.md) | Problem, prior art, goals and non-goals, personas, release scope, **functional requirements F-01…**, non-functional requirements, backlog |
| 02 | [Design](SPEC-02-design.md) | Principles, information architecture, navigation, **every screen** (wireframes), states, motion, RTL, accessibility, words |
| 03 | [Architecture](SPEC-03-architecture.md) | Stack and versions, packages, the camera pipeline, content parsing, creating codes, storage, permissions, intents, **technical spikes** |
| 04 | [Content formats](SPEC-04-data.md) | The "data" of this app: every payload format it reads and writes, detection order, the history file, governance |
| 05 | [Quality and release](SPEC-05-quality-release.md) | Tests, CI, versioning, signing, distribution, crash reports, privacy, licensing |
| 06 | [Roadmap and risks](SPEC-06-roadmap-risks.md) | Milestones, risks, **open questions** |

## At a glance

- **Scan:** opens straight onto the camera. Reads QR, Micro QR, rMQR, Aztec, Data Matrix, PDF417, MaxiCode, EAN/UPC, Code 39/93/128, Codabar, ITF, DataBar and more, including inverted and sideways codes, with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp). A strong vibration, an optional beep, and the viewfinder corners spring onto the code; the result opens full screen and the camera turns off until you go back. Flashlight, tap to focus, pinch to zoom, and **Edge Zoom**: slide up or down along either side of the camera, with an elastic bulge and dial-like ticks. Hard codes (blurry, worn, dot-style, small) get extra ways of reading, a closer look, focus, *Hold steady* and an automatic zoom. Photos and screenshots too (photo picker, Share, Open with).
- **Understands the content:** links (with safety warnings), Wi-Fi (one tap to join), contacts, events, phone, SMS, email, places, one-time-password setups, SEPA/Swiss/UPI/EMVCo payments, crypto addresses, app links, passkey sign-ins, Wi-Fi Easy Connect, Matter, product codes and ISBNs, GS1 data, boarding passes, driver's licences. Nothing opens until you tap.
- **Continuous mode:** keeps scanning and saves each new code, for stock-taking and tickets.
- **History:** on the phone only; search, filters, stars, delete with Undo, CSV export; an off switch. **On a map**: camera scans can keep where they happened (asked once; read for a moment after each scan, never tracked), and History switches between a list and a map of markers that merge into groups. **Backups**: to a file you choose (Google Drive or anywhere), kept up to date, and optionally into Android's end-to-end encrypted backup.
- **Create:** QR codes for text, links, Wi-Fi, contacts, email, phone, SMS, places and events, and 26 other kinds in three groups: 2D (Data Matrix, Aztec, PDF417, Micro QR, rMQR, MicroPDF417, MaxiCode), products and books (EAN-13/8, UPC-A/E, ISBN, GS1 DataBar, Limited, Expanded), shipping and industry (Code 128, GS1-128, ITF, ITF-14, Code 39, Full ASCII, Code 93, Codabar, Telepen, Code 32, PZN), each tile with an icon shaped like its code. Every code is read back by the scanner before you share it ("Scans correctly"). Share, save to the gallery, or show full screen at full brightness. Share any text or link to QR Scanner to make a code.
- **Fills codes in from the phone:** choose a contact or a number, the Wi-Fi network you're on, a place on an OpenStreetMap map (search, *My location*); email domains complete with one tap.
- **Updates itself the safe way:** a daily check of GitHub's releases; *Update* opens the APK in the browser and Android installs it.
- **Shortcuts:** launcher shortcuts and a Quick Settings tile.
- **Look:** Material 3, wallpaper colors, accents, dark and pure black. English and Hebrew.
- **Privacy:** what you scan never leaves the phone. At start the camera is the only permission asked for; location is offered once for scan places, and contacts and location are otherwise asked for only when their picker is tapped. Places stay in the history on the phone, and backups go only where you choose. The internet is used for the daily update check and the maps' pictures, nothing else. No accounts, no ads, no analytics.

## Decision log

| # | Topic | Decision | Source / rationale |
|---|---|---|---|
| D-01 | Name and ID | **QR Scanner**, package `io.github.eyalshimshi.qrscanner` | Owner (name); agent (ID, like Shidur and Open Tiles). "QR Code" is Denso Wave's trademark; "QR Scanner" doesn't use it, and the notice is in About and the README ([05 §8](SPEC-05-quality-release.md#8-licensing-and-notices)) |
| D-02 | Scanning engine | **zxing-cpp** reads; **ZXing (Java) core** creates | Owner. zxing-cpp: Apache-2.0, every format, fast native code, F-Droid-friendly; its Android wrapper can't write ([03 §2](SPEC-03-architecture.md#2-stack)). ML Kit is proprietary, sends usage data and rules out F-Droid |
| D-03 | Internet | ~~**No INTERNET permission**~~ **Replaced by D-28 (round 3).** Links and product searches still open in the browser | Owner. CI fails a build whose APK asks for a permission that isn't on its list (D-26, D-28, D-30) |
| D-04 | Platform | **minSdk 30** (Android 11, 93.5% of phones), targetSdk 36, compileSdk 37 | Owner. Wi-Fi join is then one system dialog on every phone. [apilevels.com](https://apilevels.com/), 2026-12-10 |
| D-05 | After a scan | **A result** with the right one-tap action; nothing opens by itself. Shown full screen since v0.2 (D-25) | Owner. Safe against malicious codes |
| D-06 | History | **On by default**, on the phone only, with an off switch and *Clear history* | Owner |
| D-07 | v0.1 scope | The core plus **image scanning, barcode creation, share-to-create, shortcuts and tile, continuous mode, stars and filters** | Owner picked every option |
| D-08 | Languages | **English + Hebrew** | Owner |
| D-09 | License | **GPL-3.0-or-later** | Owner |
| D-10 | Pushing | The agent commits and pushes | Owner |
| D-11 | Signing | **Release key in encrypted repository secrets** from day 1, made once by a workflow | Owner; playbook §7 |
| D-12 | Visibility | **Public now** (the owner flips the switch) | Owner |
| D-13 | Distribution | **GitHub Releases + Obtainium**; the app stays F-Droid-eligible. IzzyOnDroid is ruled out: it rejects apps written with generative AI | Agent; research ([05 §6](SPEC-05-quality-release.md#6-distribution)) |
| D-14 | Stack | Kotlin 2.3.21 (built into AGP 9.2.1), Gradle 9.5.0, Compose BOM 2026.09.00 (Material 3 1.4.0), CameraX 1.7.0, Navigation Compose 2.9.8, kotlinx.serialization 1.11.0; one module, no DI framework | Agent: versions copied from Shidur's and Open Tiles' CI-tested builds |
| D-15 | zxing-cpp version | ~~3.1.1, not the newest 3.2.2~~ Replaced by D-36 (round 4) | 3.2.x is compiled with Kotlin 2.4 (metadata 2.4.0, stdlib 2.4.20); our compiler was 2.3.21. Upgraded with the toolchain in round 4 |
| D-16 | Camera API | CameraX **`LifecycleCameraController` + `PreviewView`** | Agent: the combination zxing-cpp's own demo uses; tap-to-focus, pinch-to-zoom, torch and lifecycle come built in. Signatures checked in the 1.7.0 sources |
| D-17 | Storage | History in **one JSON file** (kotlinx.serialization), settings in SharedPreferences exposed as flows | Agent: playbook §4, simplest storage that works; no code generation |
| D-18 | Parsing | **Content is parsed when shown**, from the stored text; only the text, format and metadata are stored | Agent: parser improvements reach old history |
| D-19 | Link safety | Host shown first, full link below; warnings for http, numeric hosts, look-alike letters, `user@host`, link shorteners and unusual ports; `intent:`, `javascript:`, `file:`, `content:` and `data:` are never opened | Agent; practice of privacy-focused scanners |
| D-20 | Wi-Fi join | **`Settings.ACTION_WIFI_ADD_NETWORKS`** (Android 11+): a system dialog saves the network. WEP and invalid passwords fall back to *Copy password* + Wi-Fi settings | Agent; no Wi-Fi permissions needed |
| D-21 | Self-check | **Every created code is decoded back** with the scanner; the screen says *Scans correctly*. The CI smoke test uses it to run the native decoder in the shrunk release build | Agent |
| D-22 | Developer verification | Register the package and key fingerprint before sharing widely (Google's global rollout starts 2027; `adb` installs are exempt) | Research: [developer.android.com/developer-verification](https://developer.android.com/developer-verification) |
| D-23 | Navigation | **Three tabs: Scan · History · Create**; Settings from a gear icon; the app opens on Scan | Agent: DESIGN-PHILOSOPHY §3.1, "one tap to value" |
| D-24 | Backups | ~~`allowBackup="false"`: history never leaves the phone, not even to a cloud backup~~ Replaced by D-40 and D-41 (round 4) | Agent: privacy promise; CSV export was the way to move history. The owner asked for backups in round 4 |
| D-25 | Result presentation | **Full screen**, replacing the bottom sheet: the camera turns off while a result shows; Back or *Scan again* turns it on. The code just shown is ignored until it has been out of view for 1.5 s with the camera running. Continuous mode keeps its tray and the camera | Owner, round 2. The camera light goes off as soon as there's something to read |
| D-26 | Found-code vibration | **One 80 ms pulse at full strength** through `Vibrator`, instead of the system's light `CONFIRM` tick. Adds `VIBRATE`, a permission granted at install that Android never asks about | Owner asked for a stronger haptic, round 2; agent picked the means |
| D-27 | Website | The app's page is **www.shimshii.com/qr-scanner** (the `qr-scanner/` folder of the `EyalShimshi.github.io` repository), plus a card on the homepage; its download button finds the newest build by itself | Owner, round 2; the site's pattern from Stips+ ([MAINTAINING.md](MAINTAINING.md#the-website)) |
| D-28 | Internet | **`INTERNET`, for two things only:** a daily update check with GitHub's list of releases (D-29) and the maps' tiles (OpenFreeMap since D-42) while a map is open: the place picker (D-31), History's map and a scan's place in its details (D-39). Replaces D-03. Update checks have an off switch; nothing scanned or created is ever sent | Owner, round 3: asked for a self-updater and a map. Every network call is listed in the README (DESIGN-PHILOSOPHY §11) |
| D-29 | Updates | **Stips+'s design:** once a day GitHub's list of releases says whether a newer `build-N` with `qr-scanner-N.apk` is out; *Update* opens that APK in the browser, which downloads it, and Android's installer puts it over the app (same signing key). QR Scanner never downloads or installs apps itself and has no `REQUEST_INSTALL_PACKAGES`: an app that does looks to Play Protect like malware that drops other apps | Owner, round 3 ("without Google Play alerts"); Stips+ D-145 |
| D-30 | Permissions on demand | **Contacts** (`READ_CONTACTS`) when *Choose a contact* is tapped in Create → Contact; **location** (`ACCESS_FINE_LOCATION`) when *Use current network* (Create → Wi-Fi) or *My location* (place picker) is tapped. Phone and SMS numbers come from Android's number picker, which needs no permission. Each is asked at that moment only; at start the camera is still the only one. Round 4: location is also offered once for *Save where you scan* (D-38) | Owner, round 3. Android shows the Wi-Fi name only to apps with location access; without contacts access its picker gives an app a single number, email or address |
| D-31 | Place picker | **A map in the app:** drag the map under a pin, search with Android's `Geocoder`, or jump to *My location*. ~~Tiles from `tile.openstreetmap.org`, drawn by the app~~ Drawn by MapLibre from OpenFreeMap since D-42 | Owner, round 3. MapLibre would add ~20 MB; Google's map SDK needs Play services and an API key. Round 4.1: the owner chose MapLibre for the look |
| D-32 | New barcode formats | **Every format QR Scanner can read back**, so every created code is still self-checked (D-21): Micro QR, rMQR, MicroPDF417, MaxiCode, GS1 DataBar (Omnidirectional, Limited, Expanded), Telepen, and ISBN, ITF-14, GS1-128, Code 39 Full ASCII, Code 32 and PZN. Formats it can't read (MSI, Code 11, postal codes…) are left out | Owner, round 3 ("all you can find"). ZXing's Java writers make only the first 13; the rest are QR Scanner's own encoders, checked in CI by zxing-cpp |
| D-33 | Content color | **`LocalContentColor` is `onSurface` at the theme's root.** Text and icons outside a `Surface` (Create's title and gear, History's ⋮, result text) took Compose's default black, invisible on the dark theme. The smoke test checks them on the dark theme | Owner reported it, round 3 |
| D-34 | Motion | **Screens fade in over 150 ms and out over 90 ms** (Navigation's default was a 700 ms fade). **The *Animations* switch turns off every animation:** the app's recomposer has its own `MotionDurationScale`, 0 while the switch is off and the system's animator scale otherwise, which Material's components follow too | Owner, round 3: "much much quicker", and off should be off |
| D-35 | Edge Zoom | **The owner's spec, after Bump:** invisible 40 dp strips along both sides of the camera; a touch there turns a zoom dial once it has moved 12 dp up or down (drag up to zoom in). The dial is logarithmic between the camera's smallest zoom and 10× (1× → 2× takes the same travel as 2× → 4×) and moves by the drag's share of the zone between the top and bottom controls (× 1.25), never snapping to the finger. A Gaussian-like bulge (two cubic Béziers, mirrored per side) follows the finger and springs in and out; a readout shows the zoom only while dragging; a light haptic tick every 10% of zoom and a firmer one at lens stops (0.5×, 1×, 2×, 3×, 5×, 10× where the camera has them) and at the ends, never closer than 30 ms. No gesture exclusion: Android's Back gesture already lets go of a touch that starts vertically (AOSP `EdgeBackGestureHandler`), so Back keeps working along the whole edge, and taps, pinches and sideways swipes pass through until the dial engages. All values are constants in `EdgeZoomConfig`; a Settings switch turns it off; screen readers get *Zoom in* / *Zoom out* actions | Owner, round 4 |
| D-36 | zxing-cpp version | **3.2.3**, with Kotlin 2.4.21 (replaces D-15) | 3.2.2 fixes a 3.1.1 regression where blur or noise bridged a QR code's finder rings so the code wasn't found at all ([#1207](https://github.com/zxing-cpp/zxing-cpp/issues/1207)); 3.2.x also improves QR, Micro QR, rMQR and PDF417 detection. Same reader API; built with Kotlin 2.4.20 |
| D-37 | Reading hard codes | **Camera frames at 1920×1080** (1.5× the detail of 1280×720; a phone whose average read takes over 140 ms falls back to 1280×720 from the next camera start). **Frames take turns at ways of reading:** every other frame plain, in between with small gaps closed (zxing-cpp's 3×3 closing: dot-style and worn QR, Data Matrix, Aztec) or with one threshold for the whole picture. **A code found but not read** (zxing-cpp returns its corners) is read again in the same frame around it, closer, both ways; if it still fails, the camera focuses on it, *Hold steady* shows, and when it's small near the middle the camera zooms in (up to 3×, not within 4 s of the user zooming; a Settings switch). **Pictures** try the other threshold, then an enlarged look at codes found but not read, then the whole picture enlarged when it's small | Owner, round 4 ("improve scanning for damaged codes") |
| D-38 | Scan places | **Camera scans can keep where they happened**, in the history file on the phone only (`place`: latitude, longitude, accuracy). Asked once, by a card over the camera when the app opens after the update (on a fresh install, once the camera is allowed): *Save where you scan?* explains that places stay on the phone; *Turn on* brings Android's location dialog (precise or approximate, both fine). The location is read for a moment after each scan, never tracked: Android's stored reading when it's under a minute old (and within 100 m when precise location is allowed), else one new reading (up to 40 s) shared by every scan waiting for it. Pictures and created codes get no place. Settings: an on/off switch, *Allow location* when it was taken away, *Delete saved places* (with Undo); a scan's details can remove its place | Owner, round 4: "every scan saved … along with the place it was scanned in (ask for gps permissions and explain it's all local)"; camera scans only and asking on open were the owner's picks |
| D-39 | History's map | **A list/map switch next to History's search**; search and filters apply to both. Markers show each scan's type and merge into numbered groups where they'd overlap (48 dp); a marker opens a card with the scan, a group zooms in, or lists its scans when they're at one spot. The map frames what's shown (again when the search or filter changes) and keeps its view while a scan's details are open; *Show all places* reframes. A scan's details show its place on a small map, which opens History's map on it. Round 4.1: the map fills the screen, under the status bar, with the search and filters floating over it on a soft fade; markers stay put in Hebrew (they're placed in absolute coordinates, as the map never mirrors) | Owner, round 4 (picked over a fourth tab); round 4.1: "the locations move opposite to the map", "clips weirdly on its top" |
| D-40 | A backup file | **Back up to a file**: Android's file picker chooses where (Google Drive, a folder on the phone, any storage app), and QR Scanner keeps lasting access to that one file. Whenever the app goes to the background and the history or settings changed (a SHA-256 fingerprint of the content), it rewrites the file (mode `wt`, else `rwt` or `w`; anything after the backup's end is ignored when reading), but never with an empty history: leaving the app right after *Clear history* keeps the backup, and only *Back up now* empties it. The file is JSON: every scan as in the history file (stars, places) and the settings that make sense on another phone (SPEC-04 §6). No account, no password (the owner's choice). *Restore from a backup* reads such a file (or a history file), shows what it holds, and adds the scans that aren't there yet; its settings optionally. Settings shows when it last backed up and any problem (no access, moved or deleted, failed) | Owner, round 4: backups "on the user's google drive (if possible, or think of another way if not)". Picked over Drive's API, which needs Google sign-in, Play services and Google's app verification |
| D-41 | Android's backup | **Back up with Android** (off by default) puts a copy into Android's own backup (Google's, on most phones), only when it's end-to-end encrypted (`requireFlags="clientSideEncryption"` on Android 11, `disableIfNoEncryptionCapabilities` on 12 and newer) or in a transfer to a new phone. `allowBackup` is on, but the backup rules take only `files/system-backup/backup.json.gz`, which a `BackupAgent` (`fullBackupOnly`) writes just before each backup and only while the switch is on; the history file and the settings themselves are never taken. After a restore the agent sets the file aside, and the next time the app opens it adds the scans like a restore, takes the settings, and says how many came back. Replaces D-24 | Owner, round 4: both backups were picked |
| D-42 | Maps like Kav's | **MapLibre Native (OpenGL build, BSD-2) drawing OpenFreeMap's vector tiles** for every map: History's map, a scan's place and the place picker. The Liberty style (light) and the Dark style are bundled (`assets/map`) and prepared when a map opens: labels show one name in the app's language (`name:he` or `name:en`, else the local name) instead of the Latin and local names together, and on the dark map every color is "screen"-blended with the app's surface container color, so it's lighter than the style's near-black and takes the app's tint, wallpaper colors included. Rotation and tilt are off. Tiles, glyphs and sprites come from `tiles.openfreemap.org` (free, no key); MapLibre keeps its own cache. The native library makes the APK about 18 MB (stored compressed, `useLegacyPackaging`), raising N-03's budget; MapLibre needs `ACCESS_NETWORK_STATE` (granted at install). Replaces the app's own raster renderer (D-31) | Owner, round 4.1: "make it look like Kav", and "a little more light than the very dark Kav map". The owner accepted the larger APK. CARTO's rasters now need an API key; OpenFreeMap has no rasters |
| D-43 | Map theme | **A map theme of its own:** System (follows the phone, whatever the app's theme), Light or Dark, under the app's theme in Settings → Colors. Backed up with the other settings | Owner, round 4.1 |

## Next steps

1. **Owner:** try round 3 on the phone (the round summary's checklist), from [www.shimshii.com/qr-scanner](https://www.shimshii.com/qr-scanner/), the [releases page](https://github.com/EyalShimshi/qr-scanner/releases), or the app's own update offer from now on.
2. **Owner:** before sharing widely, register for developer verification (D-22, [MAINTAINING.md](MAINTAINING.md#signing-key)).
3. Round 4 menu: [06 §1](SPEC-06-roadmap-risks.md#1-milestones).

## Implementation notes: first build (v0.1)

| Spec says | v0.1 does | Why / next step |
|---|---|---|
| zxing-cpp, newest (3.2.2) | 3.1.1 | Kotlin metadata 2.4 vs our 2.3.21 compiler (D-15). Upgrade with the toolchain |
| Codes outlined where they are found | The viewfinder corners spring to the code's bounding box | The mapping from camera frames to the screen is unit-tested; a full polygon outline is a later polish |
| Event dates | Platform-neutral `java.time`, local time zone; all-day when the code has dates only | Time-zone conversions for `TZID` use the phone's tz database |
| Multiple codes in one camera frame | The one nearest the center wins; images list every code they contain | Choosing among several live codes is backlog (B-04) |
| Performance numbers | Camera start, frame decode time and time to find, in Settings → Performance | Kept in memory for the session |
| Data Matrix creation | Square symbols only | ZXing picks rectangles for some lengths; squares are what people and older readers expect. A shape option can come later |

## Implementation notes: round 3 (v0.3)

| Spec says | v0.3 does | Why / next step |
|---|---|---|
| The *Animations* switch turns motion off | The app's own `Recomposer` carries an `AppMotionScale` (`MotionDurationScale`): 0 while the switch is off, else `ValueAnimator.getDurationScale()`; navigation transitions are also `None` | Compose reads the scale for every animation, Material's included; the earlier switch reached three effects only |
| Text readable on every theme | `LocalContentColor` = `onSurface` at the theme root | Compose's default is black; the smoke test checks four elements for light pixels on the dark theme |
| Place picker map | Raster tiles on a `Canvas` (`map/`), memory cache 24 MB, disk cache 48 MB, two downloads at a time; parent tiles scaled up while children load; the world always fills the view's height | No map library (MapLibre ~20 MB); OSM's tile policy in MAINTAINING.md |
| Place search and names | Android's `Geocoder` (async listener on Android 13+, blocking call on a background thread before) | Absent on some phones: the search field is hidden; coordinates still shown |
| Contact picker | `ActivityResultContracts.PickContact`, then `READ_CONTACTS` for the `Data` rows of that one contact | Without the permission only the display name is readable (Android's documentation) |
| Current Wi-Fi network | `WifiManager.getConnectionInfo()` (deprecated on 12+, still filled for apps with fine location) and the scan results' capabilities for the security | Transition WPA2/WPA3 networks get WPA, which every phone can join; Enhanced Open (OWE) gets no password |
| Updates | `HttpURLConnection` + kotlinx.serialization's JSON tree; announced once, a dot on the settings buttons, a card in Settings | Stips+'s rules, its OkHttp swapped for the platform's client |
| New barcode formats (D-32) | ZXing writes 13 formats; QR Scanner's own encoders (`create/symbols/`, ported from zint and checked against zxing-cpp's readers) write Micro QR, rMQR, MicroPDF417, MaxiCode, DataBar (Omnidirectional, Limited, Expanded) and Telepen; GS1-128, Full ASCII, Code 32 and PZN are written through ZXing's Code 128 and Code 39 | No Java library writes these. CI draws samples of every kind and reads them back with zxing-cpp's Python package (SPEC-05 §1) |
| Character sets | rMQR and MicroPDF417 write non-ASCII text behind an ECI (UTF-8; MicroPDF417 Latin-1 as ECI 3); Micro QR takes ASCII only; MaxiCode Latin-1 | Micro QR has no ECI, and readers guess wrongly for text like `25°C` (Shift_JIS) |
| Code 39 Full ASCII | Its own format (`CODE_39_FULL_ASCII`; zxing-cpp's `CODE_39_EXT`): every character outside `0–9 A–Z`, space, `-` and `.` is written as a pair | Plain Code 39 text like `50%OFF` reads differently on Full ASCII readers; the pairs make the created code unambiguous, and History draws it the same way again |
| MaxiCode drawing | Hexagons and the bullseye with zint's geometry (`MaxiCodeShape`), smoothed | Readers sample hexagon centers inside the symbol's bounding box; the proportions must hold |
| MicroPDF417 size | The smallest variant of 6 rows or more | zxing-cpp finds 4-row symbols only when it tries harder |

## Glossary

| Term | Meaning |
|---|---|
| **Payload** | The text (or bytes) stored in a code |
| **Format / symbology** | The kind of code: QR, EAN-13, Data Matrix… |
| **Content type** | What the payload means: a link, a Wi-Fi network, a contact… |
| **Result screen** | The full screen that opens after a scan, with the content and its actions; the camera is off while it shows |
| **Continuous mode** | Scanning that doesn't stop at each code; every new code is saved |
| **Self-check** | Decoding a created code again with the scanner before it is shared |
| **HRI** | Human-readable interpretation: how a scanner prints a code's content, e.g. GS1 data as `(01)…(17)…` |
| **GTIN** | Global Trade Item Number: the 8 to 14 digits on a product's barcode, the last a check digit |
| **ECI** | Extended Channel Interpretation: a marker inside a code that names its character set, e.g. UTF-8 |
| **Full ASCII** | Code 39 (and Code 93) writing characters they lack as pairs: `+A` is `a`, `/D` is `$` |
| **Picker** | A button in Create that fills fields from the phone: a contact, a number, the current Wi-Fi network, a place on the map |
| **Tile** | One 256 × 256 px picture of the map at one zoom level, from OpenStreetMap |
| **Update check** | The daily request for GitHub's list of QR Scanner's releases |
