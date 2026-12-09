/// Push registration (spec §6.3). Firebase / APNs are wired in once the accounts exist;
/// until then the app polls its inbox and nothing is registered.
class PushRegistration {
  const PushRegistration(this.provider, this.token);

  /// `FCM` or `APNS`.
  final String provider;
  final String token;
}

abstract class PushService {
  Future<PushRegistration?> register();
}

class NoPushService implements PushService {
  @override
  Future<PushRegistration?> register() async => null;
}
