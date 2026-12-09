import 'package:flutter/foundation.dart';

import '../core/api/cid_api.dart';
import '../core/keys/device_keys.dart';
import '../core/storage/vault.dart';

enum SessionStage {
  /// Not enrolled on this phone.
  welcome,

  /// Enrolled, but the app PIN is not set yet (the app was closed mid-setup).
  needsPin,
  locked,
  unlocked,
}

/// Where the app is: drives the router's redirects.
class AppSession extends ChangeNotifier {
  AppSession(this.vault, this.keys, this.cid);

  final Vault vault;
  final DeviceKeys keys;
  final CidApi cid;

  SessionStage stage = SessionStage.welcome;
  String? deviceId;
  String? numberLast4;
  DateTime? _hiddenAt;

  /// Locks again after this long in the background.
  static const autoLockAfter = Duration(seconds: 60);

  Future<void> load() async {
    deviceId = await vault.deviceId();
    numberLast4 = await vault.numberLast4();
    cid.deviceId = deviceId;
    stage = deviceId == null
        ? SessionStage.welcome
        : (await vault.hasPin() ? SessionStage.locked : SessionStage.needsPin);
    notifyListeners();
  }

  /// The new device is bound: from here on requests are signed with its key.
  Future<void> enrolled({required String deviceId, required String nationalNumber}) async {
    await vault.saveEnrollment(deviceId: deviceId, nationalNumber: nationalNumber);
    this.deviceId = deviceId;
    numberLast4 = nationalNumber.substring(nationalNumber.length - 4);
    cid.deviceId = deviceId;
    // Stage stays as is until the PIN is set, so the enrollment screen keeps the user.
  }

  void unlock() {
    stage = SessionStage.unlocked;
    notifyListeners();
  }

  void lock() {
    if (stage != SessionStage.unlocked) return;
    stage = SessionStage.locked;
    notifyListeners();
  }

  void hidden() => _hiddenAt = DateTime.now();

  void shown() {
    final at = _hiddenAt;
    _hiddenAt = null;
    if (at != null && DateTime.now().difference(at) > autoLockAfter) lock();
  }

  /// Forgets this phone's Yemen ID: key, codes, PIN, everything.
  Future<void> removeFromPhone() async {
    try {
      await keys.delete();
    } catch (_) {
      // no key: nothing to delete
    }
    await vault.wipe();
    deviceId = null;
    numberLast4 = null;
    cid.deviceId = null;
    stage = SessionStage.welcome;
    notifyListeners();
  }
}
