import 'package:flutter/foundation.dart';

/// Build-time settings (`--dart-define`).
class AppConfig {
  /// The Motabiq app API. The iOS simulator reaches the Mac as localhost; the Android
  /// emulator needs `--dart-define=API_BASE_URL=http://10.0.2.2:8080`.
  static const apiBaseUrl = String.fromEnvironment(
    'API_BASE_URL',
    defaultValue: kReleaseMode ? 'https://app.motabiq.ai' : 'http://localhost:8080',
  );

  /// The ID-card and fingerprint SDK is not chosen yet: until it is, a demo stands in.
  /// Only for development and test servers — production MOI rejects demo captures.
  static const demoSdk = bool.fromEnvironment('DEMO_SDK', defaultValue: true);

  static const version = '0.1.0';
}
