import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../core/api/api_client.dart';
import '../core/api/cid_api.dart';
import '../core/config.dart';
import '../core/keys/device_keys.dart';
import '../core/push/push_service.dart';
import '../core/sdk/identity_sdk.dart';
import '../core/storage/key_value_store.dart';
import '../core/storage/vault.dart';
import 'session.dart';

// Overridden in main() with the instances built before the first frame.
final vaultProvider = Provider<Vault>((ref) => Vault(SecureKeyValueStore()));
final deviceKeysProvider = Provider<DeviceKeys>((ref) => PlatformDeviceKeys());
final apiClientProvider = Provider<ApiClient>((ref) => ApiClient(AppConfig.apiBaseUrl));
final cidApiProvider = Provider<CidApi>((ref) => CidApi(ref.watch(apiClientProvider), ref.watch(deviceKeysProvider)));
final identitySdkProvider = Provider<IdentitySdk>((ref) => DemoIdentitySdk());
final pushServiceProvider = Provider<PushService>((ref) => NoPushService());
final sessionProvider = Provider<AppSession>((ref) => throw UnimplementedError('Provided in main()'));

/// Language, appearance and biometric unlock, kept in the vault.
class Prefs {
  const Prefs({this.locale, this.themeMode = ThemeMode.system, this.biometric = true});

  /// null: follow the phone (Arabic unless the phone is in English).
  final Locale? locale;
  final ThemeMode themeMode;
  final bool biometric;

  Prefs copyWith({Locale? Function()? locale, ThemeMode? themeMode, bool? biometric}) => Prefs(
    locale: locale == null ? this.locale : locale(),
    themeMode: themeMode ?? this.themeMode,
    biometric: biometric ?? this.biometric,
  );
}

final initialPrefsProvider = Provider<Prefs>((ref) => const Prefs());

class PrefsNotifier extends Notifier<Prefs> {
  @override
  Prefs build() => ref.read(initialPrefsProvider);

  Vault get _vault => ref.read(vaultProvider);

  Future<void> setLocale(Locale? locale) async {
    state = state.copyWith(locale: () => locale);
    await _vault.setLocale(locale);
  }

  Future<void> setThemeMode(ThemeMode mode) async {
    state = state.copyWith(themeMode: mode);
    await _vault.setThemeMode(mode);
  }

  Future<void> setBiometric(bool on) async {
    state = state.copyWith(biometric: on);
    await _vault.setBiometricUnlock(on);
  }
}

final prefsProvider = NotifierProvider<PrefsNotifier, Prefs>(PrefsNotifier.new);

/// The language actually shown: the user's choice, else English on English phones, else Arabic.
Locale effectiveLocale(Prefs prefs, Locale system) =>
    prefs.locale ?? (system.languageCode == 'en' ? const Locale('en') : const Locale('ar'));
