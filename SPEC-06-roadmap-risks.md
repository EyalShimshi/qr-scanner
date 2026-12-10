# SPEC-06 — Roadmap and risks

## 1. Milestones

| Version | Content | Status |
|---|---|---|
| v0.1 | Pipeline; scanning (camera and images), result card with actions for every type in SPEC-04, link safety, continuous mode, history with stars, filters, search and CSV export, creating QR templates and barcodes with the self-check, shortcuts and tile, settings, English + Hebrew | Done (build 5) |
| **v0.2** | Owner feedback: results full screen with the camera off (D-25), a stronger found-code vibration (D-26); the page on www.shimshii.com (D-27) | This round |
| v0.3 (menu) | Owner feedback from the phone; pick from: B-03 auto-zoom, B-04 choose among several codes, B-07 Custom Tabs, B-11 open links right away, B-05 history import, B-02 Matter pairing code, B-06 widget, B-09 styled codes | Next |
| v1.0 | Polish, screenshots, fastlane metadata, developer verification, first tagged release | Later |

## 2. Spikes

See [SPEC-03 §11](SPEC-03-architecture.md#11-technical-spikes).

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

## 4. Open questions

| # | Question | Default until answered |
|---|---|---|
| Q-01 | Should created codes appear in History by default? | Yes, marked Created, when shared, saved or shown full screen |
| Q-02 | A setting to open links right away (with a warning)? | No (B-11) |
| Q-03 | Product names online (Open Food Facts) would need the internet permission: worth a separate "online" build? | No (D-03) |
