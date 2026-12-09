import 'dart:typed_data';

import 'package:pointycastle/export.dart';

import 'bytes.dart';

/// AES-256-GCM with a 128-bit tag. Returns ciphertext and tag separately, as JWE carries them.
({Uint8List ciphertext, Uint8List tag}) aesGcmEncrypt(Uint8List key, Uint8List iv, Uint8List plaintext, Uint8List aad) {
  final cipher = GCMBlockCipher(AESEngine())..init(true, AEADParameters(KeyParameter(key), 128, iv, aad));
  final out = cipher.process(plaintext);
  return (ciphertext: out.sublist(0, out.length - 16), tag: out.sublist(out.length - 16));
}

Uint8List aesGcmDecrypt(Uint8List key, Uint8List iv, Uint8List ciphertext, Uint8List tag, Uint8List aad) {
  final cipher = GCMBlockCipher(AESEngine())..init(false, AEADParameters(KeyParameter(key), 128, iv, aad));
  return cipher.process(Uint8List.fromList([...ciphertext, ...tag]));
}

final _defaultIv = Uint8List.fromList(List<int>.filled(8, 0xA6));

/// AES Key Wrap (RFC 3394), used by `ECDH-ES+A256KW`.
Uint8List aesKeyWrap(Uint8List kek, Uint8List keyData) {
  final n = keyData.length ~/ 8;
  var a = Uint8List.fromList(_defaultIv);
  final r = List<Uint8List>.generate(n, (i) => keyData.sublist(8 * i, 8 * i + 8));
  final aes = AESEngine()..init(true, KeyParameter(kek));
  for (var j = 0; j <= 5; j++) {
    for (var i = 1; i <= n; i++) {
      final b = Uint8List(16)
        ..setRange(0, 8, a)
        ..setRange(8, 16, r[i - 1]);
      final out = Uint8List(16);
      aes.processBlock(b, 0, out, 0);
      a = _xorCounter(out.sublist(0, 8), n * j + i);
      r[i - 1] = out.sublist(8, 16);
    }
  }
  return Uint8List.fromList([...a, for (final block in r) ...block]);
}

Uint8List aesKeyUnwrap(Uint8List kek, Uint8List wrapped) {
  if (wrapped.length % 8 != 0 || wrapped.length < 24) throw const FormatException('Bad wrapped key length');
  final n = wrapped.length ~/ 8 - 1;
  var a = wrapped.sublist(0, 8);
  final r = List<Uint8List>.generate(n, (i) => wrapped.sublist(8 * (i + 1), 8 * (i + 2)));
  final aes = AESEngine()..init(false, KeyParameter(kek));
  for (var j = 5; j >= 0; j--) {
    for (var i = n; i >= 1; i--) {
      final b = Uint8List(16)
        ..setRange(0, 8, _xorCounter(a, n * j + i))
        ..setRange(8, 16, r[i - 1]);
      final out = Uint8List(16);
      aes.processBlock(b, 0, out, 0);
      a = out.sublist(0, 8);
      r[i - 1] = out.sublist(8, 16);
    }
  }
  if (!bytesEqual(a, _defaultIv)) throw const FormatException('Key unwrap integrity check failed');
  return Uint8List.fromList([for (final block in r) ...block]);
}

Uint8List _xorCounter(Uint8List a, int t) {
  final out = Uint8List.fromList(a);
  for (var k = 0; k < 8; k++) {
    out[7 - k] ^= (t >> (8 * k)) & 0xff;
  }
  return out;
}
