import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../app/providers.dart';
import '../../core/api/api_client.dart';
import '../../core/api/cid_api.dart';
import '../../core/crypto/jose.dart';
import '../../core/errors.dart';
import '../../core/storage/vault.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';
import '../common/fingerprint.dart';

enum _Step { number, document, fingerprint, securing, pin, done, review }

/// Enrollment — or a move to a new phone — in four steps (spec §4.1, §4.5).
class EnrollScreen extends ConsumerStatefulWidget {
  const EnrollScreen({super.key, this.resumeAtPin = false});

  /// The phone is enrolled but the app was closed before the PIN was set.
  final bool resumeAtPin;

  @override
  ConsumerState<EnrollScreen> createState() => _EnrollScreenState();
}

class _EnrollScreenState extends ConsumerState<EnrollScreen> {
  late _Step _step = widget.resumeAtPin ? _Step.pin : _Step.number;
  final _number = TextEditingController();
  EnrollmentStart? _start;
  bool _busy = false;
  bool _passed = false;
  String? _error;
  List<String> _reasons = const [];
  int? _attemptsLeft;
  int _moved = 0;

  // PIN entry
  String _pin = '';
  String? _firstPin;
  bool _pinError = false;

  CidApi get _api => ref.read(cidApiProvider);

  String get _digits => _number.text.replaceAll(RegExp(r'\D'), '');

  @override
  void dispose() {
    _number.dispose();
    super.dispose();
  }

  void _go(_Step step) => setState(() {
    _step = step;
    _busy = false;
    _passed = false;
    _error = null;
    _reasons = const [];
    _attemptsLeft = null;
  });

