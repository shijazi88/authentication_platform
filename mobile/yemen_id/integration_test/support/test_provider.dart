// A service provider for tests: set up through the admin API of a dev backend, then
// calling the provider API with its own credentials and encryption certificate.
import 'dart:convert';
import 'dart:typed_data';

import 'package:http/http.dart' as http;
import 'package:pointycastle/asn1.dart';
import 'package:yemen_id/core/crypto/jose.dart';

// The backend's dev-profile bootstrap admin; override with --dart-define for other servers.
const _adminEmail = String.fromEnvironment('CID_ADMIN_EMAIL', defaultValue: 'admin@middleware.local');
const _adminPassword = String.fromEnvironment('CID_ADMIN_PASSWORD', defaultValue: 'admin123');

/// A service provider set up through the admin API, calling the provider API with
/// its own credentials and encryption certificate.
class TestProvider {
  TestProvider(this.base, this.name, this.basicAuth, this.certKid, this.certKey);

  final String base;
  final String name;
  final String basicAuth;
  final String certKid;
  final AppKey certKey; // same JWE shape: RSA-OAEP-256 + A256GCM

  static Future<TestProvider> create(String base) async {
    final login = await providerJson('POST', '$base/admin/auth/login', {
      'email': _adminEmail,
      'password': _adminPassword,
    });
    final admin = {'Authorization': 'Bearer ${login['accessToken']}'};
    final stamp = DateTime.now().millisecondsSinceEpoch;
    const name = 'Example Telecom';
    final tenant = await providerJson('POST', '$base/admin/tenants', {'code': 'E2E_$stamp', 'legalName': name}, admin);
    final tenantId = tenant['id'] as String;
    await providerJson('POST', '$base/admin/tenants/$tenantId/status?status=ACTIVE', null, admin);
    final plan = await providerJson('POST', '$base/admin/plans', {
      'code': 'E2E_PLAN_$stamp',
      'name': 'Yemen ID e2e',
      'baseFeeMinor': 0,
      'currency': 'YER',
    }, admin);
    for (final op in ['consent_open', 'auth_otp', 'auth_push', 'auth_bio']) {
      await providerJson('POST', '$base/admin/plans/${plan['id']}/entitlements', {
        'serviceCode': 'CITIZEN_ID',
        'operationCode': op,
        'unitPriceOverrideMinor': 1000,
      }, admin);
    }
    final today = DateTime.now().toIso8601String().substring(0, 10);
    await providerJson('POST', '$base/admin/subscriptions', {
      'tenantId': tenantId,
      'planId': plan['id'],
      'startDate': today,
    }, admin);
    await providerJson('POST', '$base/admin/wallets/$tenantId/topup', {'amountMinor': 1000000, 'note': 'e2e'}, admin);
    final cred = await providerJson('POST', '$base/admin/tenants/$tenantId/credentials', {'label': 'e2e'}, admin);
    final basic = 'Basic ${base64.encode(utf8.encode('${cred['clientId']}:${cred['clientSecret']}'))}';
    final cert = await providerJson('GET', '$base/api/v1/crypto/certificate', null, {'Authorization': basic});
    final rsa = rsaFromCertificate(cert['certificatePem'] as String);
    return TestProvider(
      base,
      name,
      basic,
      cert['kid'] as String,
      AppKey(kid: cert['kid'] as String, modulus: rsa.$1, exponent: rsa.$2),
    );
  }

  Map<String, String> get _auth => {'Authorization': basicAuth};

  Map<String, String> _sealed(Map<String, Object?> payload) => {
    'encryptedPayload': Jose.encryptForApp(payload, certKey),
  };

  Future<String> createConsent(String number) async =>
      (await providerJson(
            'POST',
            '$base/api/v1/cid/consents',
            _sealed({'nationalNumber': number, 'purpose': 'SERVICE_REGISTRATION'}),
            _auth,
          ))['consentId']
          as String;

  Future<String> qrPayload(String consentId) async =>
      ((await providerJson('GET', '$base/api/v1/cid/consents/$consentId', null, _auth))['authenticator']
              as Map)['qrPayload']
          as String;

  Future<String> verifyCode(String number, String code) async =>
      (await providerJson(
            'POST',
            '$base/api/v1/cid/otp/verify',
            _sealed({'nationalNumber': number, 'code': code}),
            _auth,
          ))['result']
          as String;

  Future<String> createChallenge(String number, String action, {Map<String, String>? display}) async =>
      (await providerJson(
            'POST',
            '$base/api/v1/cid/challenges',
            _sealed({
              'nationalNumber': number,
              'actionType': action,
              'display': display ?? {'amount': '15000', 'currency': 'YER'},
              'reference': 'E2E-1',
            }),
            _auth,
          ))['challengeId']
          as String;

  Future<String> challengeStatus(String id) async =>
      (await providerJson('GET', '$base/api/v1/cid/challenges/$id', null, _auth))['status'] as String;
}

Future<Map<String, dynamic>> providerJson(
  String method,
  String url,
  Object? body, [
  Map<String, String>? headers,
]) async {
  final req = http.Request(method, Uri.parse(url))..headers.addAll({'Accept': 'application/json', ...?headers});
  if (body != null) {
    req.headers['Content-Type'] = 'application/json';
    req.body = jsonEncode(body);
  }
  final res = await http.Response.fromStream(await req.send());
  if (res.statusCode >= 300) throw StateError('$method $url → ${res.statusCode}: ${res.body}');
  return res.body.isEmpty ? {} : jsonDecode(res.body) as Map<String, dynamic>;
}

/// (modulus, exponent) from an X.509 certificate's SubjectPublicKeyInfo.
(BigInt, BigInt) rsaFromCertificate(String pem) {
  final der = base64.decode(pem.replaceAll(RegExp(r'-----[A-Z ]+-----|\s'), ''));
  final cert = ASN1Parser(Uint8List.fromList(der)).nextObject() as ASN1Sequence;
  final tbs = cert.elements![0] as ASN1Sequence;
  final offset = tbs.elements![0].tag == 0xA0 ? 1 : 0; // explicit [0] version
  final spki = tbs.elements![5 + offset] as ASN1Sequence;
  final bits = spki.elements![1] as ASN1BitString;
  final rsa = ASN1Parser(Uint8List.fromList(bits.stringValues!)).nextObject() as ASN1Sequence;
  return ((rsa.elements![0] as ASN1Integer).integer!, (rsa.elements![1] as ASN1Integer).integer!);
}
