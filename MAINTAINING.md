# Maintaining QR Scanner

Notes for the owner and future maintainers: how builds are made and released, the signing key, crash reports and the rules for changing the app. The process behind all of this is [BUILD-PLAYBOOK.md](BUILD-PLAYBOOK.md).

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

Builds made before the key existed are signed with throwaway keys: uninstall such a build once before installing a signed one.

**Developer verification:** from 2027 Google requires apps installed outside Google Play on certified phones to be registered. Before sharing widely, register the package `io.github.eyalshimshi.qrscanner` and the key's SHA-256 fingerprint in the [Android Developer Console](https://developer.android.com/developer-verification/guides/open-source-app-registration). The key workflow prints the fingerprint in its log. Installs with `adb` are exempt.

## Security

- **Settings → Actions → General:** require approval for workflows from outside contributors.
- Never add a `pull_request_target` workflow that checks out a pull request's code: it would run with the secrets.
- No secrets in the repository or its history; `.gitignore` excludes keystores.

## Working on a network share

The repository sits on a network share, so git needs `-c "safe.directory=%(prefix)///rfintfs/users/EYALS1/qr-scanner"` on each command (or a one-time `safe.directory` entry, if you choose to add one).
