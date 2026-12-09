// End-to-end against a running Motabiq backend (dev profile, MOI stubbed):
//
//   CID_E2E_URL=http://localhost:8080 flutter test test/e2e
//
// Plays the app (software device key) and a service provider (admin + provider
// API) through enrollment, consent, the authenticator, a confirmation request
// and a move to a new phone — so every piece of the app's crypto is checked
// against the server's own implementation. Skipped when CID_E2E_URL is unset.
import 'dart:io';
import 'dart:math';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:yemen_id/core/api/api_client.dart';
import 'package:yemen_id/core/api/cid_api.dart';
import 'package:yemen_id/core/crypto/jose.dart';
import 'package:yemen_id/core/crypto/totp.dart';
import 'package:yemen_id/core/keys/device_keys.dart';
import 'package:yemen_id/core/storage/key_value_store.dart';

import '../../integration_test/support/test_provider.dart';

final _base = Platform.environment['CID_E2E_URL'];
const _matchingPrint = FingerprintCapture(2, 'R09PRA=='); // the dev MOI stand-in answers MATCH

void main() {
  HttpOverrides.global = null; // real network, not flutter_test's fake one

  test(
    'enroll, consent, authenticator, confirmation and a move to a new phone',
    () async {
      final provider = await TestProvider.create(_base!);
      final number = List.generate(12, (_) => Random.secure().nextInt(10)).join();

      // ---- enrollment
      final phone1 = SoftwareDeviceKeys(MemoryKeyValueStore());
      final app1 = CidApi(ApiClient(_base!), phone1);
      final bound1 = await _enroll(app1, phone1, number, expectKind: 'ENROLLMENT');
      expect(bound1.citizenStatus, 'ACTIVE');
      expect((await app1.inbox()).isEmpty, isTrue);

      // ---- consent, approved with a fingerprint
      final consentId = await provider.createConsent(number);
      final inbox = await app1.inbox();
      expect(inbox.consents.map((c) => c.id), contains(consentId));
      final consent = await app1.consent(consentId);
      expect(consent.providerName, provider.name);
      final decided = await app1.decideConsent(consent, approve: true, fingerprint: _matchingPrint);
      expect(decided.result, 'APPROVED');

      // ---- authenticator: the QR token is claimed, the secret opened with the device key
      final qr = await provider.qrPayload(consentId);
      final token = Uri.parse(qr).queryParameters['t']!;
      final issued = await app1.claimAuthenticator(token);
      final secret = await _openSecret(issued, phone1);
      expect(await provider.verifyCode(number, Totp.code(secret, app1.api.clock.now())), 'VALID', reason: 'first code');

      // ---- a payment confirmation, approved in the app
      final challengeId = await provider.createChallenge(number, 'PAYMENT');
      final challenge = await app1.challenge(challengeId);
      expect(challenge.currentMethod, 'PUSH');
      expect(challenge.display['amount'], '15000');
      final approved = await app1.decideChallenge(challenge, approve: true);
      expect(approved.status, 'APPROVED');
      expect(await provider.challengeStatus(challengeId), 'APPROVED');

      // ---- move to a new phone: the authenticator follows with a new secret
      final phone2 = SoftwareDeviceKeys(MemoryKeyValueStore());
      final app2 = CidApi(ApiClient(_base!), phone2);
      final bound2 = await _enroll(app2, phone2, number, expectKind: 'DEVICE_CHANGE');
      expect(bound2.authenticators, hasLength(1));
      final moved = await _openSecret(bound2.authenticators.single, phone2);
      expect(moved, isNot(secret));
      // The server refuses a second code in a 30-second window it already accepted one in
      // (replay guard); a real move takes minutes, the test waits for the next window.
      await Future<void>.delayed(Duration(seconds: Totp.secondsLeft(app2.api.clock.now()) + 1));
      expect(
        await provider.verifyCode(number, Totp.code(moved, app2.api.clock.now())),
        'VALID',
        reason: 'code after the move',
      );
      await expectLater(app1.inbox(), throwsA(isA<ApiException>().having((e) => e.status, 'status', 401)));
      expect((await app2.inbox()).isEmpty, isTrue);
    },
    skip: _base == null ? 'Set CID_E2E_URL to a running backend' : false,
    timeout: const Timeout(Duration(minutes: 3)),
  );
}

Future<DeviceBound> _enroll(CidApi app, DeviceKeys keys, String number, {required String expectKind}) async {
  final start = await app.startEnrollment(number);
  expect(start.kind, expectKind);
  final doc = await app.submitDocument(start, {'sdkVerdict': 'PASS', 'ocrNationalNumber': number, 'mrzValid': true});
  expect(doc.result, 'PASS');
  final fp = await app.submitFingerprint(start, _matchingPrint);
  expect(fp.result, 'MATCH');
  return app.bindDevice(start, await keys.create(), platform: 'ANDROID');
}

Future<Uint8List> _openSecret(IssuedAuthenticator a, DeviceKeys keys) async {
  final opened = await Jose.decryptToDevice(a.encryptedSecret, keys.agree);
  return Totp.base32Decode(opened['secret'] as String);
}
