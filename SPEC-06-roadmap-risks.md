# SPEC-06 — Roadmap and risks

## 1. Milestones

| Version | Content | Status |
|---|---|---|
| v0.1 | Pipeline; scanning (camera and images), result card with actions for every type in SPEC-04, link safety, continuous mode, history with stars, filters, search and CSV export, creating QR templates and barcodes with the self-check, shortcuts and tile, settings, English + Hebrew | Done (build 5) |
| v0.2 | Owner feedback: results full screen with the camera off (D-25), a stronger found-code vibration (D-26); the page on www.shimshii.com (D-27) | Done (build 7) |
| v0.3 | Owner feedback: light text on the dark theme (D-33), quick motion and a real *Animations* switch (D-34); pickers in Create (contacts, numbers, email domains, the current Wi-Fi network, a place map; D-30, D-31); updates inside the app (D-29); every barcode format the app can read (D-32) | Done (build 13) |
| **v0.4** | Owner requests: Edge Zoom (D-35); reading hard codes, with zxing-cpp 3.2.3 (D-36, D-37; B-03 auto-zoom included); where each camera scan happened (D-38), on a map in History (D-39); backups to a file such as on Google Drive (D-40) and into Android's backup (D-41) | This round |
| v0.5 (menu) | Owner feedback from the phone; pick from: B-04 choose among several codes, B-07 Custom Tabs, B-11 open links right away, B-02 Matter pairing code, B-06 widget, B-09 styled codes | Next |
| v1.0 | Polish, screenshots, fastlane metadata, developer verification, first tagged release | Later |

## 2. Spikes

See [SPEC-03 §12](SPEC-03-architecture.md#12-technical-spikes).

## 3. Risks

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| A compile error costs a CI round trip | High | Low | Versions copied from Shidur/Open Tiles; signatures checked in sources; quick local checks |
| R8 removes something reached by reflection or JNI | Medium | High | zxing-cpp ships keep rules; the smoke test runs the native decoder through the self-check before publishing |
| The CI emulator has no usable camera | High | Low | The smoke test doesn't depend on it; real scanning is tested on the phone |
| Slow decoding on old phones with every "try" option on | Medium | Medium | Measured in Settings → Performance; options can be split across frames later |
| OEM contacts or calendar apps ignore some extras | Medium | Low | Standard extras only; *Copy* always available |
| `ACTION_WIFI_ADD_NETWORKS` blocked (guest user, device policy) | Low | Medium | Fallback: copy password + open Wi-Fi settings |
| Developer verification blocks sideloading for unregistered apps (2027) | High (later) | High | Register before sharing widely (D-22) |
| Lost signing key | Low | High | Owner keeps the keystore in a password manager |
| Look-alike links in Hebrew/other scripts flagged too eagerly | Medium | Low | Warnings never block opening; wording is calm |
| OpenFreeMap goes away or limits requests (a free, donated service) | Low | Medium | The map says it needs a connection and the coordinate fields still work; another OpenMapTiles-schema source can replace the URLs in the bundled styles (MAINTAINING.md *The map*) |
| MapLibre's OpenGL renderer fails on an old or unusual GPU | Low | Medium | It's MapLibre's widely used OpenGL ES build; the smoke test draws maps on the emulator's software GPU; History's list and the coordinate fields work without the map |
| GitHub's limit of 60 API calls an hour (shared networks) | Medium | Low | Daily checks, an hour's wait after a failure, *Check now* in Settings, and Obtainium or the website as other ways to update |
| Play Protect flags the app as installing other apps | Low | High | It never downloads or installs APKs and has no `REQUEST_INSTALL_PACKAGES`; the browser downloads, Android installs (D-29) |
| A scan's location is slow or missing (indoors, location off, approximate only) | Medium | Low | The scan is saved at once and gets its place later (Android's stored reading under a minute old, else one new reading for up to 40 s); without one it simply has no place. Places can be removed one by one or all at once |
| A storage app (Google Drive's included) doesn't take rewrites of the backup file, or drops QR Scanner's access | Medium | Medium | Three write modes (`wt`, `rwt`, `w`), reading that ignores leftovers, and Settings saying what went wrong with *Choose the backup file again*; the smoke test writes through Android's own picker |
| Android doesn't restore a sideloaded app's backup on a new phone (it depends on the phone and on how the app is installed) | Medium | Low | The backup file is the dependable way; *Restore from a backup* works anywhere |
| A backup file falls into the wrong hands (no password, the owner's choice) | Low | Medium | It goes only where the user chose; Settings and README say what's in it; Android's backup is end-to-end encrypted |
| A new barcode encoder writes codes other scanners misread | Medium | Medium | Every created code is read back by zxing-cpp before it can be shared (D-21); CI reads each format's test symbols back too |

## 4. Open questions

| # | Question | Default until answered |
|---|---|---|
| Q-01 | Should created codes appear in History by default? | Yes, marked Created, when shared, saved or shown full screen |
| Q-02 | A setting to open links right away (with a warning)? | No (B-11) |
| Q-03 | Product names online (Open Food Facts)? The app now has internet (D-28), but only for updates and the map | No: it would send what you scan |
