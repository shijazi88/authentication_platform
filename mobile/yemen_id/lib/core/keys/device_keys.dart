import 'package:flutter/services.dart';
import 'package:pointycastle/export.dart';

import '../crypto/bytes.dart';
import '../crypto/ecdsa_der.dart';
import '../crypto/jose.dart';
import '../storage/key_value_store.dart';

/// The device key: a P-256 key pair created at enrollment. It signs every request
/// and decision, and receives authenticator secrets (ECDH). On phones it lives in
/// the Secure Enclave / Android Keystore and never leaves it.
abstract class DeviceKeys {
  /// Creates a new key, replacing any previous one, and returns its public part.
  Future<EcPublicJwk> create();

  Future<EcPublicJwk?> publicKey();

  /// SHA-256 with ECDSA over [data]; DER-encoded.
  Future<Uint8List> sign(Uint8List data);

  /// ECDH with [peer]; returns the 32-byte shared secret Z.
  Future<Uint8List> agree(EcPublicJwk peer);

  Future<void> delete();

  /// True when the private key is held by secure hardware.
  Future<bool> isHardwareBacked();
}

/// Secure Enclave (iOS) / Android Keystore, through the app's own platform channel.
class PlatformDeviceKeys implements DeviceKeys {
  static const _channel = MethodChannel('ai.motabiq.yemenid/device_keys');

  @override
  Future<EcPublicJwk> create() async => _jwk((await _channel.invokeMapMethod<String, Object?>('create'))!);

  @override
  Future<EcPublicJwk?> publicKey() async {
    final m = await _channel.invokeMapMethod<String, Object?>('publicKey');
    return m == null ? null : _jwk(m);
  }

  @override
  Future<Uint8List> sign(Uint8List data) async => (await _channel.invokeMethod<Uint8List>('sign', {'data': data}))!;

  @override
  Future<Uint8List> agree(EcPublicJwk peer) async =>
      (await _channel.invokeMethod<Uint8List>('agree', {'x': peer.x, 'y': peer.y}))!;

  @override
  Future<void> delete() => _channel.invokeMethod<void>('delete');

  @override
  Future<bool> isHardwareBacked() async => (await _channel.invokeMethod<bool>('isHardwareBacked')) ?? false;

  static EcPublicJwk _jwk(Map<String, Object?> m) => EcPublicJwk(m['x']! as Uint8List, m['y']! as Uint8List);
}

/// A software key in [store] — for tests, host-side end-to-end runs and the simulator
/// fallback. Never used for a real enrollment on a phone.
class SoftwareDeviceKeys implements DeviceKeys {
  SoftwareDeviceKeys(this.store);

  final KeyValueStore store;
  static const _key = 'device_key.d';
  static final _params = ECDomainParameters('secp256r1');

  @override
  Future<EcPublicJwk> create() async {
    final gen = ECKeyGenerator()..init(ParametersWithRandom(ECKeyGeneratorParameters(_params), secureRandom()));
    final pair = gen.generateKeyPair();
    final d = (pair.privateKey as ECPrivateKey).d!;
    await store.write(_key, d.toRadixString(16));
    return _publicOf(d);
  }

  @override
  Future<EcPublicJwk?> publicKey() async {
    final d = await _d();
    return d == null ? null : _publicOf(d);
  }

  @override
  Future<Uint8List> sign(Uint8List data) async {
    final d = await _require();
    final signer = ECDSASigner(SHA256Digest(), HMac(SHA256Digest(), 64))
      ..init(true, PrivateKeyParameter<ECPrivateKey>(ECPrivateKey(d, _params)));
    final sig = signer.generateSignature(data) as ECSignature;
    return rawToDer(Uint8List.fromList([...bigIntToBytes(sig.r, 32), ...bigIntToBytes(sig.s, 32)]));
  }

  @override
  Future<Uint8List> agree(EcPublicJwk peer) async {
    final d = await _require();
    final point = _params.curve.createPoint(bytesToBigInt(peer.x), bytesToBigInt(peer.y));
    final agreement = ECDHBasicAgreement()..init(ECPrivateKey(d, _params));
    return bigIntToBytes(agreement.calculateAgreement(ECPublicKey(point, _params)), 32);
  }

  @override
  Future<void> delete() => store.delete(_key);

  @override
  Future<bool> isHardwareBacked() async => false;

  Future<BigInt?> _d() async {
    final v = await store.read(_key);
    return v == null ? null : BigInt.parse(v, radix: 16);
  }

  Future<BigInt> _require() async => (await _d()) ?? (throw StateError('No device key'));

  static EcPublicJwk _publicOf(BigInt d) {
    final q = (_params.G * d)!;
    return EcPublicJwk(bigIntToBytes(q.x!.toBigInteger()!, 32), bigIntToBytes(q.y!.toBigInteger()!, 32));
  }
}
