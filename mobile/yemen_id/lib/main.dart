import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'app/app.dart';
import 'app/providers.dart';
import 'app/session.dart';
import 'core/api/api_client.dart';
import 'core/api/cid_api.dart';
import 'core/config.dart';
import 'core/keys/device_keys.dart';
import 'core/storage/key_value_store.dart';
import 'core/storage/vault.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations([DeviceOrientation.portraitUp]);
  runApp(await bootstrap());
}

/// Reads the session and preferences before the first frame — no flash of the wrong
/// screen or language — and returns the app ready to run.
Future<Widget> bootstrap({String apiBaseUrl = AppConfig.apiBaseUrl}) async {
  final vault = Vault(SecureKeyValueStore());
  final keys = PlatformDeviceKeys();
  final api = ApiClient(apiBaseUrl);
  final cid = CidApi(api, keys);
  final session = AppSession(vault, keys, cid);
  await session.load();
  final prefs = Prefs(
    locale: await vault.locale(),
    themeMode: await vault.themeMode(),
    biometric: await vault.biometricUnlock(),
  );
  return ProviderScope(
    overrides: [
      vaultProvider.overrideWithValue(vault),
      deviceKeysProvider.overrideWithValue(keys),
      apiClientProvider.overrideWithValue(api),
      cidApiProvider.overrideWithValue(cid),
      sessionProvider.overrideWithValue(session),
      initialPrefsProvider.overrideWithValue(prefs),
    ],
    child: const YemenIdApp(),
  );
}
