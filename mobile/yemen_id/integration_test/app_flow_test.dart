// The real app on a simulator against a dev backend (MOI stubbed), with the native
// device key: enrollment, a consent, an authenticator, a two-step confirmation.
//
//   SHOT_DIR=/tmp/shots flutter drive --driver=test_driver/integration_test.dart \
//     --target=integration_test/app_flow_test.dart -d <simulator> \
//     --dart-define=API_BASE_URL=http://localhost:8080 --dart-define=TEST_LANG=ar
import 'dart:convert';
import 'dart:math';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:yemen_id/core/keys/device_keys.dart';
import 'package:yemen_id/core/storage/key_value_store.dart';
import 'package:yemen_id/l10n/gen/app_localizations.dart';
import 'package:yemen_id/main.dart' as app;

import 'support/test_provider.dart';

const _base = String.fromEnvironment('API_BASE_URL', defaultValue: 'http://localhost:8080');
const _lang = String.fromEnvironment('TEST_LANG', defaultValue: 'en');

void main() {
  final binding = IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('enroll, approve a consent, add a code, confirm a payment', (tester) async {
    // A fresh phone.
    await SecureKeyValueStore().deleteAll();
    try {
      await PlatformDeviceKeys().delete();
    } catch (_) {}
    final t = lookupL10n(const Locale(_lang));
    final provider = await TestProvider.create(_base);
    final number = List.generate(12, (_) => Random.secure().nextInt(10)).join();
    var n = 0;
    final shots = <String, String>{};
    // Flutter's own frame (platform screenshots on recent simulators can come back blank).
    Future<void> shot(String name) async {
      await _idle(tester);
      final view = tester.binding.renderViews.first;
      // The root layer is in physical pixels; keep the images at 2.5× logical size.
      final dpr = view.flutterView.devicePixelRatio;
      final image = await (view.debugLayer! as OffsetLayer).toImage(
        Offset.zero & (view.size * dpr),
        pixelRatio: 2.5 / dpr,
      );
      final png = await image.toByteData(format: ui.ImageByteFormat.png);
      shots['${_lang}_${(++n).toString().padLeft(2, '0')}_$name'] = base64Encode(png!.buffer.asUint8List());
    }

    addTearDown(() => binding.reportData = {'screenshots': shots});

    await tester.pumpWidget(await app.bootstrap(apiBaseUrl: _base));
    await _waitFor(tester, find.byType(FilledButton));
    if (find.text(t.getStarted).evaluate().isEmpty) {
      await _tap(tester, find.text(_lang == 'ar' ? 'العربية' : 'English'));
    }
    await _waitFor(tester, find.text(t.getStarted));
    await shot('welcome');

    // ---- enrollment
    await _tap(tester, find.text(t.getStarted));
    await _waitFor(tester, find.byType(TextField));
    await tester.enterText(find.byType(TextField), number);
    await shot('number');
    await _tap(tester, find.text(t.continueLabel));
    await _waitFor(tester, find.text(t.docScan));
    await shot('document');
    await _tap(tester, find.text(t.docScan));
    await _waitFor(tester, find.text(t.fpCapture), timeout: 20);
    await shot('fingerprint');
    await _tap(tester, find.text(t.fpCapture));
    await _waitFor(tester, find.text(t.demoMatching));
    await shot('demo_capture');
    await _tap(tester, find.text(t.demoMatching));
    await _waitFor(tester, find.text(t.pinCreateTitle), timeout: 30);
    await _pin(tester, '258025');
    await _waitFor(tester, find.text(t.pinConfirmTitle));
    await shot('pin');
    await _pin(tester, '258025');
    await _waitFor(tester, find.text(t.doneTitle));
    await shot('done');
    await _tap(tester, find.text(t.openApp));
    await _waitFor(tester, find.text(t.requestsEmptyTitle));
    await shot('requests_empty');

    // ---- consent, approved with a fingerprint
    final consentId = await provider.createConsent(number);
    await _waitFor(tester, find.text(t.purposeSERVICE_REGISTRATION), timeout: 25);
    await shot('requests');
    await _tap(tester, find.text(t.purposeSERVICE_REGISTRATION));
    await _waitFor(tester, find.text(t.approveWithFingerprint));
    await shot('consent');
    await _tap(tester, find.text(t.approveWithFingerprint));
    await _waitFor(tester, find.text(t.demoMatching));
    await _tap(tester, find.text(t.demoMatching));
    await _waitFor(tester, find.text(t.approvedTitle), timeout: 30);
    await shot('consent_approved');
    await _tap(tester, find.text(t.done));

    // ---- the provider's QR → an authenticator; its code is accepted by the provider
    final qr = await provider.qrPayload(consentId);
    await _tap(tester, find.text(t.navCodes));
    await _waitFor(tester, find.text(t.codesEmptyTitle));
    await shot('codes_empty');
    await _tap(tester, find.text(t.addCode));
    await _waitFor(tester, find.text(t.pasteLink));
    await shot('scan');
    await _tap(tester, find.text(t.pasteLink));
    await _waitFor(tester, find.byType(AlertDialog));
    await tester.enterText(find.descendant(of: find.byType(AlertDialog), matching: find.byType(TextField)), qr);
    await _tap(tester, find.text(t.continueLabel));
    final codeFinder = find.byWidgetPredicate((w) => w is Text && RegExp(r'^\d{3} \d{3}$').hasMatch(w.data ?? ''));
    await _waitFor(tester, codeFinder, timeout: 20);
    await shot('codes');
    final code = (tester.widget<Text>(codeFinder.first).data!).replaceAll(' ', '');
    expect(await provider.verifyCode(number, code), 'VALID');

    // ---- a payment to a new recipient: approve in the app, then a fingerprint
    await provider.createChallenge(
      number,
      'PAYMENT_NEW_RECIPIENT',
      display: {'amount': '250000', 'currency': 'YER', 'recipientName': 'Ahmed S***', 'recipientAccount': '****4521'},
    );
    await _tap(tester, find.text(t.navRequests));
    await _waitFor(tester, find.text(t.actionPAYMENT_NEW_RECIPIENT), timeout: 25);
    await _tap(tester, find.text(t.actionPAYMENT_NEW_RECIPIENT));
    await _waitFor(tester, find.text(t.approve));
    await shot('challenge');
    await _tap(tester, find.text(t.approve));
    await _waitFor(tester, find.text(t.nextStepFingerprint), timeout: 20);
    await shot('challenge_fingerprint');
    await _tap(tester, find.text(t.approveWithFingerprint));
    await _waitFor(tester, find.text(t.demoMatching));
    await _tap(tester, find.text(t.demoMatching));
    await _waitFor(tester, find.text(t.approvedTitle), timeout: 30);
    await shot('challenge_approved');
    await _tap(tester, find.text(t.done));

    // ---- settings, dark mode, lock
    await _tap(tester, find.text(t.navSettings));
    await _waitFor(tester, find.text(t.appearance));
    await shot('settings');
    await _tap(tester, find.text(t.themeDark));
    await shot('settings_dark');
    await _tap(tester, find.text(t.navCodes));
    await _waitFor(tester, codeFinder);
    await shot('codes_dark');
    await _tap(tester, find.text(t.navSettings));
    await _tap(tester, find.text(t.lockNow));
    await _waitFor(tester, find.text(t.unlockTitle));
    await shot('lock_dark');
    await _pin(tester, '258025');
    await _waitFor(tester, find.text(t.requestsTitle));
    await _tap(tester, find.text(t.navSettings));
    await _tap(tester, find.text(t.themeLight));
  });
}

Future<void> _idle(WidgetTester tester) async {
  for (var i = 0; i < 6; i++) {
    await tester.pump(const Duration(milliseconds: 100));
    await Future<void>.delayed(const Duration(milliseconds: 60));
  }
}

Future<void> _waitFor(WidgetTester tester, Finder finder, {int timeout = 15}) async {
  final end = DateTime.now().add(Duration(seconds: timeout));
  while (DateTime.now().isBefore(end)) {
    await tester.pump(const Duration(milliseconds: 100));
    if (finder.evaluate().isNotEmpty) return;
    await Future<void>.delayed(const Duration(milliseconds: 100));
  }
  throw TestFailure('Timed out waiting for $finder');
}

Future<void> _tap(WidgetTester tester, Finder finder) async {
  await _waitFor(tester, finder);
  await tester.tap(finder.first, warnIfMissed: false);
  await _idle(tester);
}

Future<void> _pin(WidgetTester tester, String pin) async {
  for (final d in pin.split('')) {
    await tester.tap(find.text(d).last, warnIfMissed: false);
    await tester.pump(const Duration(milliseconds: 80));
  }
  await _idle(tester);
}
