## Round 1 (v0.1): the first version

**What's new**
- **Scan** every common code with the camera: QR, Micro QR, rMQR, Data Matrix, Aztec, PDF417, EAN/UPC, Code 128/39/93, ITF, Codabar, DataBar and more. Tap to focus, pinch to zoom, flashlight, and continuous mode for scanning many codes in a row.
- **The result card** knows Wi-Fi networks (join in one tap), contacts, events, phone numbers, SMS, email, places, links (with warnings about risky links), authenticator setups, payments (Pix, SEPA, Swiss QR bill, UPI, crypto), boarding passes, products and books. Nothing opens by itself.
- **Scan an image** from the gallery, or share a screenshot to QR Scanner.
- **History** on the phone only: search, filters, stars, export as CSV. It can be turned off.
- **Create** QR codes (text, link, Wi-Fi, contact, email, phone, SMS, place, event) and barcodes; each code is checked by scanning it back. Share text from any app to make a QR code of it.
- Launcher shortcuts, a Quick Settings tile, English and Hebrew, light and dark themes. No internet permission, no ads.

**To test**
1. Install the APK, open QR Scanner and allow the camera.
2. Scan a Wi-Fi QR code (for example from your router's sticker or another phone's *Share Wi-Fi*): the card shows the network; *Join network* opens Android's dialog.
3. Scan a product barcode: the card shows the number, with *Search the web*.
4. Open *History*: both scans are there. Star one, then try the *Starred* filter.
5. Open *Create → Wi-Fi*, fill it in: under the code it says *Scans correctly*. Scan it with another phone.
6. Long-press the app icon: try *Scan image*. Pick a screenshot of a QR code.

**Heads-up**
- Android asks to allow installs from your browser, and Play Protect may warn about an unknown app: tap *Install anyway*.
- CI tested this build on an emulator (creating a code, scanning an image, every shortcut); the real camera, joining Wi-Fi and the Hebrew layout are tested on your phone for the first time.
