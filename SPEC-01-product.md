# SPEC-01 — Product

## 1. Summary

QR Scanner is a fast, calm, private scanner for Android. It opens on the camera, reads any code in a fraction of a second, explains what the code contains, and offers the one action that fits: join the Wi-Fi, open the link, save the contact. It keeps a history on the phone and creates codes on the spot. It is free, open source (GPL-3.0-or-later), has no ads, and cannot reach the internet.

## 2. Problem and prior art

Scanning a code should take two seconds. On many phones it takes longer, or costs privacy:

| App | What people like | What gets in the way |
|---|---|---|
| Popular ad-supported scanners (Gamma Play "QR & Barcode Scanner", 500M+ installs) | Auto-scan, flashlight, zoom, gallery scan, batch mode, generator, Wi-Fi join | Ads, a Pro upsell, deceptive "Open" buttons, app activity and device IDs collected; one popular scanner turned into adware through an update (Malwarebytes, 2021) |
| [Binary Eye](https://github.com/markusfisch/BinaryEye) (MIT, F-Droid) | Ad-free, reads inverted and odd codes (zxing-cpp), history, generator, Wi-Fi/vCard/EPC/otpauth parsers, continuous mode, Quick Settings tile | Many expert settings; open requests for content-type templates when creating codes, contact sharing and history import |
| Barcode Scanner (Atharok, GPL-3.0), QR Scanner (Privacy Friendly Apps), Ethic QR, Verdetto | Material 3, privacy, link previews before opening | Smaller format coverage, or slower development |
| Pixel Camera, Google Lens, the "Scan QR code" Quick Settings tile | Built in, no install | Google services; no history; no generator; not on every phone |
| ZXing "Barcode Scanner" | The original | Deprecated; doesn't work on Android 14 |

**What QR Scanner adds:** Binary Eye's reading power and privacy with DESIGN-PHILOSOPHY's calm Material 3 look, a safe result screen instead of auto-open, every common content type explained in plain words, a generator with templates that checks its own output, and no internet permission at all.

## 3. Goals and non-goals

**Goals**
1. Two seconds from tapping the icon to a result for a normal code.
2. Read every common symbology, including damaged, small, inverted and sideways codes.
3. Explain the content and offer the right action; never act without a tap.
4. A private, searchable history that stays on the phone.
5. Create correct codes for the common content types and barcodes, checked before they are shared.
6. Feel tactile: haptics, springs, instant feedback.

**Non-goals**
- Online lookups (product names, link reputation): the app has no internet access (D-03). Searches open in the browser.
- Accounts and sync. Backups go only to a file the user chooses, or Android's own encrypted backup (round 4, F-26 to F-28).
- Document scanning, OCR, text recognition.
- Decoding health certificates' signed data (EU DCC) or payment execution; the app shows and hands off.
- Custom-designed codes (logos, colors) in v0.1 (backlog B-09).

## 4. Personas

| Persona | Needs |
|---|---|
| **Noa, everyday user** | Restaurant menus, Wi-Fi at a friend's place, parking-meter links. Wants it instant and safe from scam links |
| **Avi, small-shop owner** | Scans product barcodes in a row for stock-taking, exports a list, prints a Wi-Fi code for customers |
| **Dana, privacy-minded** | No ads, no tracking, no internet; open source she can check |
| **Yossi, traveller** | Boarding passes, tickets, payment codes abroad; wants to see what a code is before paying |

## 5. Release scope

| Release | Scope |
|---|---|
| **v0.1** (this round) | Everything marked P0 below, plus the owner's picks (D-07): image scanning, barcode creation, share-to-create, shortcuts and tile, continuous mode, stars and filters |
| v0.2+ | Backlog ([§8](#8-backlog)) by owner choice |

## 6. Functional requirements

### Scan

| ID | Requirement | Pri | Acceptance criteria |
|---|---|---|---|
| F-01 | **Live camera scanning, every format** | P0 | Opens on Scan. Reads QR (Model 1/2), Micro QR, rMQR, Aztec, Data Matrix, PDF417 (incl. Micro/Compact), MaxiCode, EAN-8/13 (+2/+5 add-ons ignored), UPC-A/E, Code 39/93/128, Codabar, ITF, DataBar (all), DX Film Edge, Telepen; light-on-dark and sideways codes |
| F-02 | **Instant feedback** | P0 | On a new code: a strong 80 ms vibration (the *Vibrate* setting and the system's vibration settings respected), an optional beep, the viewfinder corners spring onto the code, the result screen slides in. Feedback within 100 ms of the decode |
| F-03 | **Result screen** | P0 | Full screen: type icon and name, the main value, details, one primary action and *Copy* / *Share*; nothing opens until tapped. The camera is off while it shows. Back or *Scan again* returns to the camera; the same code isn't shown again until it has left the view for a moment |
| F-04 | **Camera controls** | P0 | Flashlight (hidden without a flash); pinch to zoom with a zoom chip that resets to 1×; tap to focus with a ring; *Zoom in* / *Zoom out* actions for screen readers |
| F-05 | **Camera permission** | P0 | Asked once on first open. If refused: a card explaining why, with *Allow camera*, *Open settings* when blocked, and *Scan an image*. Phones without a camera get the card without the camera buttons |
| F-06 | **Scan from an image** | P0 | *Scan an image* opens the photo picker (no storage permission). *Share* and *Open with* from other apps work. All codes in the image are listed; "No code found" otherwise |
| F-07 | **Continuous mode** | P0 | A toggle on the Scan screen. Each new code: vibration, optional beep, saved to history, counted in a tray with the latest one's title. Repeats within the session are ignored. The tray opens the session's list |
| F-08 | **Edge Zoom** | P0 | SPEC.md D-35. A drag up or down along either side of the camera zooms in or out on a logarithmic dial, from wherever the zoom was; an elastic bulge follows the finger and a readout shows the zoom while dragging; light ticks every 10% of zoom, firmer ones at lens stops and the ends. Taps (focus), pinches and sideways swipes (Back) still work there. Off switch in Settings. Acceptance: the smoke test drags along the right edge and the zoom chip shows more than 1× |
| F-09 | **Hard codes** | P0 | SPEC.md D-37. 1920×1080 frames (1280×720 on phones that read them too slowly), alternating ways of reading, a closer second look at codes found but not read; for those still unread: focus on the code, *Hold steady*, and zoom in on small ones near the middle (up to 3×; off switch). Pictures: the other threshold, a closer look, then the picture enlarged. Acceptance: unit tests for the rules; the frame size shows in Settings → Performance |

### Content and actions

| ID | Requirement | Pri | Acceptance criteria |
|---|---|---|---|
| F-10 | **Content types** | P0 | Recognizes ([SPEC-04](SPEC-04-data.md)): link, Wi-Fi, contact (vCard, MECARD, BIZCARD), event, phone, SMS, email (mailto, MATMSG), place (geo), text; and one-time-password setup, SEPA (EPC) and Swiss payments, UPI, EMVCo/Pix, crypto, app-store link, passkey sign-in (FIDO), Wi-Fi Easy Connect (DPP), Matter, product code (EAN/UPC, ISBN, ISSN), GS1 data, boarding pass (BCBP), driver's licence (AAMVA), EU health certificate (HC1), binary data |
| F-11 | **Actions** | P0 | Open link · Join Wi-Fi (system dialog) · Copy password · Add contact · Add to calendar · Call · Send SMS · Send email · Show on map · Search the web · Open Food Facts · Open in app · Connect device (DPP) · Copy · Share. If no app can do it, a message says so |
| F-12 | **Link safety** | P0 | The host is shown first, the full link below. Warnings: not encrypted (http), numeric address, look-alike letters (IDN/punycode), text before `@`, link shortener, unusual port, very long link. `intent:`, `javascript:`, `file:`, `content:`, `data:` links are never opened |
| F-13 | **Known apps** | P1 | Links to WhatsApp, Telegram, Google Play, Maps, YouTube, Waze, Bit, PayBox and other well-known apps say which app they open |

### History

| ID | Requirement | Pri | Acceptance criteria |
|---|---|---|---|
| F-20 | **History** | P0 | Every scan saved (when on), newest first, grouped by day; search; tap for details; delete with *Undo*; *Clear history* with *Undo*; off switch in Settings. Rescanning the same code within a minute updates the existing entry |
| F-21 | **Stars and filters** | P0 | Star from the row or the details. Filter chips: Starred, Links, Wi-Fi, Contacts, Products, Payments, Text, Created |
| F-22 | **Details** | P0 | The code drawn again (when it can be created), the result screen's content and actions, where it was scanned (F-25), raw text, format, date, source; *Show full screen* |
| F-23 | **Export** | P0 | *Export as CSV* shares the shown entries as a CSV file, with each scan's latitude and longitude when it has a place |
| F-24 | **Scan places** | P0 | SPEC.md D-38. Asked once when the app opens: *Save where you scan?*, saying places stay on the phone; *Turn on* asks Android for location. Then each camera scan gets its place within about a minute (Android's stored reading, or one new one), never tracked between scans. Approximate location works too. Settings: switch, *Allow location* when it was taken away, *Delete saved places* with Undo. Acceptance: unit tests for the rules; the smoke test answers the question on a fresh install |
| F-25 | **History's map** | P0 | SPEC.md D-39. A list/map switch next to the search; search and filters apply. Markers by type, merging into numbered groups; a marker opens a card (tap for details, star); a group zooms in or lists its scans at one spot; *Show all places*. A scan's details show its place on a small map (*Open in maps*, *Remove place*; the map opens History's map there). Empty states: places off (*Turn on*), none yet, none matching. Acceptance: unit tests for grouping and framing; the smoke test opens the map |
| F-26 | **Back up to a file** | P0 | SPEC.md D-40. Settings → Backup → *Back up to a file* opens Android's file picker (Google Drive or anywhere) with `qr-scanner-backup.json`; the file is rewritten whenever the app goes to the background after a change (never with an empty history), and by *Back up now*. The row says when it last backed up, or what went wrong (*Choose the backup file again* when access was lost or the file moved). *Stop backing up* leaves the file. Acceptance: unit tests for the format and fingerprint; the smoke test saves a backup through the file picker and finds it on the emulator |
| F-27 | **Restore from a backup** | P0 | SPEC.md D-40. Opens a backup (or history) file, shows when it was made and how many scans (with places) it holds, and adds the scans not already here: a scan made at the same moment with the same code is the same scan, which takes the backup's star and place. *Also restore its settings* (on when the history is empty). A message says how many were added. Acceptance: unit tests for merging; the smoke test clears the history, restores the file (given places) and sees them on History's map |
| F-28 | **Back up with Android** | P1 | SPEC.md D-41. A switch (off by default): Android's own backup gets the history and settings, only end-to-end encrypted or in a transfer to a new phone; after Android restores QR Scanner, the next open adds them and says how many scans came back. Acceptance: the smoke test backs up to the emulator's local transport (encrypted), installs again and finds the history |

### Create

| ID | Requirement | Pri | Acceptance criteria |
|---|---|---|---|
| F-30 | **QR templates** | P0 | Text, Link, Wi-Fi, Contact, Email, Phone, SMS, Place, Event; a live preview while typing |
| F-31 | **Barcodes** | P0 | Every format the scanner reads back (D-32), in three groups. **2D:** Data Matrix, Aztec, PDF417, Micro QR, rMQR, MicroPDF417, MaxiCode. **Retail:** EAN-13, EAN-8, UPC-A, UPC-E, ISBN, GS1 DataBar, DataBar Limited, DataBar Expanded. **Industrial:** Code 128, GS1-128, ITF, ITF-14, Code 39, Code 39 Full ASCII, Code 93, Codabar, Telepen, Code 32, PZN. Input rules and check digits explained ([SPEC-04 §4](SPEC-04-data.md#4-what-qr-scanner-writes)); each tile's icon is shaped like its code. Acceptance: CI reads a sample of every kind back with zxing-cpp |
| F-32 | **Self-check** | P0 | Every preview is decoded by the scanner; the screen says *Scans correctly* or explains the problem |
| F-33 | **Output** | P0 | *Share* (PNG), *Save to gallery*, *Show full screen* (full brightness), *Copy text*. Created codes are kept in history, marked Created |
| F-34 | **Share to create** | P0 | Sharing text or a link to QR Scanner opens the matching template, filled in |
| F-35 | **Fill in from the phone** | P0 | Contact: *Choose a contact* (Android's picker; contacts access asked on first use fills every field, else only the name). Phone and SMS: a contacts button picks a number without any permission. Email: chips complete the address (*@gmail.com*…). Wi-Fi: *Use the current network* fills the name, security and hidden flag (location asked on first use; the password is typed). Acceptance: the smoke test fills in the emulator's network |
| F-36 | **Place picker** | P0 | Create → Place → *Choose on the map*: an OpenStreetMap map that moves under a pin, pinch and double-tap zoom, *+*/*−*, search (Android's geocoder, when present), *My location*; *Use this place* fills the coordinates and, unless one was typed, the place's name. Works on the dark theme. Acceptance: the smoke test picks a place that scans correctly |

### System

| ID | Requirement | Pri | Acceptance criteria |
|---|---|---|---|
| F-40 | **Launcher shortcuts** | P0 | *Scan an image*, *Create a code*, *History* |
| F-41 | **Quick Settings tile** | P0 | *Scan code* opens the scanner; Settings offers *Add to Quick Settings* on Android 13+ |
| F-42 | **Settings** | P0 | Colors (theme, pure black, wallpaper colors, accent), interface (animations, language on Android 13+), scanning (vibrate, beep, continuous), history (save, clear), performance, about |
| F-43 | **Crash catcher** | P0 | After a crash, the next launch offers *Copy details* / *Report on GitHub* / *Close*. Nothing is sent automatically |
| F-44 | **Timings** | P0 | Settings → Performance: camera start, frame decode time, time to find a code; the last map's time to show and to be complete, its tiles, and the session's reloads (D-42) |
| F-45 | **Updates** | P0 | Once a day (switchable), GitHub's releases are checked; a newer build is announced once, marked with a dot on the settings buttons and offered in Settings. *Update* opens its APK in the browser; the app never downloads or installs apps itself |

## 7. Non-functional requirements

| ID | Requirement | Target |
|---|---|---|
| N-01 | Speed | Camera preview within 1 s of opening on a mid-range phone; at least 10 decoded frames per second; feedback within 100 ms of a decode |
| N-02 | Privacy | Nothing scanned or created leaves the phone unless the user shares it or backs it up (to a file they choose, or Android's end-to-end encrypted backup). At start `CAMERA` is the only permission asked for; location is offered once for scan places (D-38), and contacts and location otherwise only when their picker is tapped; places stay on the phone; `INTERNET` only for update checks and map tiles (D-28); no analytics. CI checks the APK's permissions against the list |
| N-03 | Size | APK at most 20 MB (3 ABIs: arm64-v8a, armeabi-v7a, x86_64); about 18 MB since the maps' MapLibre library (D-42), 7.4 MB before |
| N-04 | Inclusive | DESIGN-PHILOSOPHY §13: light/dark/pure black, RTL (Hebrew), 200% text, screen readers, reduced motion |
| N-05 | Reliability | Every build opens on an emulator before it's published; parsers and generators covered by unit tests |
| N-06 | Offline | Everything works without a network, except the map's pictures, place search and update checks, which say so |

## 8. Backlog

| ID | Idea | Value | Cost |
|---|---|---|---|
| B-01 | Product names from Open Food Facts (opt-in) | Shows what a barcode is | Would send scanned codes to a server, which the internet promise (D-28) rules out; needs an owner decision |
| B-02 | Matter manual pairing code (11 digits) decoded from `MT:` | Helps when a smart-home app can't scan | Base38 + Verhoeff; small |
| ~~B-03~~ | ~~Auto-zoom for small, distant codes~~ Done in v0.4 (F-09) | Faster on tiny codes | Medium |
| B-04 | Pick one of several codes in view (tap its outline) | Shelves, labels with many codes | Medium |
| B-05 | ~~History import (CSV) and settings export~~ Done another way in round 4: backups (F-26 to F-28) | Moving phones | — |
| B-06 | Home-screen widget (Scan, last result) | One tap from home | Medium (Glance) |
| B-07 | Custom Tabs for links | Feels quicker than switching to the browser | Small dependency |
| B-08 | Wi-Fi Easy Connect configurator (share your Wi-Fi to a device) | Smart devices | Medium |
| B-09 | Styled codes (colors, rounded modules, a logo) | Nicer printed codes | Medium; must keep the self-check |
| B-10 | Batch create (CSV → many codes) | Labels | Medium |
| B-11 | Open links right away (setting, off by default, with a warning) | Speed for trusted environments | Small |
| B-12 | Scan an on-screen code without a screenshot | Codes in other apps | Needs MediaProjection or Assist; medium |

## 9. Assumptions

- Users install from GitHub Releases or Obtainium; Play Store is not planned.
- Phones run Android 11 or newer and most have a rear camera; tablets and Chromebooks may not.
- Hebrew users expect RTL layouts with Latin content (links, SSIDs, codes) kept left-to-right.
