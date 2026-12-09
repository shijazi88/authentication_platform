// Plays a service provider against a dev backend while you use the app by hand:
//
//   CID_E2E_URL=http://localhost:8080 NUMBER=<12 digits> OUT=/tmp/demo flutter test tool/demo_provider.dart
//
// 1. sends a consent request to NUMBER and waits (up to 5 min) for you to approve it in the app;
// 2. writes the authenticator QR to $OUT/qr.txt (enter it in Codes → "Enter the code instead");
// 3. waits for a code you put in $OUT/code.txt and checks it like the provider would ($OUT/verify.txt);
// 4. sends a payment to a new recipient and waits for you to confirm it ($OUT/challenge.txt).
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

import '../integration_test/support/test_provider.dart';

void main() {
  HttpOverrides.global = null;
  final base = Platform.environment['CID_E2E_URL'];
  final number = Platform.environment['NUMBER'];
  final out = Directory(Platform.environment['OUT'] ?? 'build/demo')..createSync(recursive: true);

  test('demo provider', () async {
    void write(String name, String value) {
      File('${out.path}/$name').writeAsStringSync(value);
      // ignore: avoid_print
      print('$name: $value');
    }

    Future<String> waitFor(Future<String?> Function() check, Duration timeout) async {
      final end = DateTime.now().add(timeout);
      while (DateTime.now().isBefore(end)) {
        final v = await check();
        if (v != null) return v;
        await Future<void>.delayed(const Duration(seconds: 2));
      }
      throw StateError('Timed out');
    }

    final provider = await TestProvider.create(base!);
    final consentId = await provider.createConsent(number!);
    write('consent.txt', consentId);

    final qr = await waitFor(() async {
      try {
        return await provider.qrPayload(consentId);
      } catch (_) {
        return null;   // not approved yet
      }
    }, const Duration(minutes: 5));
    write('qr.txt', qr);

    final code = await waitFor(() async {
      final f = File('${out.path}/code.txt');
      return f.existsSync() ? f.readAsStringSync().trim() : null;
    }, const Duration(minutes: 5));
    write('verify.txt', await provider.verifyCode(number, code));

    final challengeId = await provider.createChallenge(number, 'PAYMENT_NEW_RECIPIENT',
        display: {'amount': '250000', 'currency': 'YER', 'recipientName': 'Ahmed S***', 'recipientAccount': '****4521'});
    write('challenge_id.txt', challengeId);
    final status = await waitFor(() async {
      final s = await provider.challengeStatus(challengeId);
      return s == 'PENDING' ? null : s;
    }, const Duration(minutes: 5));
    write('challenge.txt', status);
  }, skip: base == null || number == null ? 'Set CID_E2E_URL and NUMBER' : false, timeout: const Timeout(Duration(minutes: 20)));
}
