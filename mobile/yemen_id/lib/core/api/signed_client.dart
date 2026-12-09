import 'dart:convert';

import 'package:crypto/crypto.dart' as c;

import '../crypto/bytes.dart';
import '../keys/device_keys.dart';
import 'api_client.dart';

/// Device-signed requests (`CID-Sig`, spec §6.2):
/// `METHOD \n PATH[?QUERY] \n ts \n nonce \n hex(sha256(body))`, ECDSA P-256 / SHA-256, DER, base64url.
class SignedClient {
  SignedClient(this.api, this.keys, this.deviceId);

  final ApiClient api;
  final DeviceKeys keys;
  final String deviceId;

  Future<dynamic> get(String path) => send('GET', path);

  Future<dynamic> post(String path, Object? body) => send('POST', path, json: body);

  Future<dynamic> put(String path, Object? body) => send('PUT', path, json: body);

  Future<dynamic> send(String method, String path, {Object? json}) async {
    final bytes = json == null ? const <int>[] : utf8.encode(jsonEncode(json));
    final ts = api.clock.now().millisecondsSinceEpoch ~/ 1000;
    final nonce = _uuid4();
    final signed = '$method\n$path\n$ts\n$nonce\n${c.sha256.convert(bytes)}';
    final sig = await keys.sign(utf8Bytes(signed));
    final auth = 'CID-Sig keyId=$deviceId, ts=$ts, nonce=$nonce, sig=${b64url(sig)}';
    return api.send(method, path, body: json == null ? null : bytes, headers: {'Authorization': auth});
  }

  static String _uuid4() {
    final b = randomBytes(16);
    b[6] = (b[6] & 0x0f) | 0x40;
    b[8] = (b[8] & 0x3f) | 0x80;
    final h = hex(b);
    return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}';
  }
}
