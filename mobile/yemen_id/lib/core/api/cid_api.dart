import '../crypto/jose.dart';
import '../keys/device_keys.dart';
import 'api_client.dart';
import 'signed_client.dart';

// ------------------------------------------------------------------ models

class EnrollmentStart {
  const EnrollmentStart(this.enrollmentId, this.token, this.expiresAt, this.kind);

  final String enrollmentId;
  final String token;
  final DateTime expiresAt;

  /// `ENROLLMENT` or `DEVICE_CHANGE` (this number already has an active Yemen ID on another phone).
  final String kind;

  bool get isDeviceChange => kind == 'DEVICE_CHANGE';

  static EnrollmentStart fromJson(Map<String, dynamic> j) => EnrollmentStart(
    j['enrollmentId'] as String,
    j['enrollmentToken'] as String,
    DateTime.parse(j['expiresAt'] as String),
    (j['kind'] as String?) ?? 'ENROLLMENT',
  );
}

class DocumentCheck {
  const DocumentCheck(this.result, this.reasons, this.status, this.attemptsLeft);

  /// `PASS`, `FAIL` or `REVIEW`.
  final String result;
  final List<String> reasons;
  final String status;
  final int attemptsLeft;

  static DocumentCheck fromJson(Map<String, dynamic> j) => DocumentCheck(
    j['result'] as String,
    (j['reasons'] as List? ?? const []).cast<String>(),
    j['status'] as String,
    (j['attemptsLeft'] as num).toInt(),
  );
}

class FingerprintCheck {
  const FingerprintCheck(this.result, this.status, this.attemptsLeft);

  /// `MATCH` or `NO_MATCH`.
  final String result;
  final String status;
  final int attemptsLeft;

  static FingerprintCheck fromJson(Map<String, dynamic> j) =>
      FingerprintCheck(j['result'] as String, j['status'] as String, (j['attemptsLeft'] as num).toInt());
}

/// An authenticator secret encrypted to this device (claim, or re-issued after a move).
class IssuedAuthenticator {
  const IssuedAuthenticator(
    this.bindingId,
    this.providerName,
    this.encryptedSecret,
    this.algorithm,
    this.digits,
    this.period,
  );

  final String bindingId;
  final String providerName;
  final String encryptedSecret;
  final String algorithm;
  final int digits;
  final int period;

  static IssuedAuthenticator fromJson(Map<String, dynamic> j) => IssuedAuthenticator(
    j['bindingId'] as String,
    j['providerName'] as String,
    j['encryptedSecret'] as String,
    (j['algorithm'] as String?) ?? 'SHA1',
    (j['digits'] as num?)?.toInt() ?? 6,
    (j['period'] as num?)?.toInt() ?? 30,
  );
}

class DeviceBound {
  const DeviceBound(this.deviceId, this.citizenStatus, this.kind, this.authenticators);

  final String deviceId;
  final String citizenStatus;
  final String kind;
  final List<IssuedAuthenticator> authenticators;

  static DeviceBound fromJson(Map<String, dynamic> j) =>
      DeviceBound(j['deviceId'] as String, j['citizenStatus'] as String, (j['kind'] as String?) ?? 'ENROLLMENT', [
        for (final a in (j['authenticators'] as List? ?? const []))
          IssuedAuthenticator.fromJson(a as Map<String, dynamic>),
      ]);
}

class InboxConsent {
  const InboxConsent(this.id, this.providerName, this.purpose, this.expiresAt);

  final String id;
  final String providerName;
  final String purpose;
  final DateTime expiresAt;
}

class InboxChallenge {
  const InboxChallenge(this.id, this.providerName, this.actionType, this.currentMethod, this.expiresAt);

  final String id;
  final String providerName;
  final String actionType;
  final String currentMethod;
  final DateTime expiresAt;
}

class Inbox {
  const Inbox(this.consents, this.challenges);

  final List<InboxConsent> consents;
  final List<InboxChallenge> challenges;

  bool get isEmpty => consents.isEmpty && challenges.isEmpty;

  static Inbox fromJson(Map<String, dynamic> j) => Inbox(
    [
      for (final c in (j['consents'] as List? ?? const []).cast<Map<String, dynamic>>())
        InboxConsent(
          c['consentId'] as String,
          c['providerName'] as String,
          c['purpose'] as String,
          DateTime.parse(c['expiresAt'] as String),
        ),
    ],
    [
      for (final c in (j['challenges'] as List? ?? const []).cast<Map<String, dynamic>>())
        InboxChallenge(
          c['challengeId'] as String,
          c['providerName'] as String,
          c['actionType'] as String,
          c['currentMethod'] as String,
          DateTime.parse(c['expiresAt'] as String),
        ),
    ],
  );
}

