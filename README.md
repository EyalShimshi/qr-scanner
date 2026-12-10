# QR Scanner

A free, open-source Android app that scans every kind of QR code and barcode, keeps a private history, and creates codes on the spot. No ads, no tracking, no internet access.

## Features

- **Scans everything:** QR, Micro QR, rMQR, Data Matrix, Aztec, PDF417, MaxiCode, EAN-13/8, UPC-A/E, Code 128/39/93, ITF, Codabar, DataBar and more, with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp). Tap to focus, pinch to zoom, flashlight, continuous scanning.
- **Understands what it scans,** and offers the right action without opening anything by itself. The result opens full screen, with a firm vibration, and the camera turns off until you go back:
  - Wi-Fi networks (join in one tap), contacts, calendar events, phone numbers, SMS, email, places;
  - links, with warnings about risky ones (look-alike letters, hidden addresses, shorteners, unencrypted pages) and no way to open dangerous link types;
  - authenticator setups, passkey sign-ins, Wi-Fi Easy Connect and Matter devices;
  - payments (Pix, SEPA, Swiss QR bill, UPI, crypto), boarding passes, driver's licenses, products, books and GS1 data.
- **Scans images:** from the gallery, or share a screenshot to QR Scanner.
- **History** that stays on the phone: search, filters, stars, export as CSV. It can be turned off.
- **Creates codes:** QR codes for text, links, Wi-Fi, contacts, email, phone, SMS, places and events, and EAN, UPC, Code 128/39/93, ITF, Codabar, Data Matrix, Aztec and PDF417. Every code is scanned back to check it. Share, save, or show it full screen.
- **Quick to reach:** opens on the camera; launcher shortcuts, a Quick Settings tile, and *Share → Create QR code* from any app.
- English and Hebrew, light and dark themes, Material You colors. Android 11 or newer.

## Install

1. Open [www.shimshii.com/qr-scanner](https://www.shimshii.com/qr-scanner/) on your phone and tap *Download for Android* (or get `qr-scanner-<number>.apk` from the [releases](https://github.com/EyalShimshi/qr-scanner/releases)).
2. Allow installing from your browser when Android asks, and tap *Install anyway* if Play Protect warns about an unknown app.

**Updates:** with [Obtainium](https://github.com/ImranR98/Obtainium), add `https://github.com/EyalShimshi/qr-scanner` and turn on *Include prereleases*.

**From a computer** (needs Android's platform tools): `adb install -r qr-scanner-<number>.apk`.

## Privacy

QR Scanner has no internet permission, so it can't send anything anywhere; the camera is the only permission it asks for. Camera frames are analyzed in memory and dropped, and the camera is off while a result is shown. The history stays in the app's private storage and is left out of backups; it leaves the phone only when you share or export it. Links and product searches open in your browser only when you tap them.

## Building

Builds run on GitHub Actions: every push to `main` is compiled, unit-tested, opened on an emulator, and published as a pre-release. See [MAINTAINING.md](MAINTAINING.md). The design and the decisions behind it are in [SPEC.md](SPEC.md).

## License

[GPL-3.0-or-later](LICENSE). Third-party components are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

QR Code is a registered trademark of DENSO WAVE INCORPORATED.