  Future<void> _run(Future<void> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
      _reasons = const [];
    });
    try {
      await action();
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _busy = false;
        _error = errorText(L10n.of(context), e);
      });
      if (e is ApiException && e.errorCode == 1510) _go(_Step.number); // session expired: start over
    }
  }

  // ---------------------------------------------------------------- steps

  Future<void> _submitNumber() => _run(() async {
    _start = await _api.startEnrollment(_digits);
    _go(_Step.document);
  });

  Future<void> _scanDocument() => _run(() async {
    final result = await ref.read(identitySdkProvider).scanDocument(expectedNumber: _digits);
    final check = await _api.submitDocument(_start!, result);
    if (check.result == 'PASS') {
      setState(() => _passed = true);
      await Future<void>.delayed(const Duration(milliseconds: 700));
      _go(_Step.fingerprint);
    } else if (check.status == 'REVIEW') {
      _go(_Step.review);
    } else {
      setState(() {
        _busy = false;
        _error = check.status == 'FAILED' ? L10n.of(context).errorAttempts : L10n.of(context).docFailed;
        _reasons = check.reasons;
        _attemptsLeft = check.status == 'FAILED' ? null : check.attemptsLeft;
      });
    }
  });

  Future<void> _captureFinger() => _run(() async {
    final capture = await captureFingerprint(context, ref.read(identitySdkProvider));
    if (capture == null) {
      setState(() => _busy = false);
      return;
    }
    final check = await _api.submitFingerprint(_start!, capture);
    if (check.result == 'MATCH') {
      setState(() => _passed = true);
      await Future<void>.delayed(const Duration(milliseconds: 700));
      _go(_Step.securing);
      await _secure();
    } else if (check.status == 'REVIEW') {
      _go(_Step.review);
    } else {
      setState(() {
        _busy = false;
        _error = L10n.of(context).fpNoMatch;
        _attemptsLeft = check.attemptsLeft;
      });
    }
  });

  /// Creates the device key, binds it, and keeps any authenticators moved from the old phone.
  Future<void> _secure() {
    final platform = Theme.of(context).platform == TargetPlatform.iOS ? 'IOS' : 'ANDROID';
    return _run(() async {
      final keys = ref.read(deviceKeysProvider);
      final publicKey = await keys.create();
      final push = await ref.read(pushServiceProvider).register();
      final bound = await _api.bindDevice(
        _start!,
        publicKey,
        platform: platform,
        pushProvider: push?.provider,
        pushToken: push?.token,
      );
      await ref.read(sessionProvider).enrolled(deviceId: bound.deviceId, nationalNumber: _digits);
      final vault = ref.read(vaultProvider);
      for (final a in bound.authenticators) {
        final opened = await Jose.decryptToDevice(a.encryptedSecret, keys.agree);
        await vault.putAuthenticator(
          Authenticator(
            bindingId: a.bindingId,
            providerName: a.providerName,
            secret: opened['secret'] as String,
            algorithm: a.algorithm,
            digits: a.digits,
            period: a.period,
            addedAt: DateTime.now(),
          ),
        );
      }
      _moved = bound.authenticators.length;
      setState(() => _passed = true);
      await Future<void>.delayed(const Duration(milliseconds: 600));
      _go(_Step.pin);
    });
  }

  Future<void> _pinDigit(String d) async {
    if (_pin.length >= 6) return;
    setState(() {
      _pin += d;
      _pinError = false;
    });
    if (_pin.length < 6) return;
    await Future<void>.delayed(const Duration(milliseconds: 120));
    if (_firstPin == null) {
      setState(() {
        _firstPin = _pin;
        _pin = '';
      });
    } else if (_firstPin == _pin) {
      await ref.read(vaultProvider).setPin(_pin);
      _go(_Step.done);
    } else {
      HapticFeedback.heavyImpact();
      setState(() {
        _pinError = true;
        _firstPin = null;
        _pin = '';
      });
    }
  }

  // ------------------------------------------------------------------- ui

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final canLeave = _step == _Step.number || _step == _Step.document || _step == _Step.fingerprint;
    return PopScope(
      canPop: _step == _Step.number,
      child: Scaffold(
        appBar: _step == _Step.done || _step == _Step.review
            ? null
            : AppBar(
                leading: canLeave
                    ? IconButton(
                        icon: Icon(_step == _Step.number ? Icons.arrow_back_rounded : Icons.close_rounded),
                        onPressed: () => context.pop(),
                      )
                    : null,
                automaticallyImplyLeading: false,
                actions: [
                  if (ref.read(identitySdkProvider).isDemo && _step.index <= _Step.fingerprint.index)
                    const Padding(
                      padding: EdgeInsetsDirectional.only(end: 16),
                      child: Center(child: DemoBadge()),
                    ),
                ],
              ),
        body: AnimatedSwitcher(
          duration: const Duration(milliseconds: 250),
          child: KeyedSubtree(key: ValueKey(_step), child: _body(t)),
        ),
      ),
    );
  }

  Widget _body(L10n t) => switch (_step) {
    _Step.number => _numberStep(t),
    _Step.document => _captureStep(
      t,
      step: 2,
      icon: Icons.badge_outlined,
      title: t.docTitle,
      body: t.docBody,
      busyText: t.docChecking,
      passedText: t.docPassed,
      action: t.docScan,
      onAction: _scanDocument,
    ),
    _Step.fingerprint => _captureStep(
      t,
      step: 3,
      icon: Icons.fingerprint_rounded,
      title: t.fpTitle,
      body: t.fpBody,
      busyText: t.fpMatching,
      passedText: t.fpMatched,
      action: t.fpCapture,
      onAction: _captureFinger,
    ),
    _Step.securing => _captureStep(
      t,
      step: 4,
      icon: Icons.key_rounded,
      title: t.secureTitle,
      body: t.secureBody,
      busyText: null,
      passedText: null,
      action: _error == null ? null : t.retry,
      onAction: _secure,
    ),
    _Step.pin => _pinStep(t),
    _Step.done => ResultView(
      kind: ResultKind.success,
      title: t.doneTitle,
      body: _moved > 0 ? t.doneMovedBody(_moved) : t.doneBody,
      action: FilledButton(onPressed: () => ref.read(sessionProvider).unlock(), child: Text(t.openApp)),
    ),
    _Step.review => ResultView(
      kind: ResultKind.waiting,
      title: t.underReviewTitle,
      body: t.underReviewBody,
      action: FilledButton(onPressed: () => context.go('/welcome'), child: Text(t.close)),
    ),
  };

  Widget _numberStep(L10n t) => FlowLayout(
    actions: [
      FilledButton(
        onPressed: _busy || _digits.length != 12 ? null : _submitNumber,
        child: _busy ? const _Spinner() : Text(t.continueLabel),
      ),
    ],
    children: [
      const StepProgress(step: 1, total: 4),
      const SizedBox(height: 28),
      Text(t.numberTitle, style: context.text.headlineSmall),
      const SizedBox(height: 8),
      Text(t.numberBody, style: context.text.bodyLarge?.copyWith(color: context.tones.muted)),
      const SizedBox(height: 24),
      Directionality(
        textDirection: TextDirection.ltr,
        child: TextField(
          controller: _number,
          autofocus: true,
          keyboardType: TextInputType.number,
          textAlign: TextAlign.center,
          style: context.text.headlineSmall?.copyWith(
            letterSpacing: 2,
            fontFeatures: const [FontFeature.tabularFigures()],
          ),
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(12),
            _GroupFormatter(),
          ],
          decoration: InputDecoration(hintText: '0000-0000-0000', labelText: t.numberLabel),
          onChanged: (_) => setState(() => _error = null),
          onSubmitted: (_) => _digits.length == 12 ? _submitNumber() : null,
        ),
      ),
      if (_error != null) ...[const SizedBox(height: 16), _ErrorBox(_error!)],
    ],
  );

  Widget _captureStep(
    L10n t, {
    required int step,
    required IconData icon,
    required String title,
    required String body,
    required String? busyText,
    required String? passedText,
    required String? action,
    required Future<void> Function() onAction,
  }) => FlowLayout(
    actions: [
      if (action != null)
        FilledButton(onPressed: _busy || _passed ? null : onAction, child: Text(_error != null ? t.retry : action)),
    ],
    children: [
      StepProgress(step: step, total: 4),
      if (_start?.isDeviceChange == true && step == 2) ...[const SizedBox(height: 16), _InfoBox(t.moveNotice)],
      const SizedBox(height: 36),
      Center(
        child: StepIllustration(icon: icon, busy: _busy && !_passed, success: _passed),
      ),
      const SizedBox(height: 32),
      Text(title, textAlign: TextAlign.center, style: context.text.headlineSmall),
      const SizedBox(height: 10),
      Text(
        _passed && passedText != null ? passedText : (_busy && busyText != null ? busyText : body),
        textAlign: TextAlign.center,
        style: context.text.bodyLarge?.copyWith(color: _passed ? context.tones.success : context.tones.muted),
      ),
      if (_error != null) ...[
        const SizedBox(height: 20),
        _ErrorBox(
          _error!,
          details: [
            for (final r in _reasons) _reasonText(t, r),
            if (_attemptsLeft != null) t.attemptsLeft(_attemptsLeft!),
          ],
        ),
      ],
    ],
  );

  Widget _pinStep(L10n t) => SafeArea(
    child: Padding(
      padding: const EdgeInsets.fromLTRB(24, 8, 24, 12),
      child: Column(
        children: [
          const StepProgress(step: 4, total: 4),
          const Spacer(),
          const IconTile(Icons.lock_outline_rounded, size: 60),
          const SizedBox(height: 20),
          Text(
            _firstPin == null ? t.pinCreateTitle : t.pinConfirmTitle,
            textAlign: TextAlign.center,
            style: context.text.headlineSmall,
          ),
          const SizedBox(height: 8),
          Text(
            _pinError ? t.pinMismatch : t.pinCreateBody,
            textAlign: TextAlign.center,
            style: context.text.bodyLarge?.copyWith(color: _pinError ? context.tones.danger : context.tones.muted),
          ),
          const SizedBox(height: 28),
          PinDots(filled: _pin.length, error: _pinError),
          const Spacer(),
          PinPad(
            onDigit: _pinDigit,
            onDelete: () => setState(() => _pin = _pin.isEmpty ? _pin : _pin.substring(0, _pin.length - 1)),
          ),
        ],
      ),
    ),
  );

  static String _reasonText(L10n t, String reason) => switch (reason) {
    'NUMBER_MISMATCH' => t.reasonNUMBER_MISMATCH,
    'NUMBER_UNREADABLE' => t.reasonNUMBER_UNREADABLE,
    'DOCUMENT_EXPIRED' => t.reasonDOCUMENT_EXPIRED,
    'MRZ_INVALID' => t.reasonMRZ_INVALID,
    _ => t.reasonSDK_REJECTED,
  };
}

