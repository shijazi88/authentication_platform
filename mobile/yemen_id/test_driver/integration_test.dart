import 'dart:convert';
import 'dart:io';

import 'package:integration_test/integration_test_driver.dart';

/// Writes the screenshots the test reports to `SHOT_DIR` (default build/screenshots).
Future<void> main() => integrationDriver(
  responseDataCallback: (data) async {
    final dir = Platform.environment['SHOT_DIR'] ?? 'build/screenshots';
    final shots = (data?['screenshots'] as Map?)?.cast<String, String>() ?? const {};
    for (final e in shots.entries) {
      File('$dir/${e.key}.png')
        ..createSync(recursive: true)
        ..writeAsBytesSync(base64Decode(e.value));
    }
  },
);
