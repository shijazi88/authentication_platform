import '../api/cid_api.dart';

/// The vendor SDK for the ID card and the contactless fingerprint (spec §7). The vendor
/// is not chosen yet: [DemoIdentitySdk] stands in until it is. The real one plugs in
/// here — the app calls nothing else.
abstract class IdentitySdk {
  bool get isDemo;

  /// The SDK's document result, sent as is to `enroll/{id}/document`:
  /// `sdkVerdict`, `ocrNationalNumber`, `ocrName`, `ocrDob`, `expiryDate`, `mrzValid`, `tamperScore`.
  Future<Map<String, Object?>> scanDocument({required String expectedNumber});

  /// One finger, already in MOI's format (500 ppi greyscale WSQ/PNG), best quality first.
  Future<FingerprintCapture> captureFingerprint({bool simulateMatch = true});
}

/// Stand-in for development and test servers.
class DemoIdentitySdk implements IdentitySdk {
  /// base64("GOOD"): the dev MOI stand-in answers MATCH; base64("BAD"): NO_MATCH.
  static const matching = 'R09PRA==';
  static const different = 'QkFE';

  @override
  bool get isDemo => true;

  @override
  Future<Map<String, Object?>> scanDocument({required String expectedNumber}) async {
    await Future<void>.delayed(const Duration(milliseconds: 1600));
    return {
      'sdkVerdict': 'PASS',
      'ocrNationalNumber': expectedNumber,
      'ocrName': 'محمد علي الحسني',
      'ocrDob': '1990-01-01',
      'expiryDate': '2031-05-01',
      'mrzValid': true,
    };
  }

  @override
  Future<FingerprintCapture> captureFingerprint({bool simulateMatch = true}) async {
    await Future<void>.delayed(const Duration(milliseconds: 1200));
    return FingerprintCapture(2, simulateMatch ? matching : different);
  }
}
