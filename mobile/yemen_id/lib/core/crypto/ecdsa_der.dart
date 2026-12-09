import 'dart:typed_data';

/// ECDSA signatures come in two shapes: DER (`SEQUENCE { INTEGER r, INTEGER s }`), which
/// platform signers return and the server expects in `CID-Sig`, and the fixed-length
/// `r || s` that JWS (ES256) uses.
Uint8List derToRaw(Uint8List der, {int size = 32}) {
  var i = 0;
  int readLength() {
    var len = der[i++];
    if (len & 0x80 != 0) {
      final n = len & 0x7f;
      len = 0;
      for (var k = 0; k < n; k++) {
        len = (len << 8) | der[i++];
      }
    }
    return len;
  }

  Uint8List readInteger() {
    if (der[i++] != 0x02) throw const FormatException('Expected a DER INTEGER');
    final len = readLength();
    var value = der.sublist(i, i + len);
    i += len;
    var start = 0;
    while (start < value.length - 1 && value[start] == 0) {
      start++;
    }
    value = value.sublist(start);
    if (value.length > size) throw const FormatException('ECDSA component too long');
    return Uint8List(size)..setRange(size - value.length, size, value);
  }

  if (der.isEmpty || der[i++] != 0x30) throw const FormatException('Expected a DER SEQUENCE');
  readLength();
  final r = readInteger();
  final s = readInteger();
  return Uint8List.fromList([...r, ...s]);
}

Uint8List rawToDer(Uint8List raw) {
  final half = raw.length ~/ 2;
  List<int> integer(List<int> v) {
    var start = 0;
    while (start < v.length - 1 && v[start] == 0) {
      start++;
    }
    var body = v.sublist(start);
    if (body.first & 0x80 != 0) body = [0, ...body];
    return [0x02, body.length, ...body];
  }

  final content = [...integer(raw.sublist(0, half)), ...integer(raw.sublist(half))];
  return Uint8List.fromList([0x30, content.length, ...content]);
}