class _Spinner extends StatelessWidget {
  const _Spinner();

  @override
  Widget build(BuildContext context) =>
      const SizedBox(width: 22, height: 22, child: CircularProgressIndicator(strokeWidth: 2.4, color: Colors.white));
}

class _ErrorBox extends StatelessWidget {
  const _ErrorBox(this.message, {this.details = const []});

  final String message;
  final List<String> details;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(14),
    decoration: BoxDecoration(
      color: context.tones.danger.withValues(alpha: 0.08),
      borderRadius: BorderRadius.circular(14),
      border: Border.all(color: context.tones.danger.withValues(alpha: 0.25)),
    ),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(Icons.error_outline_rounded, color: context.tones.danger, size: 20),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(message, style: context.text.bodyMedium?.copyWith(color: context.colors.onSurface)),
              for (final d in details) ...[
                const SizedBox(height: 4),
                Text(d, style: context.text.bodySmall?.copyWith(color: context.tones.muted)),
              ],
            ],
          ),
        ),
      ],
    ),
  );
}

class _InfoBox extends StatelessWidget {
  const _InfoBox(this.message);

  final String message;

  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.all(14),
    decoration: BoxDecoration(
      color: Motabiq.amber.withValues(alpha: 0.1),
      borderRadius: BorderRadius.circular(14),
      border: Border.all(color: Motabiq.amber.withValues(alpha: 0.35)),
    ),
    child: Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Icon(Icons.phonelink_setup_rounded, color: context.tones.warning, size: 20),
        const SizedBox(width: 10),
        Expanded(
          child: Text(message, style: context.text.bodyMedium?.copyWith(color: context.colors.onSurface)),
        ),
      ],
    ),
  );
}

/// 123412341234 → 1234-1234-1234 while typing.
class _GroupFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(TextEditingValue oldValue, TextEditingValue newValue) {
    final digits = newValue.text.replaceAll(RegExp(r'\D'), '');
    final b = StringBuffer();
    for (var i = 0; i < digits.length; i++) {
      if (i == 4 || i == 8) b.write('-');
      b.write(digits[i]);
    }
    final text = b.toString();
    return TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
  }
}
