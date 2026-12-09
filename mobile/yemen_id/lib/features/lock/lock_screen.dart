import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:local_auth/local_auth.dart';

import '../../app/providers.dart';
import '../../core/storage/vault.dart';
import '../../core/theme/motabiq.dart';
import '../../l10n/gen/app_localizations.dart';
import '../../ui/widgets.dart';

/// App PIN, or the phone's biometrics when allowed.
class LockScreen extends ConsumerStatefulWidget {
  const LockScreen({super.key});

  @override
  ConsumerState<LockScreen> createState() => _LockScreenState();
}

class _LockScreenState extends ConsumerState<LockScreen> {
  final _auth = LocalAuthentication();
  String _pin = '';
  String? _message;
  bool _error = false;
  bool _canBiometric = false;
  Timer? _lockTimer;

  @override
  void initState() {
    super.initState();
    _prepare();
  }

  @override
  void dispose() {
    _lockTimer?.cancel();
    super.dispose();
  }

  Future<void> _prepare() async {
    bool available = false;
    try {
      available =
          ref.read(prefsProvider).biometric && await _auth.canCheckBiometrics && await _auth.isDeviceSupported();
    } catch (_) {
      available = false;
    }
    if (!mounted) return;
    setState(() => _canBiometric = available);
    await _showLockIfAny();
    if (available && _lockTimer == null) _biometric();
  }

  Future<void> _showLockIfAny() async {
    final left = await ref.read(vaultProvider).pinLockRemaining();
    if (!mounted || left == null) return;
    final t = L10n.of(context);
    setState(() {
      _error = true;
      _message = t.pinLocked(left.inSeconds + 1);
    });
    _lockTimer?.cancel();
    _lockTimer = Timer(left, () {
      if (!mounted) return;
      setState(() {
        _lockTimer = null;
        _error = false;
        _message = null;
      });
    });
  }

  Future<void> _biometric() async {
    final t = L10n.of(context);
    try {
      final ok = await _auth.authenticate(localizedReason: t.unlockReason, biometricOnly: true);
      if (ok && mounted) ref.read(sessionProvider).unlock();
    } catch (_) {
      // cancelled or unavailable: the PIN still works
    }
  }

  Future<void> _digit(String d) async {
    if (_lockTimer != null || _pin.length >= 6) return;
    setState(() {
      _pin += d;
      _error = false;
      _message = null;
    });
    if (_pin.length < 6) return;
    final t = L10n.of(context);
    final vault = ref.read(vaultProvider);
    final result = await vault.checkPin(_pin);
    if (!mounted) return;
    switch (result) {
      case PinCheck.ok:
        ref.read(sessionProvider).unlock();
      case PinCheck.wrong:
        HapticFeedback.heavyImpact();
        final left = await vault.pinTriesLeft();
        if (!mounted) return;
        setState(() {
          _pin = '';
          _error = true;
          _message = t.pinWrong(left);
        });
      case PinCheck.locked:
        HapticFeedback.heavyImpact();
        setState(() => _pin = '');
        await _showLockIfAny();
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = L10n.of(context);
    final session = ref.watch(sessionProvider);
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 24, 24, 12),
          child: Column(
            children: [
              const Spacer(),
              const BrandMark(size: 52),
              const SizedBox(height: 14),
              Text(t.appName, style: context.text.titleLarge),
              if (session.numberLast4 != null)
                Directionality(
                  textDirection: TextDirection.ltr,
                  child: Text(
                    '••••-••••-${session.numberLast4}',
                    style: context.text.bodyMedium?.copyWith(fontFeatures: const [FontFeature.tabularFigures()]),
                  ),
                ),
              const SizedBox(height: 36),
              Text(t.unlockTitle, style: context.text.titleMedium),
              const SizedBox(height: 18),
              PinDots(filled: _pin.length, error: _error),
              const SizedBox(height: 14),
              SizedBox(
                height: 22,
                child: Text(
                  _message ?? '',
                  textAlign: TextAlign.center,
                  style: context.text.bodySmall?.copyWith(color: context.tones.danger),
                ),
              ),
              const Spacer(),
              PinPad(
                onDigit: _digit,
                onDelete: () => setState(() => _pin = _pin.isEmpty ? _pin : _pin.substring(0, _pin.length - 1)),
                onBiometric: _canBiometric ? _biometric : null,
              ),
              const SizedBox(height: 8),
              Text(t.poweredBy, style: context.text.labelSmall?.copyWith(color: Motabiq.inkDim)),
            ],
          ),
        ),
      ),
    );
  }
}
