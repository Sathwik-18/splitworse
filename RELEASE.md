# Releasing Splitworse to friends

## 0. One-time: back up the signing key (important!)
Two files sign every release. They are **not** in git (on purpose):

- `release-key/splitworse-release.jks`
- `keystore.properties` (holds the passwords)

Copy **both** somewhere private and safe, e.g. a private Google Drive folder **and** a USB stick.
If they're lost, you can never ship an update over the existing app: everyone would have to
uninstall and reinstall (their data comes back with their recovery passphrase, but it's a hassle).
Never send them to anyone or post them online.

## 1. One-time: allow Google sign-in for release builds
Firebase console → ⚙️ Project settings → Your apps → Splitworse → **Add fingerprint**:
```
46:FC:D5:B5:FD:65:CA:D0:93:1A:B9:59:2E:24:24:BD:45:B8:79:65
```
(Keep the debug one too.) No need to download google-services.json again.

## 2. One-time: switching from test builds
Test APKs (`…-phase1/2/3.apk`) are signed with a different key, so Android won't update them
to the release APK. On each phone: **uninstall the test app → install the release APK → sign in →
enter the recovery passphrase.** All groups come back.

## 3. Build a release
Ask Claude, or run in `Desktop/splitworse`:
```
./gradlew assembleRelease
```
APK: `app/build/outputs/apk/release/app-release.apk`. Before each new release, bump
`versionCode` (+1) and `versionName` in `app/build.gradle.kts`.

## 4. Share it
Pick one:
- **Firebase App Distribution** (free): Firebase console → Release & Monitor → **App Distribution** →
  Get started → drag in the APK → add friends' emails → Distribute. They get an email, install the
  "App Tester" app once, and get notified about every new version.
- **WhatsApp / Drive**: send the APK file as a *document*. Friends allow "Install unknown apps" once.

## 5. Tell the app about the new version (update banner)
Firestore Database → **Start collection** `config` → Document ID `app` → fields:

| Field | Type | Example |
|---|---|---|
| `latestVersionCode` | number | `5` |
| `latestVersionName` | string | `1.0.0` |
| `minVersionCode` | number | `5` (older versions are blocked until they update; use `0` to never block) |
| `downloadUrl` | string | your App Distribution / Drive link |
| `notes` | string | `UPI pay button, charts, search` |

Update the numbers each release. Raise `minVersionCode` only when old versions must stop
(e.g. a change in the data format).

## 6. Security rules
Whenever `firestore.rules` changes, paste it into Firestore → Rules → **Publish**.
Test first with: `cd rules-test && npm test`.