class ConsentView {
  const ConsentView(
    this.id,
    this.providerName,
    this.purpose,
    this.requestedFields,
    this.status,
    this.expiresAt,
    this.displayHash,
    this.attemptsLeft,
  );

  final String id;
  final String providerName;
  final String purpose;
  final List<String> requestedFields;
  final String status;
  final DateTime expiresAt;
  final String displayHash;
  final int attemptsLeft;

  static ConsentView fromJson(Map<String, dynamic> j) => ConsentView(
    j['consentId'] as String,
    j['providerName'] as String,
    j['purpose'] as String,
    (j['requestedFields'] as List? ?? const []).cast<String>(),
    j['status'] as String,
    DateTime.parse(j['expiresAt'] as String),
    j['displayHash'] as String,
    (j['attemptsLeft'] as num?)?.toInt() ?? 0,
  );
}

class ChallengeStep {
  const ChallengeStep(this.order, this.method, this.status);

  final int order;
  final String method;
  final String status;
}

class ChallengeView {
  const ChallengeView(
    this.id,
    this.providerName,
    this.actionType,
    this.display,
    this.steps,
    this.currentMethod,
    this.status,
    this.expiresAt,
    this.displayHash,
    this.attemptsLeft,
  );

  final String id;
  final String providerName;
  final String actionType;
  final Map<String, String> display;
  final List<ChallengeStep> steps;
  final String? currentMethod;
  final String status;
  final DateTime expiresAt;
  final String displayHash;
  final int attemptsLeft;

  static ChallengeView fromJson(Map<String, dynamic> j) => ChallengeView(
    j['challengeId'] as String,
    j['providerName'] as String,
    j['actionType'] as String,
    (j['display'] as Map? ?? const {}).map((k, v) => MapEntry(k as String, '$v')),
    [
      for (final s in (j['steps'] as List? ?? const []).cast<Map<String, dynamic>>())
        ChallengeStep((s['order'] as num).toInt(), s['method'] as String, s['status'] as String),
    ],
    j['currentMethod'] as String?,
    j['status'] as String,
    DateTime.parse(j['expiresAt'] as String),
    j['displayHash'] as String,
    (j['attemptsLeft'] as num?)?.toInt() ?? 0,
  );
}

class DecisionResult {
  const DecisionResult(this.result, this.status, this.currentMethod, this.attemptsLeft);

  /// `APPROVED`, `REJECTED`, `NO_MATCH`, `FAILED`.
  final String result;
  final String status;
  final String? currentMethod;
  final int attemptsLeft;

  static DecisionResult fromJson(Map<String, dynamic> j) => DecisionResult(
    j['result'] as String,
    j['status'] as String,
    j['currentMethod'] as String?,
    (j['attemptsLeft'] as num?)?.toInt() ?? 0,
  );
}

/// One finger, as the SDK hands it over: MOI's format, base64.
class FingerprintCapture {
  const FingerprintCapture(this.fingerPosition, this.imageBase64);

  final int fingerPosition;
  final String imageBase64;

  Map<String, Object> toJson() => {'fingerPosition': fingerPosition, 'image': imageBase64};
}

// ------------------------------------------------------------------- calls

/// The Yemen ID app API (`/app/v1`, spec §6).
class CidApi {
  CidApi(this.api, this.keys);

  final ApiClient api;
  final DeviceKeys keys;
  AppKey? _appKey;
  String? _deviceId;

  set deviceId(String? id) => _deviceId = id;

  SignedClient get _signed {
    final id = _deviceId;
    if (id == null) throw StateError('This phone is not enrolled');
    return SignedClient(api, keys, id);
  }

  Future<AppKey> appKey({bool refresh = false}) async {
    if (_appKey != null && !refresh) return _appKey!;
    return _appKey = AppKey.fromResponse(await api.getJson('/app/v1/crypto/key') as Map<String, dynamic>);
  }

  Future<Map<String, String>> _sealed(Map<String, Object?> payload) async => {
    'encryptedPayload': Jose.encryptForApp(payload, await appKey()),
  };

  // Enrollment (anonymous: attestation + enrollment token).

