# SPEC-03 — Architecture

## 1. Overview

```mermaid
flowchart LR
    subgraph UI[Compose UI]
      Scan[ScanScreen + CameraPreview] --> VM[MainViewModel]
      History[HistoryScreen / DetailScreen] --> VM
      Create[CreateScreen / EditorScreen] --> VM
      Settings[SettingsScreen] --> VM
    end
    Camera[CameraX LifecycleCameraController] -->|YUV frames| Analyzer[FrameAnalyzer]
    Analyzer -->|zxing-cpp| Engine[ScanEngine]
    Analyzer -->|detections| VM
    VM --> Gate[ScanGate]
    VM --> Parser[ContentParser]
    VM --> HistoryRepo[HistoryRepository: history.json]
    VM --> SettingsRepo[SettingsRepository: SharedPreferences]
    Create --> Encoder[CodeEncoder: ZXing core] --> Image[CodeImage: Bitmap] -->|self-check| Engine
    VM --> Launcher[Launcher: intents]
```

One activity, Compose, one Gradle module. Long-lived objects live in `AppContainer`, created by the `Application` (no DI framework). One `MainViewModel` holds the app's state; screens are stateless where possible.

## 2. Stack

| Part | Choice | Version | Source |
|---|---|---|---|
| Build | AGP (Kotlin built in), Gradle | 9.2.1, 9.5.0 | Shidur and Open Tiles CI |
| Language | Kotlin, JVM target 17 | 2.4.21 (D-36: zxing-cpp 3.2.3 is built with 2.4) | [kotlinlang.org](https://kotlinlang.org/docs/releases.html) |
| SDK | compile / target / min | 37 / 36 / 30 | D-04 |
| UI | Compose BOM (UI 1.12.1, Material 3 1.4.0) | 2026.09.00 | same |
| Activity / lifecycle / core | activity-compose, lifecycle-*-compose, core-ktx | 1.13.0, 2.11.0, 1.19.0 | same |
| Navigation | navigation-compose (type-safe routes) | 2.9.8 | Shidur |
| Serialization | kotlinx-serialization-json + plugin | 1.11.0 | same |
| Coroutines | kotlinx-coroutines-android | 1.11.0 | same |
| Camera | CameraX camera-camera2, camera-lifecycle, camera-view | 1.7.0 (stable 2026-11-18; minSdk 24) | [Google Maven](https://developer.android.com/jetpack/androidx/releases/camera) |
| Reading codes | `io.github.zxing-cpp:android` | 3.2.3 (D-36) | Maven Central; Apache-2.0; ships `-keep class zxingcpp.** { *; }`; 16 KB-aligned |
| Creating codes | `com.google.zxing:core` | 3.5.4 | Maven Central; Apache-2.0; pure Java (also used by unit tests). What it can't write, QR Scanner's own encoders write (§6), ported from [zint](https://github.com/zint/zint) (BSD-3-Clause) |
| Tests | JUnit | 4.13.2 | same |

**APIs checked in sources before use:** zxing-cpp 3.2.3 `BarcodeReader` (options, a `var`, so one reader changes pass per frame; `read(ImageProxy)` reads the image's current crop rect on every call; `read(Bitmap, Rect, Int)`; result fields; `returnErrors` adds codes found but not read, with their corners and an error, which count toward `maxNumberOfSymbols`; positions are relative to the cropped, rotated image; bitmaps must be RGBA_8888 or A_8), CameraX 1.7.0 `CameraController` / `LifecycleCameraController` / `PreviewView` / `TapToFocusInfo`, Material 3 1.4.0 (`ModalBottomSheet`, `TopAppBar` and `TimePicker` are experimental: opted in per file; `SegmentedButton`, `FilterChip`, `DatePicker` are stable), ZXing 3.5.4 writers (hints below).

## 3. Packages

| Package | Contents |
|---|---|
| `qrscanner` | `QrScannerApplication`, `AppContainer`, `MainActivity`, `CrashReporter`, `ScanTileService` |
| `scan` | `BarcodeFormat` (our stable format names), `ScanEngine` (zxing-cpp readers, `ReadPass`), `FrameAnalyzer`, `ViewMapping` (pure), `ScanGate` (pure), `ReadingAssist` (pure), `ZoomDial` (pure), `ImageScanner` |
| `content` | `ParsedContent` (sealed types), `ContentParser` and one parser file per family, `UrlSafety`, `ProductCodes`, `Csv` — all pure Kotlin, unit-tested |
| `create` | `Template` (what can be created), `PayloadBuilder`, `BarcodeInput` and `Gs1Input` (pure), `CodeEncoder` (ZXing and `symbols/` → `CodeMatrix`, pure JVM), `symbols/` (QR Scanner's own encoders, pure JVM), `CodeImage` and `MaxiCodeShape` (Android bitmaps, PNG, self-check); the pickers' pure parts: `PickedContact`, `PickedPlace`, `EmailDomains`, `CurrentNetwork` |
| `map` | The maps' logic (D-42): `MapStyles` (the bundled styles in the app's language and, dark, colors; sources named anew to load again; the ground color; pure), `MapLoad` (from MapLibre's tile news: whole, still coming, or holes; pure), `MapRetry` (which requests go again; pure), `MapNetwork` (MapLibre set up with an OkHttp client that tries again), `TileMath` (Web Mercator world coordinates; pure), `MapMarkers` (grouping History's markers on a grid and framing points; pure). The map itself is `ui/components/VectorMap.kt`: `VectorMap` (MapLibre's `MapView` in a TextureView, so it fades, slides and clips with the UI; its lifecycle; the style, prepared once and kept; the veil until its streets are in; loading it again while it has holes), `VectorMapState` (camera, saved across rotation; screen positions for overlays), `WarmMap` (prepares the style when History opens) and `MapStats` (Settings → Performance) |
| `places` | Scan places (D-38): `ScanPlaces` (one location reading per scan, shared by scans waiting for it), `PlaceRules` (when a reading is a scan's place; pure) |
| `update` | The app's own updates: `UpdateRules` (GitHub releases; pure), `AppUpdates` (daily check, state) |
| `data` | `Settings` (prefs as flows), `ScanRecord` (with its optional `ScanPlace`), `HistoryRepository` |
| `backup` | Backups (D-40, D-41): `BackupFormat` (the file; pure), `BackupMerge` (adding a backup's scans; pure), `Backups` (the chosen file: lasting access, writes, reading and restoring), `SystemBackup` and `SystemBackupAgent` (Android's backup) |
| `actions` | `ContentActions` (which actions a content offers; pure), `Launcher` (the intents), `Device` (contacts, the current Wi-Fi network, location, place search) |
| `ui` | `MainViewModel`, `QrScannerApp` (shell, navigation), `Routes`, `ScanHaptics`, `theme/`, `components/`, `screens/` |

## 4. The camera pipeline

1. `CameraPreview` (an `AndroidView` with `PreviewView`, `COMPATIBLE` mode so it animates with Compose) gets a `LifecycleCameraController` bound to the navigation entry's lifecycle: leaving the Scan tab or the app stops the camera.
2. Use cases: preview + image analysis only; both 16:9 (`AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY`); analysis at 1920×1080, or 1280×720 once the phone averaged over 140 ms a frame (setting `hd_frames`, D-37) (`ResolutionStrategy`, closest higher then lower), `STRATEGY_KEEP_ONLY_LATEST`, YUV_420_888, on one background thread.
3. `FrameAnalyzer`: computes the part of the frame visible on screen (`ViewMapping.visibleCrop`, FILL_CENTER), sets it as the image's crop rect, reads it with zxing-cpp (`tryHarder`, `tryRotate`, `tryInvert`, `tryDownscale` on, as zxing-cpp's C++ defaults; up to 8 symbols, `returnErrors`), taking turns at the passes plain, denoise, plain, global threshold (`ReadPass`, D-37). When nothing valid was read but a 2D code was found (an error result at least 24 px across), it sets the crop to that code plus 25% (`ViewMapping.frameRegion`, the inverse of the display rotation) and reads it again with gaps closed, both thresholds. It keeps the valid results, maps their corners to view coordinates (`ViewMapping.toView`), and reports them with the frame's decode time, its size, and the code still unread (view pixels). `ReadingAssist` turns those into *Hold steady*, focus requests (`CameraControl.startFocusAndMetering` at the code, from the preview's metering point factory) and zoom requests, which the Scan screen applies to the camera.
4. `ScanGate` decides what's new: normal mode shows the code nearest the center and, after its result closes, ignores it until it has been out of view for 1.5 s of running camera (the clock restarts when the camera streams again); continuous mode accepts each code once per session, at most one per 500 ms.
5. `MainViewModel` parses the content, saves the record (if history is on), triggers feedback (vibration, beep) and either sets the result (`MainViewModel.result`, with a new id) or bumps the tray.
6. A new result opens `ResultRoute`, a full-screen destination above Scan: the Scan screen leaves the composition, which unbinds the camera (the camera light goes off). Back pops it; `QrScannerApp` sees the route gone and closes that result, so the Scan screen binds the camera again. Shortcuts, the tile and other apps close a shown result before they navigate, and the result screen is popped before a tab is left, so it never becomes part of a tab's saved state.
7. Until the camera is unbound, the analyzer skips frames while a result exists.

**Images:** `ImageScanner` decodes with `ImageDecoder` (software allocator, longest side ≤ 2560 px, converted to ARGB_8888 when needed), reads with every option on and up to 255 symbols, off the main thread.

**Pictures that read nothing** (D-37): `ScanEngine.readImage` tries the global threshold, then crops each code found but not read (plus 25%) and enlarges it twice when it's under 900 px, then enlarges the whole picture twice when its longer side is at most 1200 px (a 23 MB copy at most); each with gaps closed, both thresholds.

**Edge Zoom** (D-35): a `pointerInput` on the Scan screen's root reads touches in the Initial pass, before the preview. It consumes nothing until a touch that started in a side strip has moved 12 dp vertically; from then on it consumes every change, and Compose's interop sends the preview `ACTION_CANCEL`, ending its tap-to-focus and pinch. `ZoomDial` (pure) maps the drag to the zoom ratio; `CameraController.setZoomRatio` applies it. The bulge is a `Canvas` without touch handling, over the preview.

**Timings** (Settings → Performance): camera ready = binding to the first `STREAMING` preview state; decode time = average over the last 30 frames; found after = from scanning (re)start to the accepted code.

## 5. Content parsing

`ContentParser.parse(text, format, contentType, bytes)` returns a `ParsedContent` (sealed). Detection order and every format: [SPEC-04 §2](SPEC-04-data.md#2-detection-order). Parsers never throw: anything malformed falls back to the next rule, finally `Text`. `ContentActions.of(content)` lists the actions (primary first), and `Launcher` turns an action into an intent, catching `ActivityNotFoundException`.

## 6. Creating codes

- `Template` lists the QR templates (Text, Link, Wi-Fi, Contact, Email, Phone, SMS, Place, Event) and the barcode templates in Create's groups (`TemplateGroup`: 2D codes, products and books, shipping and industry). Some share a format and differ in their input rules: ISBN is EAN-13, ITF-14 is ITF, GS1-128 is Code 128. `PayloadBuilder` turns form fields into a payload ([SPEC-04 §4](SPEC-04-data.md#4-what-qr-scanner-writes)); `BarcodeInput` validates digits, character sets, check digits and GS1 data (`Gs1Input`) with plain-language errors.
- `CodeEncoder` returns a `CodeMatrix` (modules, no quiet zone):
  - **ZXing's writers** (`MultiFormatWriter`, size 0×0 for one pixel per module, `MARGIN=0`) for QR, Data Matrix, Aztec, PDF417, EAN/UPC, Code 128, Code 39, Code 93, ITF and Codabar, and for the formats built on them: GS1-128 (FNC1 first and after each variable-length value, ZXing's `ñ` escape), Code 39 Full ASCII (every character outside `0–9 A–Z`, space, `-` and `.` written as its Full ASCII pair, so text like `50%OFF` can't be read as pairs), Code 32 (the 9 digits as 6 base-32 Code 39 characters) and PZN (`-` and 8 digits in Code 39).
  - **QR Scanner's own encoders** in `create/symbols/` for what ZXing can't write (D-32), ported from zint (BSD-3-Clause) and checked against zxing-cpp's readers: `MicroQrEncoder` (M1–M4, the smallest version at the highest level that fits, the best of 4 masks; one mode for the whole text; ASCII only, as Micro QR has no ECI), `RmqrEncoder` (all 32 sizes, the smallest area at level M, H when it fits too; non-ASCII as UTF-8 behind ECI 26), `MicroPdf417Encoder` (text, byte and numeric compaction; ECI 3 for Latin-1, ECI 26 for other text; the smallest variant of 6 rows or more; rows 2 modules high), `MaxiCodeEncoder` (mode 4, the shortest encodation of Latin-1 text, 93 codewords), `DataBarEncoder` (Omnidirectional, Limited, and single-row Expanded with the GS1 Barcode Syntax Dictionary's AIs) and `TelepenEncoder` (full ASCII).
- `CodeImage` adds the quiet zone (QR 4 modules, 2D 2, 1D 10) and scales with whole pixels. ITF symbols of 14 digits get bearer bars (4 modules) above and below. MaxiCode is drawn as smoothed hexagons with its bullseye (`MaxiCodeShape`: zint's geometry, since readers sample the hexagons' centers inside the symbol's bounding box).
- **Hints (checked in ZXing 3.5.4):**
  - QR: `ERROR_CORRECTION=M` (falls back to L when too long); `CHARACTER_SET=UTF-8` only when the text isn't plain ASCII (adds an ECI header).
  - Data Matrix: `DATA_MATRIX_COMPACT=true` + `CHARACTER_SET=UTF-8` for non-ASCII (the only path that honors the charset).
  - Aztec and PDF417: `CHARACTER_SET=UTF-8` for non-ASCII; PDF417 `MARGIN=0` (its default is 30 px).
  - Code 39/93: basic character set only, uppercased (ZXing would silently switch to "extended" mode, which many scanners can't read); Full ASCII is its own template and format.
- **Self-check:** the rendered bitmap is decoded with zxing-cpp (`isPure`, then a normal pass); the result must equal the payload (Codabar compared without its guard letters; EAN/UPC as one number, since zxing-cpp reports UPC-A as a 13-digit EAN-13 and UPC-E as the 13 digits of its UPC-A).
- **In CI:** `CreatedCodesTest` draws samples of every barcode template the way `CodeImage` does (its pixels; MaxiCode's hexagons with AWT from `MaxiCodeShape`), and `.github/scripts/read-created-codes.py` reads each with zxing-cpp 3.2.3's Python package, the app's reader, comparing text and format.
- **Output:** PNG (white background, at least 1024 px wide) shared through a `FileProvider` (`cache/shared/`), or saved with `MediaStore` to `Pictures/QR Scanner` (no permission on Android 10+).

## 7. Data

- **Settings:** one SharedPreferences file exposed as a `Flow<AppSettings>` (Shidur's pattern).
- **History:** `files/history.json`, `{"version":1,"scans":[…]}` ([SPEC-04 §5](SPEC-04-data.md#5-the-history-file)). Loaded once in the background; held in a `StateFlow`; every change is queued to a conflated channel that one writer coroutine drains, writing a temp file and renaming it (atomic). At most 10,000 entries (oldest unstarred dropped).
- **Session state** (the shown result, continuous session, timings) lives in the ViewModel.
- **Backup file** (D-40): a document chosen with `ACTION_CREATE_DOCUMENT` (`application/json`), kept with `takePersistableUriPermission` (read and write). `MainActivity.onStop` asks for a backup; if the content's SHA-256 fingerprint differs from the last one written, the JSON is written on `Dispatchers.IO` with `openOutputStream(uri, "wt")` (else `rwt`, else `w`). `SecurityException` means access was lost, `FileNotFoundException` on every mode that the file is gone. Restoring reads with `ACTION_OPEN_DOCUMENT` (at most 64 MB) and merges on the main thread ([SPEC-04 §6](SPEC-04-data.md#6-backups)).
- **Android's backup** (D-41): `allowBackup="true"`, `fullBackupOnly`, `backupAgent=".backup.SystemBackupAgent"`; `backup_rules.xml` (Android 11) and `data_extraction_rules.xml` (12+) include only `files/system-backup/backup.json.gz`. `onFullBackup` writes it (gzipped backup JSON, from the files on disk: Android may run the agent without the app's `Application`) only while the switch is on, calls `super.onFullBackup` and deletes it. `onRestoreFinished` renames it to `restored.json.gz`, which `Backups` merges once the history has loaded.

## 8. Platform integrations

| Integration | How |
|---|---|
| Launcher shortcuts | `res/xml/shortcuts.xml`: actions `…action.SCAN_IMAGE`, `…action.CREATE`, `…action.HISTORY` on `MainActivity` |
| Quick Settings tile | `ScanTileService` → `startActivityAndCollapse(PendingIntent)` on Android 14+, the `Intent` overload before; `StatusBarManager.requestAddTileService` from Settings on 13+ |
| Share / Open with | `SEND` `text/plain` → editor; `SEND` and `VIEW` `image/*` → image scan |
| Wi-Fi | `Settings.ACTION_WIFI_ADD_NETWORKS` with one `WifiNetworkSuggestion` (WPA2 `setWpa2Passphrase`, WPA3 `setWpa3Passphrase`, open, hidden `setIsHiddenSsid`); WEP or an invalid passphrase → copy password + `Settings.Panel.ACTION_INTERNET_CONNECTIVITY` |
| Wi-Fi Easy Connect | `Settings.ACTION_PROCESS_WIFI_EASY_CONNECT_URI` with the `DPP:` URI, when `WifiManager.isEasyConnectSupported()` |
| Contacts | `ContactsContract.Intents.Insert.ACTION` with `RawContacts.CONTENT_TYPE`, NAME/PHONE/EMAIL/COMPANY/JOB_TITLE/POSTAL/NOTES, extra phones, emails and websites as `Insert.DATA` rows |
| Calendar | `ACTION_INSERT` on `CalendarContract.Events.CONTENT_URI` with begin/end millis, all-day, title, location, description |
| Phone, SMS, email, maps | `ACTION_DIAL tel:`, `ACTION_SENDTO smsto:` + `sms_body`, `ACTION_SENDTO mailto:` + extras, `ACTION_VIEW geo:` |
| Clipboard | `ClipboardManager`; passwords and OTP setups flagged `EXTRA_IS_SENSITIVE`; our own "Copied" message only below Android 13 |
| Brightness | Full-screen code sets the window's `screenBrightness` to 1 while shown |
| Haptics | Found code: `ScanHaptics`, `Vibrator.vibrate(VibrationEffect.createOneShot(80 ms, 255))` (default amplitude on motors without amplitude control); Android scales it with the user's vibration settings. Star: `View.performHapticFeedback(CLOCK_TICK)`. Edge Zoom: `GESTURE_START`, then `SEGMENT_FREQUENT_TICK` / `SEGMENT_TICK` on Android 14+, `CLOCK_TICK` / `CONTEXT_CLICK` before (`ZoomHaptics`, D-35) |
| Beep | `ToneGenerator(STREAM_NOTIFICATION)` `TONE_PROP_BEEP`, off by default |
| Files | Android's file picker (`ActivityResultContracts.CreateDocument`, `OpenDocument`) for the backup file and restoring (D-40); no storage permission |
| Backup | `BackupAgent` with Auto Backup's full-data backup and XML rules (D-41) |

## 9. Permissions

| Permission | Why |
|---|---|
| `CAMERA` | Scanning, asked at start. `android.hardware.camera.any` is declared not required, so phones and Chromebooks without a camera can still scan images and create codes |
| `VIBRATE` | The found-code vibration (D-26). Granted at install; Android never asks the user about it |
| `INTERNET` | The daily update check (`api.github.com`, D-29) and the maps' tiles (`tiles.openfreemap.org`, D-42). Granted at install. Never used for scanned or created content |
| `READ_CONTACTS` | Create → Contact → *Choose a contact*, asked on the first tap: the chosen contact's data rows (D-30). Choosing a phone number uses Android's number picker, which grants that one row without the permission |
| `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` | Asked together on the first tap of *Use the current network* (Create → Wi-Fi: `WifiInfo.getSSID()` needs the same permission as `getScanResults()`, fine location, on every Android version) or *My location* (place picker; approximate is enough), and for **scan places** (D-38): offered once by *Save where you scan?* when the app opens, or from Settings and History's map. Read only right after a camera scan: `getLastKnownLocation` when under a minute old (and within 100 m with precise location), else one `getCurrentLocation` (fused provider on Android 12+, else network, else GPS), timed out after 40 s. No background location |
| `ACCESS_WIFI_STATE` | Reading the connected network and the scan results' capabilities. Granted at install |
| `ACCESS_NETWORK_STATE` | MapLibre checks for a connection before loading tiles (D-42). Granted at install |
| *(none else)* | CI prints the APK's permissions and fails on any other. Never `REQUEST_INSTALL_PACKAGES`: updates are installed by Android from the browser's download |

## 10. Networking

| Call | When | What's sent |
|---|---|---|
| `GET https://api.github.com/repos/EyalShimshi/qr-scanner/releases?per_page=20` | At most once a day, when the app comes to the screen and *Check for updates* is on; or *Check now* | Nothing but the request, with `User-Agent: QRScanner/<version>` |
| `GET https://tiles.openfreemap.org/planet` and `…/planet/<version>/{z}/{x}/{y}.pbf`; `…/fonts/…`, `…/sprites/…` | While a map (the place picker, History's map, a scan's place in its details) shows an area, labels or icons MapLibre hasn't cached (D-42) | The tiles' coordinates (so the areas shown), MapLibre's own User-Agent |
| Android's `Geocoder` | A place search, and naming the place under the pin | The typed text or the coordinates, to the phone's geocoding service (Google's on most phones); QR Scanner itself doesn't connect |

`HttpURLConnection` on background threads, 15 s timeouts, closed in `finally` on the same thread. Responses are size-capped (tiles 512 KB, the release list 4 MB) and parsed defensively; a failure never surfaces as an error dialog.

## 11. Security

- Nothing opens without a tap; blocked link schemes never open; intents for links use `CATEGORY_BROWSABLE`.
- No exported components except the launcher activity (with its share and view filters) and the tile service (protected by `BIND_QUICK_SETTINGS_TILE`); the `FileProvider` isn't exported.
- No data leaves the phone except what the user shares or backs up: the backup file goes only where the user chose; Android's backup gets only the staged copy, only while *Back up with Android* is on and only end-to-end encrypted (or to a new phone). The backup file isn't encrypted (the owner's choice), like a CSV export.
- Updates: *Update* opens the APK's GitHub URL in a browser (`Intent.selector` set to a browsable `https:` intent, so GitHub's app can't take it); only URLs under the repository's `releases/download/` are offered. Android's installer accepts the APK only if it's signed with the same key.
- Cleartext HTTP is off (Android's default since API 28); every call above is HTTPS.

## 12. Technical spikes

| Spike | Question | Result |
|---|---|---|
| S-01 | Can CI exercise the native decoder without a camera? | Yes: share text → editor → self-check decodes the rendered code with zxing-cpp in the shrunk release build; the smoke test waits for "Scans correctly" |
| S-02 | zxing-cpp vs our Kotlin toolchain | 3.2.x is built with Kotlin 2.4 metadata; 3.1.1 matched 2.3.x (D-15). Round 4: Kotlin 2.4.21 and zxing-cpp 3.2.3 (D-36) |
| S-03 | Mapping detections onto the preview | Pure math in `ViewMapping`, unit-tested for 0/90/180/270° rotations and crops |
| S-04 | One switch for every animation, Material's included | The app's own `Recomposer` (`View.createLifecycleAwareWindowRecomposer` with an `AppMotionScale` element, passed to `setContent(parent = …)`): Compose reads `MotionDurationScale` from the recomposer's context for every animation; 0 ends them at once (D-34) |
| S-05 | A map without a map library | Raster tiles drawn on a `Canvas` with whole-pixel edges, parent tiles scaled up while children load; MapLibre would add ~20 MB (D-31) |
| S-04 | Hebrew in 2D codes | ZXing needs `CHARACTER_SET` (and compaction for Data Matrix); unit tests round-trip Hebrew through every 2D format |
