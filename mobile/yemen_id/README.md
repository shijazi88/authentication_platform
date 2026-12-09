# Yemen ID — the citizen app

Flutter app for iOS and Android, in the MOTABIQ theme (Arabic first, English; light and dark).
Spec: `docs/YEMEN_ID_DEVELOPER_SPEC.md` in the backend repo (`authentication_platform`), §4, §6, §7.

## What it does

- **Enrollment and moving to a new phone** — national number → ID card → one fingerprint matched
  at MOI → a device key → app PIN. A number that already has Yemen ID on another phone moves to this one.
- **Requests** — consents (approve with a fingerprint) and confirmation requests (approve in the app,
  then a fingerprint when the risk policy asks; or a code for the provider).
- **Codes** — the built-in authenticator: scan the provider's QR, get rotating 6-digit codes.
- **Settings** — language, appearance, biometric unlock, lock, remove from this phone.

## Security

| | |
|---|---|
| Device key | P-256 in the **Secure Enclave** (iOS) / **Android Keystore** (StrongBox when present, Android 12+). Signs every request (`CID-Sig`) and decision (ES256 JWS), and opens authenticator secrets (ECDH-ES+A256KW). The simulator uses a Keychain key; Android < 12 a software key sealed by a Keystore AES key. |
| PII | Encrypted to the platform's app key (RSA-OAEP-256 + A256GCM) before it leaves the phone. |
| On the phone | Device id, authenticator secrets and the PIN hash (PBKDF2-SHA256) in Keychain / Keystore-backed storage. Growing pauses after 5 wrong PINs; auto-lock after 60 s in the background. |
| Clock | Signed requests and codes use the server's time (learned from responses), so a wrong phone clock does not break them. |

## Not done yet

- **ID card and fingerprint SDK** — the vendor is not chosen. `lib/core/sdk/identity_sdk.dart` is the
  seam; `DemoIdentitySdk` stands in (dev and test servers only: production MOI rejects demo captures).
- **Push** — `lib/core/push/push_service.dart`; FCM/APNs wiring waits for the Firebase project and
  the Apple `.p8` key. The app polls its inbox meanwhile. Android notification texts are in
  `res/values*/strings.xml`; iOS needs `Localizable.strings` with the same keys.
- **App attestation** (Play Integrity / App Attest) — servers run with attestation off until then.
- iOS localized display name (الهوية اليمنية) and the push strings need `ar.lproj` added in Xcode.

## Run

```bash
# 1. a local backend (dev profile, MOI stood in) — build it once in the backend repo: ./mvnw -DskipTests package
BACKEND_DIR=/path/to/authentication_platform tool/dev_stack.sh

# 2. the app on the iOS simulator (talks to http://localhost:8080)
flutter run
# Android emulator:  flutter run --dart-define=API_BASE_URL=http://10.0.2.2:8080
```

Build settings (`--dart-define`): `API_BASE_URL` (release default `https://app.motabiq.ai`),
`DEMO_SDK` (default `true`).

## Tests

```bash
flutter test test/core                                    # crypto: RFC 3394 / 6238 vectors, JWE, JWS
CID_E2E_URL=http://localhost:8080 flutter test test/e2e   # the app's API client against a real backend
SHOT_DIR=/tmp/shots flutter drive --driver=test_driver/integration_test.dart \
  --target=integration_test/app_flow_test.dart -d <simulator id> \
  --dart-define=API_BASE_URL=http://localhost:8080 --dart-define=TEST_LANG=ar   # the whole app on a simulator
```

With Xcode 27, build for a specific simulator (`-d <id>`, as `flutter run` does): the generic
`flutter build ios --simulator` fails in Flutter's architecture check.

To try the app by hand with a provider on the other side, `tool/demo_provider.dart` plays one against
the dev backend: it sends a consent, hands you the authenticator QR, checks a code you give it, and
sends a payment to confirm:

```bash
CID_E2E_URL=http://localhost:8080 NUMBER=<the 12 digits you enrolled> OUT=/tmp/demo \
  flutter test tool/demo_provider.dart          # then follow the files it writes in /tmp/demo
```

Android: the whole flow has been run by hand on an Android 14 emulator (Keystore signing and ECDH
against the dev backend). `flutter drive` did not start on that slow emulator; prefer a recent
x86_64/arm64 image with enough RAM for the automated flow.

`flutter test tool/render_icons.dart` re-renders the app icon from `assets/brand/motabiq-mark.svg`.
