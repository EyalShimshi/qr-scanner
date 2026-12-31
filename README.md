# QR Scanner

A free, open-source Android app that scans every kind of QR code and barcode, keeps a private history, and creates codes on the spot. No ads, no tracking, and what you scan never leaves your phone.

## Features

- **Scans everything:** QR, Micro QR, rMQR, Data Matrix, Aztec, PDF417, MaxiCode, EAN-13/8, UPC-A/E, Code 128/39/93, ITF, Codabar, DataBar and more, with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp). Tap to focus, pinch to zoom, flashlight, continuous scanning, and **Edge Zoom**: slide a finger up or down along either side of the camera. Blurry, worn, dot-style and small codes get extra ways of reading, focus and an automatic zoom.
- **Understands what it scans,** and offers the right action without opening anything by itself. The result opens full screen, with a firm vibration, and the camera turns off until you go back:
  - Wi-Fi networks (join in one tap), contacts, calendar events, phone numbers, SMS, email, places;
  - links, with warnings about risky ones (look-alike letters, hidden addresses, shorteners, unencrypted pages) and no way to open dangerous link types;
  - authenticator setups, passkey sign-ins, Wi-Fi Easy Connect and Matter devices;
  - payments (Pix, SEPA, Swiss QR bill, UPI, crypto), boarding passes, driver's licenses, products, books and GS1 data.
- **Scans images:** from the gallery, or share a screenshot to QR Scanner.
- **History** that stays on the phone: search, filters, stars, export as CSV. It can be turned off.
- **Your scans on a map:** if you allow it, each camera scan keeps where it happened, and History switches between a list and a full-screen map (MapLibre, with its own light, dark or system theme). Your location is read for a moment after a scan, never tracked, and places stay on the phone.
- **Backups:** keep a backup file wherever you choose, such as Google Drive; QR Scanner updates it whenever something changed, and *Restore from a backup* adds its scans on any phone. Or turn on *Back up with Android* for Android's own end-to-end encrypted backup.
- **Creates codes:** QR codes for text, links, Wi-Fi, contacts, email, phone, SMS, places and events, and 26 other kinds: Data Matrix, Aztec, PDF417, Micro QR, rMQR, MicroPDF417, MaxiCode; EAN-13/8, UPC-A/E, ISBN, GS1 DataBar (Omnidirectional, Limited, Expanded); Code 128, GS1-128, ITF, ITF-14, Code 39 (and Full ASCII), Code 93, Codabar, Telepen, Code 32 and PZN. Each kind has an icon shaped like it. Every code is scanned back to check it. Share, save, or show it full screen.
- **Fills codes in from the phone:** choose a contact or a phone number, use the Wi-Fi network you're on, pick a place on a map (OpenFreeMap's vector maps, with search and *My location*), and finish email addresses with one tap (@gmail.com, @walla.co.il…).
- **Quick to reach:** opens on the camera; launcher shortcuts, a Quick Settings tile, and *Share → Create QR code* from any app.
- English and Hebrew, light and dark themes, Material You colors. Android 11 or newer.

## Install

1. Open [www.shimshii.com/qr-scanner](https://www.shimshii.com/qr-scanner/) on your phone and tap *Download for Android* (or get `qr-scanner-<number>.apk` from the [releases](https://github.com/EyalShimshi/qr-scanner/releases)).
2. Allow installing from your browser when Android asks, and tap *Install anyway* if Play Protect warns about an unknown app.

**Updates:** QR Scanner checks for a new version once a day and offers it; *Update* opens the new APK in your browser, and Android installs it over the app, keeping your history. Or use [Obtainium](https://github.com/ImranR98/Obtainium): add `https://github.com/EyalShimshi/qr-scanner` and turn on *Include prereleases*.

**From a computer** (needs Android's platform tools): `adb install -r qr-scanner-<number>.apk`.

## Privacy

What you scan, create and keep in history never leaves the phone, unless you share, export or back it up. Camera frames are analyzed in memory and dropped, and the camera is off while a result is shown. The history stays in the app's private storage. It's backed up only if you ask: to the file you choose (not encrypted, like a CSV export), or with *Back up with Android*, into Android's backup only when that's end-to-end encrypted (it needs a screen lock). Links and product searches open in your browser only when you tap them.

**Permissions.** At start, QR Scanner asks only for the camera. Location is offered once, for saving where you scan; otherwise permissions are asked for only when you tap the button that needs them:

| Permission | Asked when | Why |
|---|---|---|
| Camera | You open the app | Scanning |
| Contacts | Create → Contact → *Choose a contact* | Without it, Android gives an app only a contact's name. QR Scanner reads only the contact you choose. Choosing a number for Phone or SMS needs no permission. |
| Location | *Save where you scan?* (asked once), Create → Wi-Fi → *Use the current network*, or *My location* on the map | Scan places: your location is read for a moment after each camera scan and kept with that scan in the history, on the phone. Android shows the name of the Wi-Fi network you're on only to apps allowed location; the map jumps to where you are. |

Vibration, internet access, network state (the maps check for a connection) and Wi-Fi state are granted at install, without asking. QR Scanner never asks to install apps.

**Network.** QR Scanner goes online only for:

- **Update checks:** once a day it downloads the list of QR Scanner's releases from GitHub (`api.github.com`). Turn it off in *Settings → About → Check for updates*.
- **Maps:** while a map is open (choosing a place, History's map, a scan's place in its details), map tiles, fonts and icons come from OpenFreeMap (`tiles.openfreemap.org`, OpenStreetMap data) and are cached on the phone. OpenFreeMap sees which areas are shown, not your scans.
- **Backups** are written to the file you chose through Android's file picker; if it's on Google Drive, the Drive app uploads it. QR Scanner itself sends nothing.
- **Place search** on the map uses Android's own place search (Google's, on most phones), which receives what you type.

## Building

Builds run on GitHub Actions: every push to `main` is compiled, unit-tested, opened on an emulator, and published as a pre-release. See [MAINTAINING.md](MAINTAINING.md). The design and the decisions behind it are in [SPEC.md](SPEC.md).

## License

[GPL-3.0-or-later](LICENSE). Third-party components are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

QR Code is a registered trademark of DENSO WAVE INCORPORATED.
