import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';

import 'package:pointycastle/export.dart';

/// Base64url without padding, as JOSE uses it.
String b64url(List<int> bytes) => base64Url.encode(bytes).replaceAll('=', '');

Uint8List b64urlDecode(String s) => base64Url.decode(base64Url.normalize(s));

Uint8List utf8Bytes(String s) => Uint8List.fromList(utf8.encode(s));

/// Unsigned big-endian bytes of [value], left-padded to [length].
Uint8List bigIntToBytes(BigInt value, int length) {
  final out = Uint8List(length);
  var v = value;
  for (var i = length - 1; i >= 0; i--) {
    out[i] = (v & _byteMask).toInt();
    v = v >> 8;
  }
  if (v != BigInt.zero) throw ArgumentError('Value does not fit in $length bytes');
  return out;
}

BigInt bytesToBigInt(List<int> bytes) {
  var r = BigInt.zero;
  for (final b in bytes) {
    r = (r << 8) | BigInt.from(b);
  }
  return r;
}

final _byteMask = BigInt.from(0xff);

Uint8List sha256(List<int> data) => SHA256Digest().process(Uint8List.fromList(data));

String hex(List<int> bytes) => bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join();

/// A Fortuna generator seeded from the platform's secure random source.
SecureRandom secureRandom() {
  final seed = Random.secure();
  final fortuna = FortunaRandom()
    ..seed(KeyParameter(Uint8List.fromList(List<int>.generate(32, (_) => seed.nextInt(256)))));
  return fortuna;
}

Uint8List randomBytes(int n) {
  final r = Random.secure();
  return Uint8List.fromList(List<int>.generate(n, (_) => r.nextInt(256)));
}

/// Constant-time comparison.
bool bytesEqual(List<int> a, List<int> b) {
  if (a.length != b.length) return false;
  var diff = 0;
  for (var i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff == 0;
}