  Future<EnrollmentStart> startEnrollment(String nationalNumber, {String? attestation}) async =>
      EnrollmentStart.fromJson(
        await api.postJson(
              '/app/v1/enroll/start',
              await _sealed({'nationalNumber': nationalNumber}),
              headers: {'X-App-Attestation': ?attestation},
            )
            as Map<String, dynamic>,
      );

  Future<DocumentCheck> submitDocument(EnrollmentStart e, Map<String, Object?> sdkResult) async =>
      DocumentCheck.fromJson(
        await api.postJson(
              '/app/v1/enroll/${e.enrollmentId}/document',
              await _sealed(sdkResult),
              headers: {'X-Enrollment-Token': e.token},
            )
            as Map<String, dynamic>,
      );

  Future<FingerprintCheck> submitFingerprint(EnrollmentStart e, FingerprintCapture capture) async =>
      FingerprintCheck.fromJson(
        await api.postJson(
              '/app/v1/enroll/${e.enrollmentId}/biometrics',
              await _sealed(capture.toJson()),
              headers: {'X-Enrollment-Token': e.token},
            )
            as Map<String, dynamic>,
      );

  Future<DeviceBound> bindDevice(
    EnrollmentStart e,
    EcPublicJwk key, {
    required String platform,
    String? keyAttestation,
    String? pushProvider,
    String? pushToken,
  }) async {
    final bound = DeviceBound.fromJson(
      await api.postJson(
            '/app/v1/enroll/${e.enrollmentId}/device',
            {
              'publicKeyJwk': key.toJson(),
              'platform': platform,
              'keyAttestation': ?keyAttestation,
              'pushProvider': ?pushProvider,
              'pushToken': ?pushToken,
            },
            headers: {'X-Enrollment-Token': e.token},
          )
          as Map<String, dynamic>,
    );
    _deviceId = bound.deviceId;
    return bound;
  }

  // Signed by the device.

  Future<Inbox> inbox() async => Inbox.fromJson(await _signed.get('/app/v1/inbox') as Map<String, dynamic>);

  Future<ConsentView> consent(String id) async =>
      ConsentView.fromJson(await _signed.get('/app/v1/consents/$id') as Map<String, dynamic>);

  Future<DecisionResult> decideConsent(ConsentView c, {required bool approve, FingerprintCapture? fingerprint}) async {
    final decision = approve ? 'APPROVE' : 'REJECT';
    return DecisionResult.fromJson(
      await _signed.post('/app/v1/consents/${c.id}/decision', {
            'decision': decision,
            'jws': await _decisionJws(c.id, decision, c.displayHash, null),
            if (fingerprint != null) 'fingerprint': await _sealed(fingerprint.toJson()),
          })
          as Map<String, dynamic>,
    );
  }

  Future<ChallengeView> challenge(String id) async =>
      ChallengeView.fromJson(await _signed.get('/app/v1/challenges/$id') as Map<String, dynamic>);

  Future<DecisionResult> decideChallenge(
    ChallengeView c, {
    required bool approve,
    FingerprintCapture? fingerprint,
  }) async {
    final decision = approve ? 'APPROVE' : 'REJECT';
    return DecisionResult.fromJson(
      await _signed.post('/app/v1/challenges/${c.id}/decision', {
            'decision': decision,
            'jws': await _decisionJws(c.id, decision, c.displayHash, c.currentMethod),
            if (fingerprint != null) 'fingerprint': await _sealed(fingerprint.toJson()),
          })
          as Map<String, dynamic>,
    );
  }

  Future<IssuedAuthenticator> claimAuthenticator(String bindingToken) async => IssuedAuthenticator.fromJson(
    await _signed.post('/app/v1/otp-bindings/claim', {'token': bindingToken}) as Map<String, dynamic>,
  );

  Future<void> updatePushToken(String provider, String token) =>
      _signed.put('/app/v1/device/push-token', {'pushProvider': provider, 'pushToken': token});

  /// "What you see is what you sign": the decision, the display hash and the step's method.
  Future<String> _decisionJws(String id, String decision, String displayHash, String? method) => Jose.signEs256(
    {
      'typ': 'cid-decision',
      'id': id,
      'decision': decision,
      'displayHash': displayHash,
      'method': ?method,
      'iat': api.clock.now().millisecondsSinceEpoch ~/ 1000,
    },
    keys.sign,
    kid: _deviceId,
  );
}
