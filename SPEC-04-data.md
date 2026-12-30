# SPEC-04 — Content formats (the app's data)

A scanner's "data" is the set of formats it understands. This file is the reference for the parsers (`content/`) and generators (`create/`). Every rule here has a unit test.

## 1. Sources

| Format | Source |
|---|---|
| Wi-Fi `WIFI:`, MECARD, BIZCARD, MATMSG, SMSTO | [ZXing wiki: Barcode Contents](https://github.com/zxing/zxing/wiki/Barcode-Contents); WPA3 Specification v4.0 §8.1; AOSP `WifiUriParser` |
| vCard | RFC 6350 (4.0), RFC 2426 (3.0), vCard 2.1 |
| iCalendar `VEVENT` | RFC 5545 |
| `geo:` `tel:` `sms:` `mailto:` | RFC 5870, RFC 3966, RFC 5724, RFC 6068 |
| `otpauth://` | [Google Authenticator Key URI Format](https://github.com/google/google-authenticator/wiki/Key-Uri-Format) |
| EPC (SEPA) | EPC069-12 v3.1 (2024) |
| Swiss QR-bill | SIX Implementation Guidelines v2.3 |
| Crypto | BIP 321 (replaces BIP 21), EIP-681, BOLT 11 |
| UPI | NPCI linking spec (2017 draft) |
| EMVCo merchant-presented / Pix | Banco Central do Brasil, *Manual de Padrões para Iniciação do Pix* |
| FIDO hybrid | CTAP 2.2 §11.5.1 |
| Matter | Matter onboarding payload (Base38), project-chip source |
| Wi-Fi Easy Connect | Wi-Fi Easy Connect Specification v3.0 §5.2.1 |
| Boarding pass | IATA BCBP Implementation Guide v7 (offsets cross-checked with open-source parsers) |
| Driver's licence | AAMVA DL/ID Card Design Standard (2026) |
| GS1 | GS1 General Specifications; GS1 Digital Link |
| ISBN / ISSN | ISBN Users' Manual; ISSN barcode guidance |

## 2. Detection order

Input: the decoded text (zxing-cpp's HRI text), the format, the content type, the raw bytes. The text is trimmed of surrounding whitespace. The first rule that parses wins; a rule that fails to parse falls through.

| # | Rule | Result |
|---|---|---|
| 1 | Content type BINARY and the text isn't valid text | `Binary` (hex) |
| 2 | Starts with `WIFI:` (any case) | `Wifi` |
| 3 | `BEGIN:VCARD`, `MECARD:`, `BIZCARD:` | `Contact` |
| 4 | `BEGIN:VEVENT` or `BEGIN:VCALENDAR` containing a VEVENT | `Event` |
| 5 | `MATMSG:`, `mailto:` | `Email` |
| 6 | `SMSTO:`, `SMS:`, `MMSTO:`, `sms:`, `smsto:` | `Sms` |
| 7 | `tel:` | `Phone` |
| 8 | `geo:` | `Geo` |
| 9 | `otpauth://` / `otpauth-migration://` | `Otp` |
| 10 | First line `BCD` | `Payment.Sepa` |
| 11 | First line `SPC` | `Payment.Swiss` |
| 12 | `upi://` | `Payment.Upi` |
| 13 | Starts `000201` and is valid TLV | `Payment.Emv` (Pix when its template GUI is `br.gov.bcb.pix`) |
| 14 | `bitcoin:`, `ethereum:`, `lightning:`, `litecoin:`, `bitcoincash:`, `dogecoin:`, `monero:` | `Crypto` |
| 15 | `FIDO:/` + digits | `Passkey` |
| 16 | `DPP:` with a `K:` field | `WifiEasyConnect` |
| 17 | `MT:` + Base38 | `Matter` |
| 18 | `HC1:` | `HealthCertificate` |
| 19 | `M` + leg digit, ≥ 60 characters, valid fixed fields | `BoardingPass` |
| 20 | `@` + LF + RS + CR + `ANSI ` | `DriverLicense` |
| 21 | Content type GS1, or HRI `(nn)…` / FNC1 (GS) data with known AIs | `Gs1` |
| 22 | EAN-13/EAN-8/UPC-A/UPC-E format with digits | `Product` (ISBN for 978/979, ISSN for 977) |
| 23 | `market://details?id=` | `AppLink` |
| 24 | `http://` or `https://`, or `www.` + a dot-name | `Url` (with safety, §3) |
| 25 | Another URI scheme (`[a-z][a-z0-9+.-]*:`) | `OtherUri` (blocked schemes get no Open action) |
| 26 | Anything else | `Text` |

## 3. Reading rules

### Wi-Fi
- Fields in any order, separated by unescaped `;`, ending `;;`: `T` (WPA, WPA2, WPA3, SAE, WEP, nopass, empty), `S` (required), `P`, `H` (`true`), `R`, and enterprise `E`/`A`/`I`/`PH2`.
- Escapes `\\ \; \, \: \"`. Surrounding double quotes are removed. Hex-looking values are never hex-decoded.
- Security: `WPA*` → WPA/WPA2; `SAE` or `WPA3` → WPA3; `WEP`; `nopass`/empty → open (open if no password is given at all). Enterprise (`E` present) is shown but not joined automatically.

### Contacts
- **MECARD:** `N` (`Last,First`), `TEL`, `EMAIL`, `ADR`, `URL`, `NOTE`, `BDAY`, `ORG`, `NICKNAME`; same escaping as Wi-Fi.
- **BIZCARD:** `N` first, `X` last, `T` title, `C` company, `A` address, `B`/`M`/`F` phones, `E` email.
- **vCard 2.1–4.0:** unfold (CRLF + space/tab); drop `group.` prefixes; split at the first `:` outside quotes; parameters are `;`-separated (a bare parameter is a TYPE); decode `ENCODING=QUOTED-PRINTABLE`; unescape `\\ \; \, \n`. Properties: `FN`, `N` (family;given;additional;prefix;suffix), `TEL` (and 4.0 `tel:` URIs), `EMAIL`, `ORG`, `TITLE`, `ADR` (7 parts), `URL`, `NOTE`, `BDAY`. `END` is optional.

### Events
- Unfolded lines inside the first `VEVENT`: `SUMMARY`, `DTSTART`, `DTEND`, `DURATION` (when no DTEND), `LOCATION`, `DESCRIPTION`.
- Times: `yyyyMMdd'T'HHmmss` floating (phone's zone), `…Z` (UTC), `TZID=` (that zone, through `java.time`), `yyyyMMdd` or `VALUE=DATE` (all-day; DTEND is exclusive; no end = one day).

### Messages and places
- `mailto:` recipients (comma-separated) and `subject`, `body`, `cc`, `bcc` query fields; percent-decoding keeps `+` literal. `MATMSG:TO:;SUB:;BODY:;;`.
- `SMSTO:number:message` (split at the first `:` after the number); `sms:number?body=…` (also `;?body=` and `&body=`).
- `tel:` number (visual separators kept, `;ext=` shown).
- `geo:lat,lon[,alt][;params][?q=…]`; latitude −90…90, longitude −180…180; `q=lat,lon(Label)` gives a label; `geo:0,0?q=address` is a search.

### Money
- **EPC:** lines `BCD`, version `001`/`002`, charset, `SCT`/`INST`, BIC, name, IBAN, `EUR` amount, purpose, structured reference, remittance text, information. Shown: name, IBAN (grouped by 4), amount, reference/text.
- **Swiss QR-bill:** `SPC`, `0200`, `1`, IBAN (line 4), creditor name (line 6), amount (line 19), currency (line 20), reference (line 29), message (line 30).
- **UPI:** `pa` (required), `pn`, `am`, `cu`, `tn`.
- **EMVCo:** TLV `ID(2) LEN(2) VALUE` from `000201`; 59 name, 60 city, 54 amount, 53 currency (ISO 4217 numeric → code for common ones), 58 country; a template (26–51) with GUI `br.gov.bcb.pix` makes it Pix (key in sub-field 01); tag 63 CRC-16/CCITT-FALSE is checked and a mismatch is shown as a warning.
- **Crypto:** scheme, address (before `?`/`@`), `amount` (BIP 321) or `value` (EIP-681, wei), `label`, `message`; Lightning invoices are shown shortened.

### Other codes
- **otpauth:** type (totp/hotp), label `Issuer:account` (percent-decoded), `issuer`, `digits`, `period`, `algorithm`. The secret is never displayed and is copied as sensitive.
- **FIDO:** "Sign in with a passkey" card with a warning to approve only a sign-in you started; *Continue* sends `ACTION_VIEW` with the URI (Google Play services handles it); if nothing handles it, the card says to use the phone's camera app. Saved to history like any scan; the long digit string is shown shortened.
- **DPP:** fields `C`, `M`, `I`, `V`, `H`, `B`, `K`; shown: identifier `I` or "a device".
- **Matter:** `MT:` + Base38; shown as "Matter smart-home device" with *Copy setup code* (manual pairing code: B-02).
- **HC1:** detected only: "EU Digital COVID Certificate".
- **Boarding pass:** `M`, legs, name (20), `E`, PNR (7), from (3), to (3), carrier (3), flight (5), Julian day (3), compartment (1), seat (4), sequence (5), status (1), size (2 hex). First leg shown; date = the Julian day in the nearest year.
- **Driver's licence:** after the AAMVA header, `DAQ` number, `DCS` family name, `DAC` first name, `DAD` middle, `DBB` birth date, `DBA` expiry, `DAJ` state; dates MMDDCCYY (US) or CCYYMMDD (Canada, by IIN 636xxx ranges or a valid year in the first 4 digits).
- **GS1:** HRI `(AI)value…` or raw data with GS separators (and an optional `]C1`, `]d2`, `]Q3`, `]e0` prefix); fixed lengths for AIs 00 (18), 01/02 (14), 11–17 (6), 20 (2), 31nn–36nn (6), 41n (13). Shown with names: SSCC, GTIN, batch/lot, production date, best before, expiry, serial number, net weight, count, price.
- **Product codes:** GS1 check digit (weights 3,1 from the right); ISBN-13 (978/979; ISBN-10 shown for 978), ISSN (977: digits 4–10 + mod-11 check), UPC-E expanded to UPC-A for searches.

### Link safety (`UrlSafety`)
Warnings, each with one plain sentence:

| Warning | When |
|---|---|
| Not encrypted | `http://` |
| Numeric address | IPv4, `[IPv6]`, all-numeric or `0x` host, or a numeric last label |
| Look-alike letters | Non-ASCII host or an `xn--` label (both forms shown) |
| Hidden real address | `user@host` (the real host is shown) |
| Shortened link | Host (minus `www.`, subdomains included) in the shortener list: bit.ly, bitly.com, bit.do, buff.ly, cutt.ly, goo.gl, is.gd, lnkd.in, ow.ly, qrco.de, rb.gy, rebrand.ly, s.id, shorturl.at, t.co, t.ly, tiny.cc, tinyurl.com, tr.ee, u.to, v.gd, x.co |
| Unusual port | A port other than 80/443 |
| Very long link | More than 300 characters |
| Hidden characters | Bidi or zero-width characters (removed before display) |

**Never opened:** `javascript:`, `intent:`, `android-app:`, `file:`, `content:`, `data:`, `about:`, `chrome:`, `vbscript:`.

**Known apps:** WhatsApp (`wa.me`, `api.whatsapp.com`), Telegram (`t.me`, `telegram.me`), Google Play (`play.google.com/store/apps`), Google Maps (`maps.google.com`, `maps.app.goo.gl`, `goo.gl/maps`, `google.com/maps`), YouTube (`youtube.com`, `youtu.be`), Waze (`waze.com`), Bit (`bitpay.co.il`), PayBox (`payboxapp.com`), Instagram, Facebook, X, LinkedIn, TikTok, Spotify, Zoom. GS1 Digital Links (`id.gs1.org`) stay plain links: they open product pages in the browser.

## 4. What QR Scanner writes

| Template | Payload |
|---|---|
| Text | As typed |
| Link | As typed; `https://` added when there's no scheme |
| Wi-Fi | `WIFI:T:WPA;S:<ssid>;P:<pw>;;` (`T:SAE` for WPA3, `T:WEP`, `T:nopass` without `P`), `H:true;` when hidden; escape `\ ; , : "` |
| Contact | vCard 3.0, CRLF: `BEGIN:VCARD`, `VERSION:3.0`, `N:<last>;<first>;;;`, `FN:`, `ORG:`, `TITLE:`, `TEL;TYPE=CELL:`, `EMAIL:`, `ADR;TYPE=WORK:;;<address>;;;;`, `URL:`, `NOTE:`, `END:VCARD`; escape `\ ; ,` and newlines |
| Email | `mailto:<to>?subject=…&body=…` (RFC 3986 percent-encoding) |
| Phone | `tel:<number>` (spaces removed) |
| SMS | `SMSTO:<number>:<message>` |
| Place | `geo:<lat>,<lon>` (+ `?q=<lat>,<lon>(<label>)`) |
| Event | `BEGIN:VEVENT`, `SUMMARY:`, `DTSTART:` (UTC `…Z`, or `;VALUE=DATE:` all-day), `DTEND:`, `LOCATION:`, `DESCRIPTION:`, `END:VEVENT`; TEXT escapes |

| Barcode | Input rule | The code's text |
|---|---|---|
| EAN-13 / EAN-8 / UPC-A | 12/7/11 digits (check digit added) or 13/8/12 (check digit verified, with the right one shown) | The digits |
| UPC-E | 7 or 8 digits, starting with 0 or 1 | The digits |
| ISBN | An ISBN-13 (978/979; 12 digits get the check digit) or an ISBN-10 (its check character verified); dashes and spaces ignored | The book's EAN-13 |
| GS1 DataBar / DataBar Limited | A GTIN: 13 digits (check digit added) or 14, `(01)` in front optional; Limited takes GTINs starting with 0 or 1 | `(01)` and 14 digits |
| DataBar Expanded / GS1-128 | GS1 data as `(AI)value…`, spaces ignored: known AI lengths, values in GS1's 82-character set, fixed lengths and the (00)/(01)/(02) check digits verified. GS1-128 holds ≤ 48 data characters, DataBar Expanded ≤ 74 (its encoder also checks each AI against the GS1 Barcode Syntax Dictionary) | The bracketed form, as zxing-cpp prints it |
| Code 128 | Printable ASCII, ≤ 80 characters (valid GS1 data in brackets is written as GS1-128) | As typed |
| ITF | Digits, even count, ≤ 80 | As typed |
| ITF-14 | A GTIN: 13 digits (check digit added) or 14; drawn with bearer bars | 14 digits |
| Code 39 / Code 93 | `A–Z 0–9 - . $ / + %` and space (typed letters are capitalized), ≤ 80 | As typed |
| Code 39 Full ASCII | Printable ASCII; lowercase letters and symbols other than `-` `.` and space take two of the symbol's 80 characters | As typed |
| Codabar | Digits and `- $ : / . +`, optional `A–D` start/stop letters | As typed |
| Telepen | Printable ASCII, ≤ 69 characters | As typed |
| Code 32 | 8 digits (check digit added) or 9, `A` in front optional | `A` and 9 digits |
| PZN | 7 digits (check digit added) or 8, `PZN` or `-` in front optional; numbers whose check digit would be 10 don't exist | `-` and 8 digits |
| Data Matrix / Aztec / PDF417 / rMQR / MicroPDF417 | Any text (non-ASCII as UTF-8 behind an ECI; MicroPDF417 uses ECI 3 for Latin-1) | As typed |
| Micro QR | Printable ASCII: no ECI, so readers guess the character set of anything else. ≤ 35 digits, 21 capitals and digits, or 15 characters | As typed |
| MaxiCode | Latin-1 (ISO 8859-1) text, mode 4: ≤ 93 codewords (138 digits, 93 capitals, fewer for mixed text) | As typed |

## 5. The history file

`files/history.json`, written atomically:

```json
{
  "version": 1,
  "scans": [
    {
      "id": 1765361234567,
      "text": "WIFI:T:WPA;S:HomeNet;P:secret;;",
      "format": "QR_CODE",
      "time": 1765361234567,
      "source": "CAMERA",
      "starred": false,
      "bytesHex": null,
      "place": { "latitude": 32.0779, "longitude": 34.774, "accuracy": 15.0 }
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `id` | Unique, from the time in ms (bumped by 1 on collisions) |
| `text` | The decoded text (HRI) |
| `format` | `BarcodeFormat` name (stable; unknown names read as `OTHER`) |
| `time` | When it was scanned (or last re-scanned), epoch ms |
| `source` | `CAMERA`, `IMAGE` or `CREATED` |
| `starred` | Starred by the user |
| `bytesHex` | Raw bytes for binary content, else null |
| `place` | Where a camera scan happened (D-38), else absent: `latitude` and `longitude` in degrees (WGS 84), `accuracy` in meters (68% radius, as Android reports it) or null. A place outside ±90/±180 is dropped on reading, and readings like that are never saved. A rescan merged into an entry keeps its place |

- Unknown fields are ignored and missing ones get defaults, so later versions can add fields. A `version` above 1 is still read; a file that can't be parsed is renamed `history.broken-<time>.json`, never deleted.
- The parsed meaning is **not** stored (D-18).
- CSV export: `time (ISO 8601 local), format, type, title, text, latitude, longitude` (the last two empty without a place), RFC 4180 quoting, UTF-8 with a BOM (so spreadsheet apps read Hebrew).

## 6. Backups

A backup file (SPEC.md D-40), and the copy in Android's backup (D-41, gzipped), is one JSON object:

```json
{
  "kind": "qr-scanner-backup",
  "version": 1,
  "createdAt": 1767100000000,
  "appVersion": "0.4.16",
  "settings": { "themeMode": "DARK", "dynamicColor": false, "accentColor": -16749984, "scanPlaces": true },
  "scans": [ { "id": 1765361234567, "text": "…", "format": "QR_CODE", "time": 1765361234567, "source": "CAMERA", "starred": true, "place": { "latitude": 32.0779, "longitude": 34.774, "accuracy": 15.0 } } ]
}
```

| Field | Meaning |
|---|---|
| `kind` | Always `qr-scanner-backup`; a file without it is read only if it's a history file (`scans`, no `kind`) |
| `version` | 1; later versions only add fields |
| `createdAt`, `appVersion` | When and by which build it was written |
| `settings` | The choices that make sense on another phone: `themeMode`, `pureBlack`, `dynamicColor`, `accentColor`, `animations`, `vibrate`, `beep`, `continuous`, `edgeZoom`, `autoZoom`, `saveHistory`, `scanPlaces`, `placesAsked`, `updateChecks`. Not: camera frames (the phone's speed), the camera and map state, the backup's own state. Missing ones are left alone when restoring |
| `scans` | The history, as in §5 |

- **Reading:** the first JSON object in the file is read and anything after it ignored (a storage app that rewrites without cutting off the old end); a place outside the world is dropped; anything else is "not a QR Scanner backup".
- **Restoring** adds the scans the history doesn't have: a scan with the same `time`, `text`, `format` and `source` is the same scan, which gains the backup's star and, if it has none, its place. New scans keep their `id` unless it's taken. At most 10,000 stay (the oldest unstarred go first). Restored settings turn *Save where you scan* back to asking when the phone hasn't allowed location.
- **Changed or not:** a SHA-256 fingerprint of the backup without `createdAt` and `appVersion`; the file is rewritten only when it differs from the last one written, and automatically only while the history has scans (*Back up now* writes an empty one too).

## 7. Governance

- **Adding a format:** a row in §2 (with its position), the rules in §3, a parser returning `null` on failure, a `ParsedContent` type, actions in `ContentActions`, strings in both languages, and unit tests with a real-world sample.
- **Changing a stored field:** only additive; raise `version` if old readers would misread it.
- **Samples in tests** are synthetic or from the specs; never real personal data.

## 7. Legal

- Formats are public specifications; no format requires a license to read. "QR Code" is a registered trademark of DENSO WAVE INCORPORATED (notice in About and README).
- Health certificates and driver's licences contain personal data: they stay in local history like any scan; nothing is sent.
