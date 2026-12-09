import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:pointycastle/export.dart';
import 'package:yemen_id/core/crypto/aes.dart';
import 'package:yemen_id/core/crypto/bytes.dart';
import 'package:yemen_id/core/crypto/ecdsa_der.dart';
import 'package:yemen_id/core/crypto/jose.dart';
import 'package:yemen_id/core/crypto/totp.dart';
import 'package:yemen_id/core/keys/device_keys.dart';
import 'package:yemen_id/core/storage/key_value_store.dart';

Uint8List _hex(String h) =>
    Uint8List.fromList([for (var i = 0; i < h.length; i += 2) int.parse(h.substring(i, i + 2), radix: 16)]);

void main() {
  test('AES key wrap matches RFC 3394 §4.6 (256-bit KEK, 256-bit key)', () {
    final kek = _hex('000102030405060708090A0B0C0D0E0F101112131415161718191A1B1C1D1E1F');
    final key = _hex('00112233445566778899AABBCCDDEEFF000102030405060708090A0B0C0D0E0F');
    final wrapped = aesKeyWrap(kek, key);
    expect(
      hex(wrapped).toUpperCase(),
      '28C9F404C4B810F4CBCCB35CFB87F8263F5786E2D80ED326CBC7F0E71A99F43BFB988B9B7A02DD21',
    );
    expect(aesKeyUnwrap(kek, wrapped), key);
    expect(() => aesKeyUnwrap(randomBytes(32), wrapped), throwsFormatException);
  });

  test('TOTP matches RFC 6238 (SHA-1)', () {
    final secret = Uint8List.fromList(ascii.encode('12345678901234567890'));
    expect(Totp.code(secret, DateTime.fromMillisecondsSinceEpoch(59 * 1000, isUtc: true), digits: 8), '94287082');
    expect(
      Totp.code(secret, DateTime.fromMillisecondsSinceEpoch(1111111109 * 1000, isUtc: true), digits: 8),
      '07081804',
    );
    expect(Totp.base32Decode('GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ'), secret);
  });

  test('DER and r||s signatures convert both ways', () {
    final raw = Uint8List.fromList([0, ...List.filled(31, 0x81), 0x7f, ...List.filled(31, 0x02)]);
    expect(derToRaw(rawToDer(raw)), raw);
  });

  test('a software device key signs ES256 JWS that verifies, and ECDH-ES secrets open', () async {
    final keys = SoftwareDeviceKeys(MemoryKeyValueStore());
    final pub = await keys.create();
    final params = ECDomainParameters('secp256r1');
    final q = params.curve.createPoint(bytesToBigInt(pub.x), bytesToBigInt(pub.y));

    final jws = await Jose.signEs256({'typ': 'cid-decision', 'id': 'x'}, keys.sign, kid: 'device-1');
    final parts = jws.split('.');
    final raw = b64urlDecode(parts[2]);
    final verifier = ECDSASigner(SHA256Digest())..init(false, PublicKeyParameter(ECPublicKey(q, params)));
    expect(
      verifier.verifySignature(
        Uint8List.fromList(ascii.encode('${parts[0]}.${parts[1]}')),
        ECSignature(bytesToBigInt(raw.sublist(0, 32)), bytesToBigInt(raw.sublist(32))),
      ),
      isTrue,
    );

    // Encrypt to the device as the server does (ECDH-ES+A256KW, A256GCM), then open it.
    final eph = (ECKeyGenerator()..init(ParametersWithRandom(ECKeyGeneratorParameters(params), secureRandom())))
        .generateKeyPair();
    final ephPub = eph.publicKey as ECPublicKey;
    final z = bigIntToBytes(
      (ECDHBasicAgreement()..init(eph.privateKey as ECPrivateKey)).calculateAgreement(ECPublicKey(q, params)),
      32,
    );
    final header = b64url(
      utf8Bytes(
        jsonEncode({
          'alg': 'ECDH-ES+A256KW',
          'enc': 'A256GCM',
          'kid': 'device-1',
          'epk': EcPublicJwk(
            bigIntToBytes(ephPub.Q!.x!.toBigInteger()!, 32),
            bigIntToBytes(ephPub.Q!.y!.toBigInteger()!, 32),
          ).toJson(),
        }),
      ),
    );
    final kek = Jose.concatKdf(z, 'ECDH-ES+A256KW', apu: Uint8List(0), apv: Uint8List(0));
    final cek = randomBytes(32);
    final iv = randomBytes(12);
    final sealed = aesGcmEncrypt(
      cek,
      iv,
      utf8Bytes('{"secret":"JBSWY3DPEHPK3PXP"}'),
      Uint8List.fromList(ascii.encode(header)),
    );
    final jwe = [
      header,
      b64url(aesKeyWrap(kek, cek)),
      b64url(iv),
      b64url(sealed.ciphertext),
      b64url(sealed.tag),
    ].join('.');

    final opened = await Jose.decryptToDevice(jwe, keys.agree);
    expect(opened['secret'], 'JBSWY3DPEHPK3PXP');
  });

  test('a payload encrypted for the app key opens with the matching RSA private key', () {
    final gen = RSAKeyGenerator()
      ..init(ParametersWithRandom(RSAKeyGeneratorParameters(BigInt.from(65537), 2048, 64), secureRandom()));
    final pair = gen.generateKeyPair();
    final pub = pair.publicKey as RSAPublicKey;
    final jwe = Jose.encryptForApp({
      'nationalNumber': '123456789012',
    }, AppKey(kid: 'k1', modulus: pub.modulus!, exponent: pub.exponent!));
    final p = jwe.split('.');
    final rsa = OAEPEncoding.withSHA256(RSAEngine())
      ..init(false, PrivateKeyParameter<RSAPrivateKey>(pair.privateKey as RSAPrivateKey));
    final cek = rsa.process(b64urlDecode(p[1]));
    final plain = aesGcmDecrypt(
      cek,
      b64urlDecode(p[2]),
      b64urlDecode(p[3]),
      b64urlDecode(p[4]),
      Uint8List.fromList(ascii.encode(p[0])),
    );
    expect(jsonDecode(utf8.decode(plain)), {'nationalNumber': '123456789012'});
    expect(jsonDecode(utf8.decode(b64urlDecode(p[0]))), {'alg': 'RSA-OAEP-256', 'enc': 'A256GCM', 'kid': 'k1'});
  });
}
