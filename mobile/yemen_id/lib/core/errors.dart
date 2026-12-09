import '../l10n/gen/app_localizations.dart';
import 'api/api_client.dart';

/// What the citizen reads when something fails: plain words, never server jargon.
String errorText(L10n t, Object error) {
  if (error is! ApiException) return t.errorGeneric;
  if (error.isNetwork) return t.errorNetwork;
  return switch (error.errorCode) {
    1502 => t.errorSuspended,
    1509 => t.errorAttempts,
    1510 => t.errorSessionExpired,
    1101 => t.errorUnlinked,
    1507 => t.errorRequestGone,
    1508 => t.errorQrExpired,
    1003 || 1004 => t.errorFingerprintQuality,
    2101 || 2102 || 2103 => t.errorServiceBusy,
    _ => switch (error.status) {
      401 => t.errorUnlinked,
      404 || 410 => t.errorRequestGone,
      409 => t.errorNotAvailable,
      429 => t.errorAttempts,
      503 => t.errorServiceBusy,
      _ => t.errorGeneric,
    },
  };
}
