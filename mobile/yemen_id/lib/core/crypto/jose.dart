import 'dart:convert';
import 'dart:typed_data';

import 'package:pointycastle/export.dart';

import 'aes.dart';
import 'bytes.dart';
import 'ecdsa_der.dart';

/// A P-256 public key as JWK coordinates.
class EcPublicJwk {
  const EcPublicJwk(this.x, this.y);

  /// 32-byte big-endian coordinates.
  final Uint8List x;
  final Uint8List y;

  Map<String, Object> toJson() => {'kty': 'EC', 'crv': 'P-256', 'x': b64url(x), 'y': b64url(y)};

  static EcPublicJwk fromJson(Map<String, dynamic> jwk) {
    if (jwk['kty'] != 'EC' || jwk['crv'] != 'P-256') throw const FormatException('Expected an EC P-256 key');
    return EcPublicJwk(b64urlDecode(jwk['x'] as String), b64urlDecode(jwk['y'] as String));
  }
}

/// The platform's RSA key the app encrypts PII to (`GET /app/v1/crypto/key`).
class AppKey {
  const AppKey({required this.kid, required this.modulus, required this.exponent});

  final String kid;
  final BigInt modulus;
  final BigInt exponent;

  static AppKey fromResponse(Map<String, dynamic> body) {
    final jwk = body['jwk'] as Map<String, dynamic>;
    if (body['alg'] != 'RSA-OAEP-256' || body['enc'] != 'A256GCM' || jwk['kty'] != 'RSA') {
      throw const FormatException('Unexpected app key algorithm');
    }
    return AppKey(
      kid: (body['kid'] ?? jwk['kid']) as String,
      modulus: bytesToBigInt(b64urlDecode(jwk['n'] as String)),
      exponent: bytesToBigInt(b64urlDecode(jwk['e'] as String)),
    );
  }
}

/// JWE compact serialization pieces the app needs. Only the algorithms the
/// server uses are supported; anything else is refused.
class Jose {
  /// RSA-OAEP-256 + A256GCM to the platform's app key — how PII leaves the phone.
  static String encryptForApp(Map<String, Object?> payload, AppKey key) {
    final header = b64url(utf8Bytes(jsonEncode({'alg': 'RSA-OAEP-256', 'enc': 'A256GCM', 'kid': key.kid})));
    final cek = randomBytes(32);
    final iv = randomBytes(12);
    final sealed = aesGcmEncrypt(cek, iv, utf8Bytes(jsonEncode(payload)), Uint8List.fromList(ascii.encode(header)));
    final rsa = OAEPEncoding.withSHA256(RSAEngine())
      ..init(
        true,
        ParametersWithRandom(PublicKeyParameter<RSAPublicKey>(RSAPublicKey(key.modulus, key.exponent)), secureRandom()),
      );
    final encryptedKey = rsa.process(cek);
    return [header, b64url(encryptedKey), b64url(iv), b64url(sealed.ciphertext), b64url(sealed.tag)].join('.');
  }

  /// Opens an `ECDH-ES+A256KW` / `A256GCM` JWE sent to this device (an authenticator
  /// secret). [agree] runs ECDH with the device's private key against the sender's
  /// ephemeral key and returns the shared secret Z; the key never leaves its store.
  static Future<Map<String, dynamic>> decryptToDevice(
    String compact,
    Future<Uint8List> Function(EcPublicJwk ephemeral) agree,
  ) async {
    final parts = compact.split('.');
    if (parts.length != 5) throw const FormatException('Not a compact JWE');
    final header = jsonDecode(utf8.decode(b64urlDecode(parts[0]))) as Map<String, dynamic>;
    final alg = header['alg'];
    if (alg != 'ECDH-ES+A256KW' || header['enc'] != 'A256GCM') {
      throw FormatException('Unsupported JWE: $alg / ${header['enc']}');
    }
    final epk = EcPublicJwk.fromJson(header['epk'] as Map<String, dynamic>);
    final z = await agree(epk);
    final kek = concatKdf(
      z,
      alg as String,
      apu: header['apu'] == null ? Uint8List(0) : b64urlDecode(header['apu'] as String),
      apv: header['apv'] == null ? Uint8List(0) : b64urlDecode(header['apv'] as String),
    );
    final cek = aesKeyUnwrap(kek, b64urlDecode(parts[1]));
    final plain = aesGcmDecrypt(
      cek,
      b64urlDecode(parts[2]),
      b64urlDecode(parts[3]),
      b64urlDecode(parts[4]),
      Uint8List.fromList(ascii.encode(parts[0])),
    );
    return jsonDecode(utf8.decode(plain)) as Map<String, dynamic>;
  }

  /// Concat KDF (NIST SP 800-56A) as JWA §4.6.2 uses it, for a 256-bit key.
  static Uint8List concatKdf(Uint8List z, String algorithmId, {required Uint8List apu, required Uint8List apv}) {
    Uint8List lengthPrefixed(List<int> data) =>
        Uint8List.fromList([...(ByteData(4)..setUint32(0, data.length)).buffer.asUint8List(), ...data]);
    final otherInfo = [
      ...lengthPrefixed(ascii.encode(algorithmId)),
      ...lengthPrefixed(apu),
      ...lengthPrefixed(apv),
      ...(ByteData(4)..setUint32(0, 256)).buffer.asUint8List(),
    ];
    return sha256([0, 0, 0, 1, ...z, ...otherInfo]);
  }

  /// A compact ES256 JWS. [signDer] signs with the device key and returns DER, which is
  /// converted to the `r || s` form JWS requires.
  static Future<String> signEs256(
    Map<String, Object?> payload,
    Future<Uint8List> Function(Uint8List data) signDer, {
    String? kid,
  }) async {
    final header = b64url(utf8Bytes(jsonEncode({'alg': 'ES256', 'kid': ?kid})));
    final body = b64url(utf8Bytes(jsonEncode(payload)));
    final signingInput = Uint8List.fromList(ascii.encode('$header.$body'));
    final raw = derToRaw(await signDer(signingInput));
    return '$header.$body.${b64url(raw)}';
  }
}
