import 'dart:typed_data';

import 'package:crypto/crypto.dart' as c;

/// RFC 6238 time-based codes, as the server checks them (SHA-1, 6 digits, 30 s).
class Totp {
  static String code(Uint8List secret, DateTime now, {int digits = 6, int period = 30, String algorithm = 'SHA1'}) {
    final counter = now.millisecondsSinceEpoch ~/ 1000 ~/ period;
    final msg = ByteData(8)..setUint64(0, counter);
    final hash = switch (algorithm.toUpperCase()) {
      'SHA256' => c.Hmac(c.sha256, secret),
      'SHA512' => c.Hmac(c.sha512, secret),
      _ => c.Hmac(c.sha1, secret),
    };
    final mac = hash.convert(msg.buffer.asUint8List()).bytes;
    final offset = mac[mac.length - 1] & 0x0f;
    final binary =
        ((mac[offset] & 0x7f) << 24) |
        ((mac[offset + 1] & 0xff) << 16) |
        ((mac[offset + 2] & 0xff) << 8) |
        (mac[offset + 3] & 0xff);
    var mod = 1;
    for (var i = 0; i < digits; i++) {
      mod *= 10;
    }
    return (binary % mod).toString().padLeft(digits, '0');
  }

  /// Seconds until the next code.
  static int secondsLeft(DateTime now, {int period = 30}) => period - (now.millisecondsSinceEpoch ~/ 1000) % period;

  static Uint8List base32Decode(String input) {
    const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
    final clean = input.toUpperCase().replaceAll(RegExp(r'[\s=]'), '');
    final out = BytesBuilder();
    var buffer = 0;
    var bits = 0;
    for (final ch in clean.split('')) {
      final v = alphabet.indexOf(ch);
      if (v < 0) throw FormatException('Not base32: $ch');
      buffer = (buffer << 5) | v;
      bits += 5;
      if (bits >= 8) {
        out.addByte((buffer >> (bits - 8)) & 0xff);
        bits -= 8;
      }
    }
    return out.toBytes();
  }
}
