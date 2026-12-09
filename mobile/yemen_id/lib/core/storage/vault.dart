import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:pointycastle/export.dart';

import '../crypto/bytes.dart';
import 'key_value_store.dart';

/// An authenticator this phone holds for a service provider.
class Authenticator {
  const Authenticator({
    required this.bindingId,
    required this.providerName,
    required this.secret,
    this.algorithm = 'SHA1',
    this.digits = 6,
    this.period = 30,
    required this.addedAt,
  });

  final String bindingId;
  final String providerName;

  /// Base32, as delivered.
  final String secret;
  final String algorithm;
  final int digits;
  final int period;
  final DateTime addedAt;

  Map<String, Object> toJson() => {
    'bindingId': bindingId,
    'providerName': providerName,
    'secret': secret,
    'algorithm': algorithm,
    'digits': digits,
    'period': period,
    'addedAt': addedAt.toIso8601String(),
  };

  static Authenticator fromJson(Map<String, dynamic> j) => Authenticator(
    bindingId: j['bindingId'] as String,
    providerName: j['providerName'] as String,
    secret: j['secret'] as String,
    algorithm: j['algorithm'] as String? ?? 'SHA1',
    digits: (j['digits'] as num?)?.toInt() ?? 6,
    period: (j['period'] as num?)?.toInt() ?? 30,
    addedAt: DateTime.parse(j['addedAt'] as String),
  );
}

enum PinCheck { ok, wrong, locked }

/// Everything the app keeps on the phone, in the platform's secure storage.
class Vault {
  Vault(this.store);

  final KeyValueStore store;

  static const _deviceId = 'device.id';
  static const _numberLast4 = 'citizen.last4';
  static const _authenticators = 'authenticators';
  static const _pinHash = 'pin.hash';
  static const _pinSalt = 'pin.salt';
  static const _pinFailures = 'pin.failures';
  static const _pinLockedUntil = 'pin.locked_until';
  static const _locale = 'pref.locale';
  static const _theme = 'pref.theme';
  static const _biometric = 'pref.biometric';

  /// Wrong PINs allowed before a pause; each further one doubles the pause.
  static const pinTries = 5;

  // ---- enrollment

  Future<String?> deviceId() => store.read(_deviceId);

  Future<String?> numberLast4() => store.read(_numberLast4);

  Future<void> saveEnrollment({required String deviceId, required String nationalNumber}) async {
    await store.write(_deviceId, deviceId);
    await store.write(_numberLast4, nationalNumber.substring(nationalNumber.length - 4));
  }

  // ---- authenticators

  Future<List<Authenticator>> authenticators() async {
    final raw = await store.read(_authenticators);
    if (raw == null) return [];
    return [for (final a in jsonDecode(raw) as List) Authenticator.fromJson(a as Map<String, dynamic>)];
  }

  Future<void> putAuthenticator(Authenticator a) async {
    final all = (await authenticators()).where((x) => x.bindingId != a.bindingId).toList()..add(a);
    await store.write(_authenticators, jsonEncode([for (final x in all) x.toJson()]));
  }

  // ---- PIN: PBKDF2-HMAC-SHA256, salted; pauses grow after [pinTries] wrong PINs.

  Future<bool> hasPin() async => await store.read(_pinHash) != null;

  Future<void> setPin(String pin) async {
    final salt = randomBytes(16);
    await store.write(_pinSalt, b64url(salt));
    await store.write(_pinHash, b64url(_derive(pin, salt)));
    await store.write(_pinFailures, '0');
    await store.delete(_pinLockedUntil);
  }

  Future<Duration?> pinLockRemaining() async {
    final until = await store.read(_pinLockedUntil);
    if (until == null) return null;
    final left = DateTime.parse(until).difference(DateTime.now());
    return left.isNegative ? null : left;
  }

  Future<int> pinTriesLeft() async => pinTries - int.parse(await store.read(_pinFailures) ?? '0') % pinTries;

  Future<PinCheck> checkPin(String pin) async {
    if (await pinLockRemaining() != null) return PinCheck.locked;
    final salt = await store.read(_pinSalt);
    final hash = await store.read(_pinHash);
    if (salt == null || hash == null) return PinCheck.wrong;
    if (bytesEqual(_derive(pin, b64urlDecode(salt)), b64urlDecode(hash))) {
      await store.write(_pinFailures, '0');
      return PinCheck.ok;
    }
    final failures = int.parse(await store.read(_pinFailures) ?? '0') + 1;
    await store.write(_pinFailures, '$failures');
    if (failures % pinTries == 0) {
      final pause = Duration(seconds: 30 * (1 << (failures ~/ pinTries - 1).clamp(0, 6)));
      await store.write(_pinLockedUntil, DateTime.now().add(pause).toIso8601String());
      return PinCheck.locked;
    }
    return PinCheck.wrong;
  }

  static Uint8List _derive(String pin, List<int> salt) {
    final kdf = PBKDF2KeyDerivator(HMac(SHA256Digest(), 64))
      ..init(Pbkdf2Parameters(Uint8List.fromList(salt), 30000, 32));
    return kdf.process(utf8Bytes(pin));
  }

  // ---- preferences

  Future<Locale?> locale() async {
    final v = await store.read(_locale);
    return v == null ? null : Locale(v);
  }

  Future<void> setLocale(Locale? locale) =>
      locale == null ? store.delete(_locale) : store.write(_locale, locale.languageCode);

  Future<ThemeMode> themeMode() async {
    final v = await store.read(_theme);
    return ThemeMode.values.firstWhere((m) => m.name == v, orElse: () => ThemeMode.system);
  }

  Future<void> setThemeMode(ThemeMode mode) => store.write(_theme, mode.name);

  Future<bool> biometricUnlock() async => (await store.read(_biometric)) != 'false';

  Future<void> setBiometricUnlock(bool on) => store.write(_biometric, '$on');

  /// Removes everything this app stored on the phone.
  Future<void> wipe() => store.deleteAll();
}
