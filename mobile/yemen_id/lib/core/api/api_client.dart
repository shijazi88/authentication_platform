import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:http/http.dart' as http;

/// An error answer from the server (`{errorCode, error, message}`), or no answer at all.
class ApiException implements Exception {
  const ApiException({required this.status, this.errorCode, this.error, this.message});

  /// HTTP status; 0 when the server could not be reached.
  final int status;
  final int? errorCode;
  final String? error;
  final String? message;

  bool get isNetwork => status == 0;

  @override
  String toString() => 'ApiException($status, $errorCode, $error, $message)';
}

/// The phone's clock may be wrong; signed requests and codes must use the server's.
/// The offset is learned from each response's `Date` header.
class ServerClock {
  Duration _offset = Duration.zero;

  DateTime now() => DateTime.now().add(_offset);

  void observe(String? dateHeader) {
    if (dateHeader == null) return;
    try {
      final server = HttpDate.parse(dateHeader);
      final offset = server.difference(DateTime.now());
      // Date has one-second resolution: only correct clocks that are clearly off.
      _offset = offset.abs() > const Duration(seconds: 2) ? offset : Duration.zero;
    } catch (_) {
      // ignore a malformed header
    }
  }
}

class ApiClient {
  ApiClient(this.baseUrl, {http.Client? client, ServerClock? clock})
    : _http = client ?? http.Client(),
      clock = clock ?? ServerClock();

  final String baseUrl;
  final http.Client _http;
  final ServerClock clock;
  static const _timeout = Duration(seconds: 100); // a fingerprint check can take a while at MOI

  Future<dynamic> getJson(String path, {Map<String, String>? headers}) => send('GET', path, headers: headers);

  Future<dynamic> postJson(String path, Object? body, {Map<String, String>? headers}) =>
      send('POST', path, body: body == null ? null : utf8.encode(jsonEncode(body)), headers: headers);

  /// Sends [body] exactly as given (signed requests hash these bytes).
  Future<dynamic> send(String method, String path, {List<int>? body, Map<String, String>? headers}) async {
    final request = http.Request(method, Uri.parse('$baseUrl$path'))
      ..headers.addAll({'Accept': 'application/json', ...?headers});
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.bodyBytes = Uint8List.fromList(body);
    }
    http.Response response;
    try {
      response = await http.Response.fromStream(await _http.send(request).timeout(_timeout));
    } on TimeoutException {
      throw const ApiException(status: 0, error: 'TIMEOUT');
    } on SocketException {
      throw const ApiException(status: 0, error: 'NETWORK');
    } on http.ClientException {
      throw const ApiException(status: 0, error: 'NETWORK');
    }
    clock.observe(response.headers['date']);
    final text = utf8.decode(response.bodyBytes);
    final decoded = text.isEmpty ? null : _tryJson(text);
    if (response.statusCode >= 200 && response.statusCode < 300) return decoded;
    final err = decoded is Map<String, dynamic> ? decoded : const <String, dynamic>{};
    throw ApiException(
      status: response.statusCode,
      errorCode: (err['errorCode'] as num?)?.toInt(),
      error: err['error'] as String?,
      message: err['message'] as String?,
    );
  }

  static Object? _tryJson(String text) {
    try {
      return jsonDecode(text);
    } catch (_) {
      return text;
    }
  }
}
