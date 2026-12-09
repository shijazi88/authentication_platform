// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class L10nEn extends L10n {
  L10nEn([String locale = 'en']) : super(locale);

  @override
  String get appName => 'Yemen ID';

  @override
  String get poweredBy => 'by MOTABIQ';

  @override
  String get tagline => 'Your identity, in your hands';

  @override
  String get welcomeTitle => 'Your national ID, on your phone';

  @override
  String get welcomeBody =>
      'Approve requests from banks and other service providers with your fingerprint — securely, and without paperwork.';

  @override
  String get welcomePoint1 => 'Verified once with your ID card and fingerprint';

  @override
  String get welcomePoint2 => 'You decide what is shared, and with whom';

  @override
  String get welcomePoint3 => 'Confirm payments and sign-ins in seconds';

  @override
  String get getStarted => 'Get started';

  @override
  String get continueLabel => 'Continue';

  @override
  String get cancel => 'Cancel';

  @override
  String get retry => 'Try again';

  @override
  String get done => 'Done';

  @override
  String get back => 'Back';

  @override
  String get close => 'Close';

  @override
  String stepOf(int current, int total) {
    return 'Step $current of $total';
  }

  @override
  String get numberTitle => 'Enter your national number';

  @override
  String get numberBody => 'The 12-digit number on your national ID card.';

  @override
  String get numberLabel => 'National number';

  @override
  String get numberInvalid => 'Enter all 12 digits.';

  @override
  String get moveNotice =>
      'This number already has Yemen ID on another phone. If you continue and verify yourself, it moves to this phone and the other phone stops working.';

  @override
  String get docTitle => 'Scan your ID card';

  @override
  String get docBody =>
      'Place your national ID card on a flat surface in good light. We check that it is genuine and matches your number.';

  @override
  String get docScan => 'Scan ID card';

  @override
  String get docChecking => 'Checking your card…';

  @override
  String get docPassed => 'ID card verified';

  @override
  String get docFailed => 'We couldn\'t verify your card.';

  @override
  String get reasonNUMBER_MISMATCH =>
      'The number on the card doesn\'t match the one you entered.';

  @override
  String get reasonNUMBER_UNREADABLE =>
      'We couldn\'t read the number on the card.';

  @override
  String get reasonDOCUMENT_EXPIRED => 'This card has expired.';

  @override
  String get reasonMRZ_INVALID =>
      'The code on the back of the card couldn\'t be checked.';

  @override
  String get reasonSDK_REJECTED => 'The card couldn\'t be verified as genuine.';

  @override
  String attemptsLeft(int count) {
    return 'Attempts left: $count';
  }

  @override
  String get underReviewTitle => 'We\'re taking a closer look';

  @override
  String get underReviewBody =>
      'Your request needs a quick check by our support team. You don\'t need to do anything now.';

  @override
  String get fpTitle => 'Verify your fingerprint';

  @override
  String get fpBody =>
      'Hold one finger in front of the camera. It is matched with the national registry to confirm it\'s really you.';

  @override
  String get fpCapture => 'Capture fingerprint';

  @override
  String get fpMatching => 'Matching your fingerprint…';

  @override
  String get fpMatched => 'Fingerprint matched';

  @override
  String get fpNoMatch => 'Your fingerprint didn\'t match. Please try again.';

  @override
  String get secureTitle => 'Securing this phone';

  @override
  String get secureBody =>
      'We\'re creating a private key that never leaves this phone. Every approval you give is signed with it.';

  @override
  String get pinCreateTitle => 'Create a 6-digit PIN';

  @override
  String get pinCreateBody => 'You\'ll use it to open Yemen ID.';

  @override
  String get pinConfirmTitle => 'Enter the PIN again';

  @override
  String get pinMismatch => 'The PINs don\'t match. Let\'s start over.';

  @override
  String get doneTitle => 'You\'re all set';

  @override
  String get doneBody => 'Yemen ID is ready on this phone.';

  @override
  String doneMovedBody(int count) {
    return 'Yemen ID has moved to this phone. Authenticators moved: $count';
  }

  @override
  String get openApp => 'Open Yemen ID';

  @override
  String get demoBadge => 'Demo';

  @override
  String get demoNote => 'Demo mode: no real scan or fingerprint is taken.';

  @override
  String get demoMatching => 'Matching finger';

  @override
  String get demoOther => 'Different finger';

  @override
  String get unlockTitle => 'Enter your PIN';

  @override
  String get unlockBiometric => 'Use biometrics';

  @override
  String get unlockReason => 'Unlock Yemen ID';

  @override
  String pinWrong(int count) {
    return 'Wrong PIN. Attempts before a pause: $count';
  }

  @override
  String pinLocked(int seconds) {
    return 'Too many wrong PINs. Try again in $seconds s.';
  }

  @override
  String get navRequests => 'Requests';

  @override
  String get navCodes => 'Codes';

  @override
  String get navSettings => 'Settings';

  @override
  String get requestsTitle => 'Requests';

  @override
  String get requestsEmptyTitle => 'No requests right now';

  @override
  String get requestsEmptyBody =>
      'When a service provider asks for your approval, it appears here.';

  @override
  String get consentRequest => 'Approval request';

  @override
  String get confirmRequest => 'Confirmation request';

  @override
  String expiresIn(String time) {
    return 'Expires in $time';
  }

  @override
  String get expired => 'Expired';

  @override
  String get purposeACCOUNT_OPENING => 'Open an account';

  @override
  String get purposeSERVICE_REGISTRATION => 'Register for a service';

  @override
  String get purposeKYC_UPDATE => 'Update your details';

  @override
  String get actionLOGIN => 'Sign in';

  @override
  String get actionPAYMENT => 'Payment';

  @override
  String get actionPAYMENT_NEW_RECIPIENT => 'Payment to a new recipient';

  @override
  String get actionCREDENTIAL_CHANGE => 'Change PIN or password';

  @override
  String get actionLIMIT_CHANGE => 'Change limits';

  @override
  String get actionPROFILE_CHANGE => 'Change contact details';

  @override
  String get actionOTHER => 'Request';

  @override
  String consentAsks(String provider) {
    return '$provider is asking for your approval';
  }

  @override
  String get consentPurposeLabel => 'Purpose';

  @override
  String get consentWillShare => 'If you approve, they receive';

  @override
  String get fieldIdentity => 'Your verified identity';

  @override
  String get fieldNames => 'Your full name';

  @override
  String get fieldDob => 'Date of birth';

  @override
  String get fieldGender => 'Gender';

  @override
  String get fieldCards => 'ID card details';

  @override
  String get fieldPhoto => 'Photo';

  @override
  String get fieldAddress => 'Address';

  @override
  String get fieldNationalNumber => 'National number';

  @override
  String get fieldDemographics => 'Personal details';

  @override
  String get consentFingerprintNote =>
      'You\'ll confirm with your fingerprint. Nothing is shared if you decline.';

  @override
  String get approve => 'Approve';

  @override
  String get approveWithFingerprint => 'Approve with fingerprint';

  @override
  String get decline => 'Decline';

  @override
  String get declineConfirmTitle => 'Decline this request?';

  @override
  String declineConfirmBody(String provider) {
    return '$provider will be told you declined.';
  }

  @override
  String get approvedTitle => 'Approved';

  @override
  String approvedConsentBody(String provider) {
    return '$provider has received your approval. If they show you a QR code, scan it in Codes.';
  }

  @override
  String approvedChallengeBody(String provider) {
    return '$provider has been told you confirmed.';
  }

  @override
  String get declinedTitle => 'Declined';

  @override
  String get declinedBody => 'Nothing was shared.';

  @override
  String get failedTitle => 'Couldn\'t be confirmed';

  @override
  String get failedBody =>
      'Too many fingerprint attempts. Please contact your service provider.';

  @override
  String challengeAsks(String provider) {
    return '$provider asks you to confirm';
  }

  @override
  String get displayAmount => 'Amount';

  @override
  String get displayRecipientName => 'Recipient';

  @override
  String get displayRecipientAccount => 'Account';

  @override
  String get displayNote => 'Note';

  @override
  String get stepsLabel => 'Steps';

  @override
  String get stepPUSH => 'Approve in the app';

  @override
  String get stepBIOMETRIC => 'Fingerprint';

  @override
  String get stepOTP => 'Code';

  @override
  String otpStepBody(String provider) {
    return 'Give $provider the code from Codes to finish.';
  }

  @override
  String get openCodes => 'Open Codes';

  @override
  String get nextStepFingerprint =>
      'One more step: confirm with your fingerprint.';

  @override
  String get codesTitle => 'Codes';

  @override
  String get codesEmptyTitle => 'No authenticators yet';

  @override
  String get codesEmptyBody =>
      'After you approve a service provider, they may show you a QR code. Scan it here to get sign-in codes.';

  @override
  String get addCode => 'Scan QR code';

  @override
  String get copied => 'Code copied';

  @override
  String newCodeIn(int seconds) {
    return 'New code in $seconds s';
  }

  @override
  String get scanTitle => 'Scan the QR code';

  @override
  String get scanBody =>
      'Point your camera at the QR code your service provider shows you.';

  @override
  String get pasteLink => 'Enter the code instead';

  @override
  String get pasteHint => 'yemenid://bind?…';

  @override
  String get invalidQr => 'This isn\'t a Yemen ID QR code.';

  @override
  String authenticatorAdded(String provider) {
    return 'Authenticator for $provider added';
  }

  @override
  String get settingsTitle => 'Settings';

  @override
  String get language => 'Language';

  @override
  String get languageSystem => 'Phone language';

  @override
  String get english => 'English';

  @override
  String get arabic => 'العربية';

  @override
  String get appearance => 'Appearance';

  @override
  String get themeSystem => 'Automatic';

  @override
  String get themeLight => 'Light';

  @override
  String get themeDark => 'Dark';

  @override
  String get security => 'Security';

  @override
  String get biometricUnlock => 'Unlock with biometrics';

  @override
  String get lockNow => 'Lock now';

  @override
  String get about => 'About';

  @override
  String version(String version) {
    return 'Version $version';
  }

  @override
  String get deviceLabel => 'This phone';

  @override
  String get hardwareKey => 'Key protected by secure hardware';

  @override
  String get softwareKey => 'Key protected by the app';

  @override
  String get serverLabel => 'Server';

  @override
  String get removeTitle => 'Remove Yemen ID from this phone';

  @override
  String get removeBody =>
      'Your key and codes on this phone are deleted. To use Yemen ID again you\'ll need your ID card and fingerprint.';

  @override
  String get remove => 'Remove';

  @override
  String get errorGeneric => 'Something went wrong. Please try again.';

  @override
  String get errorNetwork =>
      'No connection. Check your internet and try again.';

  @override
  String get errorSuspended =>
      'This Yemen ID is suspended. Please contact support.';

  @override
  String get errorAttempts =>
      'Too many attempts. Please try again tomorrow or contact support.';

  @override
  String get errorSessionExpired => 'This took too long. Please start again.';

  @override
  String get errorUnlinked =>
      'This phone is no longer linked to your Yemen ID.';

  @override
  String get errorRequestGone =>
      'This request is no longer waiting for an answer.';

  @override
  String get errorQrExpired =>
      'This QR code has expired or was already used. Ask for a new one.';

  @override
  String get errorFingerprintQuality =>
      'The fingerprint image wasn\'t clear enough. Please try again.';

  @override
  String get errorServiceBusy =>
      'The verification service is busy. Please try again in a moment.';

  @override
  String get errorNotAvailable => 'This step isn\'t available right now.';
}
