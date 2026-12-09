import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'app_localizations_ar.dart';
import 'app_localizations_en.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of L10n
/// returned by `L10n.of(context)`.
///
/// Applications need to include `L10n.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'gen/app_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: L10n.localizationsDelegates,
///   supportedLocales: L10n.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the L10n.supportedLocales
/// property.
abstract class L10n {
  L10n(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static L10n of(BuildContext context) {
    return Localizations.of<L10n>(context, L10n)!;
  }

  static const LocalizationsDelegate<L10n> delegate = _L10nDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('ar'),
    Locale('en'),
  ];

  /// No description provided for @appName.
  ///
  /// In en, this message translates to:
  /// **'Yemen ID'**
  String get appName;

  /// No description provided for @poweredBy.
  ///
  /// In en, this message translates to:
  /// **'by MOTABIQ'**
  String get poweredBy;

  /// No description provided for @tagline.
  ///
  /// In en, this message translates to:
  /// **'Your identity, in your hands'**
  String get tagline;

  /// No description provided for @welcomeTitle.
  ///
  /// In en, this message translates to:
  /// **'Your national ID, on your phone'**
  String get welcomeTitle;

  /// No description provided for @welcomeBody.
  ///
  /// In en, this message translates to:
  /// **'Approve requests from banks and other service providers with your fingerprint — securely, and without paperwork.'**
  String get welcomeBody;

  /// No description provided for @welcomePoint1.
  ///
  /// In en, this message translates to:
  /// **'Verified once with your ID card and fingerprint'**
  String get welcomePoint1;

  /// No description provided for @welcomePoint2.
  ///
  /// In en, this message translates to:
  /// **'You decide what is shared, and with whom'**
  String get welcomePoint2;

  /// No description provided for @welcomePoint3.
  ///
  /// In en, this message translates to:
  /// **'Confirm payments and sign-ins in seconds'**
  String get welcomePoint3;

  /// No description provided for @getStarted.
  ///
  /// In en, this message translates to:
  /// **'Get started'**
  String get getStarted;

  /// No description provided for @continueLabel.
  ///
  /// In en, this message translates to:
  /// **'Continue'**
  String get continueLabel;

  /// No description provided for @cancel.
  ///
  /// In en, this message translates to:
  /// **'Cancel'**
  String get cancel;

  /// No description provided for @retry.
  ///
  /// In en, this message translates to:
  /// **'Try again'**
  String get retry;

  /// No description provided for @done.
  ///
  /// In en, this message translates to:
  /// **'Done'**
  String get done;

  /// No description provided for @back.
  ///
  /// In en, this message translates to:
  /// **'Back'**
  String get back;

  /// No description provided for @close.
  ///
  /// In en, this message translates to:
  /// **'Close'**
  String get close;

  /// No description provided for @stepOf.
  ///
  /// In en, this message translates to:
  /// **'Step {current} of {total}'**
  String stepOf(int current, int total);

  /// No description provided for @numberTitle.
  ///
  /// In en, this message translates to:
  /// **'Enter your national number'**
  String get numberTitle;

  /// No description provided for @numberBody.
  ///
  /// In en, this message translates to:
  /// **'The 12-digit number on your national ID card.'**
  String get numberBody;

  /// No description provided for @numberLabel.
  ///
  /// In en, this message translates to:
  /// **'National number'**
  String get numberLabel;

  /// No description provided for @numberInvalid.
  ///
  /// In en, this message translates to:
  /// **'Enter all 12 digits.'**
  String get numberInvalid;

  /// No description provided for @moveNotice.
  ///
  /// In en, this message translates to:
  /// **'This number already has Yemen ID on another phone. If you continue and verify yourself, it moves to this phone and the other phone stops working.'**
  String get moveNotice;

  /// No description provided for @docTitle.
  ///
  /// In en, this message translates to:
  /// **'Scan your ID card'**
  String get docTitle;

  /// No description provided for @docBody.
  ///
  /// In en, this message translates to:
  /// **'Place your national ID card on a flat surface in good light. We check that it is genuine and matches your number.'**
  String get docBody;

  /// No description provided for @docScan.
  ///
  /// In en, this message translates to:
  /// **'Scan ID card'**
  String get docScan;

  /// No description provided for @docChecking.
  ///
  /// In en, this message translates to:
  /// **'Checking your card…'**
  String get docChecking;

  /// No description provided for @docPassed.
  ///
  /// In en, this message translates to:
  /// **'ID card verified'**
  String get docPassed;

  /// No description provided for @docFailed.
  ///
  /// In en, this message translates to:
  /// **'We couldn\'t verify your card.'**
  String get docFailed;

  /// No description provided for @reasonNUMBER_MISMATCH.
  ///
  /// In en, this message translates to:
  /// **'The number on the card doesn\'t match the one you entered.'**
  String get reasonNUMBER_MISMATCH;

  /// No description provided for @reasonNUMBER_UNREADABLE.
  ///
  /// In en, this message translates to:
  /// **'We couldn\'t read the number on the card.'**
  String get reasonNUMBER_UNREADABLE;

  /// No description provided for @reasonDOCUMENT_EXPIRED.
  ///
  /// In en, this message translates to:
  /// **'This card has expired.'**
  String get reasonDOCUMENT_EXPIRED;

  /// No description provided for @reasonMRZ_INVALID.
  ///
  /// In en, this message translates to:
  /// **'The code on the back of the card couldn\'t be checked.'**
  String get reasonMRZ_INVALID;

  /// No description provided for @reasonSDK_REJECTED.
  ///
  /// In en, this message translates to:
  /// **'The card couldn\'t be verified as genuine.'**
  String get reasonSDK_REJECTED;

  /// No description provided for @attemptsLeft.
  ///
  /// In en, this message translates to:
  /// **'Attempts left: {count}'**
  String attemptsLeft(int count);

  /// No description provided for @underReviewTitle.
  ///
  /// In en, this message translates to:
  /// **'We\'re taking a closer look'**
  String get underReviewTitle;

  /// No description provided for @underReviewBody.
  ///
  /// In en, this message translates to:
  /// **'Your request needs a quick check by our support team. You don\'t need to do anything now.'**
  String get underReviewBody;

  /// No description provided for @fpTitle.
  ///
  /// In en, this message translates to:
  /// **'Verify your fingerprint'**
  String get fpTitle;

  /// No description provided for @fpBody.
  ///
  /// In en, this message translates to:
  /// **'Hold one finger in front of the camera. It is matched with the national registry to confirm it\'s really you.'**
  String get fpBody;

  /// No description provided for @fpCapture.
  ///
  /// In en, this message translates to:
  /// **'Capture fingerprint'**
  String get fpCapture;

  /// No description provided for @fpMatching.
  ///
  /// In en, this message translates to:
  /// **'Matching your fingerprint…'**
  String get fpMatching;

  /// No description provided for @fpMatched.
  ///
  /// In en, this message translates to:
  /// **'Fingerprint matched'**
  String get fpMatched;

  /// No description provided for @fpNoMatch.
  ///
  /// In en, this message translates to:
  /// **'Your fingerprint didn\'t match. Please try again.'**
  String get fpNoMatch;

  /// No description provided for @secureTitle.
  ///
  /// In en, this message translates to:
  /// **'Securing this phone'**
  String get secureTitle;

  /// No description provided for @secureBody.
  ///
  /// In en, this message translates to:
  /// **'We\'re creating a private key that never leaves this phone. Every approval you give is signed with it.'**
  String get secureBody;

  /// No description provided for @pinCreateTitle.
  ///
  /// In en, this message translates to:
  /// **'Create a 6-digit PIN'**
  String get pinCreateTitle;

  /// No description provided for @pinCreateBody.
  ///
  /// In en, this message translates to:
  /// **'You\'ll use it to open Yemen ID.'**
  String get pinCreateBody;

  /// No description provided for @pinConfirmTitle.
  ///
  /// In en, this message translates to:
  /// **'Enter the PIN again'**
  String get pinConfirmTitle;

  /// No description provided for @pinMismatch.
  ///
  /// In en, this message translates to:
  /// **'The PINs don\'t match. Let\'s start over.'**
  String get pinMismatch;

  /// No description provided for @doneTitle.
  ///
  /// In en, this message translates to:
  /// **'You\'re all set'**
  String get doneTitle;

  /// No description provided for @doneBody.
  ///
  /// In en, this message translates to:
  /// **'Yemen ID is ready on this phone.'**
  String get doneBody;

  /// No description provided for @doneMovedBody.
  ///
  /// In en, this message translates to:
  /// **'Yemen ID has moved to this phone. Authenticators moved: {count}'**
  String doneMovedBody(int count);

  /// No description provided for @openApp.
  ///
  /// In en, this message translates to:
  /// **'Open Yemen ID'**
  String get openApp;

  /// No description provided for @demoBadge.
  ///
  /// In en, this message translates to:
  /// **'Demo'**
  String get demoBadge;

  /// No description provided for @demoNote.
  ///
  /// In en, this message translates to:
  /// **'Demo mode: no real scan or fingerprint is taken.'**
  String get demoNote;

  /// No description provided for @demoMatching.
  ///
  /// In en, this message translates to:
  /// **'Matching finger'**
  String get demoMatching;

  /// No description provided for @demoOther.
  ///
  /// In en, this message translates to:
  /// **'Different finger'**
  String get demoOther;

  /// No description provided for @unlockTitle.
  ///
  /// In en, this message translates to:
  /// **'Enter your PIN'**
  String get unlockTitle;

  /// No description provided for @unlockBiometric.
  ///
  /// In en, this message translates to:
  /// **'Use biometrics'**
  String get unlockBiometric;

  /// No description provided for @unlockReason.
  ///
  /// In en, this message translates to:
  /// **'Unlock Yemen ID'**
  String get unlockReason;

  /// No description provided for @pinWrong.
  ///
  /// In en, this message translates to:
  /// **'Wrong PIN. Attempts before a pause: {count}'**
  String pinWrong(int count);

  /// No description provided for @pinLocked.
  ///
  /// In en, this message translates to:
  /// **'Too many wrong PINs. Try again in {seconds} s.'**
  String pinLocked(int seconds);

  /// No description provided for @navRequests.
  ///
  /// In en, this message translates to:
  /// **'Requests'**
  String get navRequests;

  /// No description provided for @navCodes.
  ///
  /// In en, this message translates to:
  /// **'Codes'**
  String get navCodes;

  /// No description provided for @navSettings.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get navSettings;

  /// No description provided for @requestsTitle.
  ///
  /// In en, this message translates to:
  /// **'Requests'**
  String get requestsTitle;

  /// No description provided for @requestsEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No requests right now'**
  String get requestsEmptyTitle;

  /// No description provided for @requestsEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'When a service provider asks for your approval, it appears here.'**
  String get requestsEmptyBody;

  /// No description provided for @consentRequest.
  ///
  /// In en, this message translates to:
  /// **'Approval request'**
  String get consentRequest;

  /// No description provided for @confirmRequest.
  ///
  /// In en, this message translates to:
  /// **'Confirmation request'**
  String get confirmRequest;

  /// No description provided for @expiresIn.
  ///
  /// In en, this message translates to:
  /// **'Expires in {time}'**
  String expiresIn(String time);

  /// No description provided for @expired.
  ///
  /// In en, this message translates to:
  /// **'Expired'**
  String get expired;

  /// No description provided for @purposeACCOUNT_OPENING.
  ///
  /// In en, this message translates to:
  /// **'Open an account'**
  String get purposeACCOUNT_OPENING;

  /// No description provided for @purposeSERVICE_REGISTRATION.
  ///
  /// In en, this message translates to:
  /// **'Register for a service'**
  String get purposeSERVICE_REGISTRATION;

  /// No description provided for @purposeKYC_UPDATE.
  ///
  /// In en, this message translates to:
  /// **'Update your details'**
  String get purposeKYC_UPDATE;

  /// No description provided for @actionLOGIN.
  ///
  /// In en, this message translates to:
  /// **'Sign in'**
  String get actionLOGIN;

  /// No description provided for @actionPAYMENT.
  ///
  /// In en, this message translates to:
  /// **'Payment'**
  String get actionPAYMENT;

  /// No description provided for @actionPAYMENT_NEW_RECIPIENT.
  ///
  /// In en, this message translates to:
  /// **'Payment to a new recipient'**
  String get actionPAYMENT_NEW_RECIPIENT;

  /// No description provided for @actionCREDENTIAL_CHANGE.
  ///
  /// In en, this message translates to:
  /// **'Change PIN or password'**
  String get actionCREDENTIAL_CHANGE;

  /// No description provided for @actionLIMIT_CHANGE.
  ///
  /// In en, this message translates to:
  /// **'Change limits'**
  String get actionLIMIT_CHANGE;

  /// No description provided for @actionPROFILE_CHANGE.
  ///
  /// In en, this message translates to:
  /// **'Change contact details'**
  String get actionPROFILE_CHANGE;

  /// No description provided for @actionOTHER.
  ///
  /// In en, this message translates to:
  /// **'Request'**
  String get actionOTHER;

  /// No description provided for @consentAsks.
  ///
  /// In en, this message translates to:
  /// **'{provider} is asking for your approval'**
  String consentAsks(String provider);

  /// No description provided for @consentPurposeLabel.
  ///
  /// In en, this message translates to:
  /// **'Purpose'**
  String get consentPurposeLabel;

  /// No description provided for @consentWillShare.
  ///
  /// In en, this message translates to:
  /// **'If you approve, they receive'**
  String get consentWillShare;

  /// No description provided for @fieldIdentity.
  ///
  /// In en, this message translates to:
  /// **'Your verified identity'**
  String get fieldIdentity;

  /// No description provided for @fieldNames.
  ///
  /// In en, this message translates to:
  /// **'Your full name'**
  String get fieldNames;

  /// No description provided for @fieldDob.
  ///
  /// In en, this message translates to:
  /// **'Date of birth'**
  String get fieldDob;

  /// No description provided for @fieldGender.
  ///
  /// In en, this message translates to:
  /// **'Gender'**
  String get fieldGender;

  /// No description provided for @fieldCards.
  ///
  /// In en, this message translates to:
  /// **'ID card details'**
  String get fieldCards;

  /// No description provided for @fieldPhoto.
  ///
  /// In en, this message translates to:
  /// **'Photo'**
  String get fieldPhoto;

  /// No description provided for @fieldAddress.
  ///
  /// In en, this message translates to:
  /// **'Address'**
  String get fieldAddress;

  /// No description provided for @fieldNationalNumber.
  ///
  /// In en, this message translates to:
  /// **'National number'**
  String get fieldNationalNumber;

  /// No description provided for @fieldDemographics.
  ///
  /// In en, this message translates to:
  /// **'Personal details'**
  String get fieldDemographics;

  /// No description provided for @consentFingerprintNote.
  ///
  /// In en, this message translates to:
  /// **'You\'ll confirm with your fingerprint. Nothing is shared if you decline.'**
  String get consentFingerprintNote;

  /// No description provided for @approve.
  ///
  /// In en, this message translates to:
  /// **'Approve'**
  String get approve;

  /// No description provided for @approveWithFingerprint.
  ///
  /// In en, this message translates to:
  /// **'Approve with fingerprint'**
  String get approveWithFingerprint;

  /// No description provided for @decline.
  ///
  /// In en, this message translates to:
  /// **'Decline'**
  String get decline;

  /// No description provided for @declineConfirmTitle.
  ///
  /// In en, this message translates to:
  /// **'Decline this request?'**
  String get declineConfirmTitle;

  /// No description provided for @declineConfirmBody.
  ///
  /// In en, this message translates to:
  /// **'{provider} will be told you declined.'**
  String declineConfirmBody(String provider);

  /// No description provided for @approvedTitle.
  ///
  /// In en, this message translates to:
  /// **'Approved'**
  String get approvedTitle;

  /// No description provided for @approvedConsentBody.
  ///
  /// In en, this message translates to:
  /// **'{provider} has received your approval. If they show you a QR code, scan it in Codes.'**
  String approvedConsentBody(String provider);

  /// No description provided for @approvedChallengeBody.
  ///
  /// In en, this message translates to:
  /// **'{provider} has been told you confirmed.'**
  String approvedChallengeBody(String provider);

  /// No description provided for @declinedTitle.
  ///
  /// In en, this message translates to:
  /// **'Declined'**
  String get declinedTitle;

  /// No description provided for @declinedBody.
  ///
  /// In en, this message translates to:
  /// **'Nothing was shared.'**
  String get declinedBody;

  /// No description provided for @failedTitle.
  ///
  /// In en, this message translates to:
  /// **'Couldn\'t be confirmed'**
  String get failedTitle;

  /// No description provided for @failedBody.
  ///
  /// In en, this message translates to:
  /// **'Too many fingerprint attempts. Please contact your service provider.'**
  String get failedBody;

  /// No description provided for @challengeAsks.
  ///
  /// In en, this message translates to:
  /// **'{provider} asks you to confirm'**
  String challengeAsks(String provider);

  /// No description provided for @displayAmount.
  ///
  /// In en, this message translates to:
  /// **'Amount'**
  String get displayAmount;

  /// No description provided for @displayRecipientName.
  ///
  /// In en, this message translates to:
  /// **'Recipient'**
  String get displayRecipientName;

  /// No description provided for @displayRecipientAccount.
  ///
  /// In en, this message translates to:
  /// **'Account'**
  String get displayRecipientAccount;

  /// No description provided for @displayNote.
  ///
  /// In en, this message translates to:
  /// **'Note'**
  String get displayNote;

  /// No description provided for @stepsLabel.
  ///
  /// In en, this message translates to:
  /// **'Steps'**
  String get stepsLabel;

  /// No description provided for @stepPUSH.
  ///
  /// In en, this message translates to:
  /// **'Approve in the app'**
  String get stepPUSH;

  /// No description provided for @stepBIOMETRIC.
  ///
  /// In en, this message translates to:
  /// **'Fingerprint'**
  String get stepBIOMETRIC;

  /// No description provided for @stepOTP.
  ///
  /// In en, this message translates to:
  /// **'Code'**
  String get stepOTP;

  /// No description provided for @otpStepBody.
  ///
  /// In en, this message translates to:
  /// **'Give {provider} the code from Codes to finish.'**
  String otpStepBody(String provider);

  /// No description provided for @openCodes.
  ///
  /// In en, this message translates to:
  /// **'Open Codes'**
  String get openCodes;

  /// No description provided for @nextStepFingerprint.
  ///
  /// In en, this message translates to:
  /// **'One more step: confirm with your fingerprint.'**
  String get nextStepFingerprint;

  /// No description provided for @codesTitle.
  ///
  /// In en, this message translates to:
  /// **'Codes'**
  String get codesTitle;

  /// No description provided for @codesEmptyTitle.
  ///
  /// In en, this message translates to:
  /// **'No authenticators yet'**
  String get codesEmptyTitle;

  /// No description provided for @codesEmptyBody.
  ///
  /// In en, this message translates to:
  /// **'After you approve a service provider, they may show you a QR code. Scan it here to get sign-in codes.'**
  String get codesEmptyBody;

  /// No description provided for @addCode.
  ///
  /// In en, this message translates to:
  /// **'Scan QR code'**
  String get addCode;

  /// No description provided for @copied.
  ///
  /// In en, this message translates to:
  /// **'Code copied'**
  String get copied;

  /// No description provided for @newCodeIn.
  ///
  /// In en, this message translates to:
  /// **'New code in {seconds} s'**
  String newCodeIn(int seconds);

  /// No description provided for @scanTitle.
  ///
  /// In en, this message translates to:
  /// **'Scan the QR code'**
  String get scanTitle;

  /// No description provided for @scanBody.
  ///
  /// In en, this message translates to:
  /// **'Point your camera at the QR code your service provider shows you.'**
  String get scanBody;

  /// No description provided for @pasteLink.
  ///
  /// In en, this message translates to:
  /// **'Enter the code instead'**
  String get pasteLink;

  /// No description provided for @pasteHint.
  ///
  /// In en, this message translates to:
  /// **'yemenid://bind?…'**
  String get pasteHint;

  /// No description provided for @invalidQr.
  ///
  /// In en, this message translates to:
  /// **'This isn\'t a Yemen ID QR code.'**
  String get invalidQr;

  /// No description provided for @authenticatorAdded.
  ///
  /// In en, this message translates to:
  /// **'Authenticator for {provider} added'**
  String authenticatorAdded(String provider);

  /// No description provided for @settingsTitle.
  ///
  /// In en, this message translates to:
  /// **'Settings'**
  String get settingsTitle;

  /// No description provided for @language.
  ///
  /// In en, this message translates to:
  /// **'Language'**
  String get language;

  /// No description provided for @languageSystem.
  ///
  /// In en, this message translates to:
  /// **'Phone language'**
  String get languageSystem;

  /// No description provided for @english.
  ///
  /// In en, this message translates to:
  /// **'English'**
  String get english;

  /// No description provided for @arabic.
  ///
  /// In en, this message translates to:
  /// **'العربية'**
  String get arabic;

  /// No description provided for @appearance.
  ///
  /// In en, this message translates to:
  /// **'Appearance'**
  String get appearance;

  /// No description provided for @themeSystem.
  ///
  /// In en, this message translates to:
  /// **'Automatic'**
  String get themeSystem;

  /// No description provided for @themeLight.
  ///
  /// In en, this message translates to:
  /// **'Light'**
  String get themeLight;

  /// No description provided for @themeDark.
  ///
  /// In en, this message translates to:
  /// **'Dark'**
  String get themeDark;

  /// No description provided for @security.
  ///
  /// In en, this message translates to:
  /// **'Security'**
  String get security;

  /// No description provided for @biometricUnlock.
  ///
  /// In en, this message translates to:
  /// **'Unlock with biometrics'**
  String get biometricUnlock;

  /// No description provided for @lockNow.
  ///
  /// In en, this message translates to:
  /// **'Lock now'**
  String get lockNow;

  /// No description provided for @about.
  ///
  /// In en, this message translates to:
  /// **'About'**
  String get about;

  /// No description provided for @version.
  ///
  /// In en, this message translates to:
  /// **'Version {version}'**
  String version(String version);

  /// No description provided for @deviceLabel.
  ///
  /// In en, this message translates to:
  /// **'This phone'**
  String get deviceLabel;

  /// No description provided for @hardwareKey.
  ///
  /// In en, this message translates to:
  /// **'Key protected by secure hardware'**
  String get hardwareKey;

  /// No description provided for @softwareKey.
  ///
  /// In en, this message translates to:
  /// **'Key protected by the app'**
  String get softwareKey;

  /// No description provided for @serverLabel.
  ///
  /// In en, this message translates to:
  /// **'Server'**
  String get serverLabel;

  /// No description provided for @removeTitle.
  ///
  /// In en, this message translates to:
  /// **'Remove Yemen ID from this phone'**
  String get removeTitle;

  /// No description provided for @removeBody.
  ///
  /// In en, this message translates to:
  /// **'Your key and codes on this phone are deleted. To use Yemen ID again you\'ll need your ID card and fingerprint.'**
  String get removeBody;

  /// No description provided for @remove.
  ///
  /// In en, this message translates to:
  /// **'Remove'**
  String get remove;

  /// No description provided for @errorGeneric.
  ///
  /// In en, this message translates to:
  /// **'Something went wrong. Please try again.'**
  String get errorGeneric;

  /// No description provided for @errorNetwork.
  ///
  /// In en, this message translates to:
  /// **'No connection. Check your internet and try again.'**
  String get errorNetwork;

  /// No description provided for @errorSuspended.
  ///
  /// In en, this message translates to:
  /// **'This Yemen ID is suspended. Please contact support.'**
  String get errorSuspended;

  /// No description provided for @errorAttempts.
  ///
  /// In en, this message translates to:
  /// **'Too many attempts. Please try again tomorrow or contact support.'**
  String get errorAttempts;

  /// No description provided for @errorSessionExpired.
  ///
  /// In en, this message translates to:
  /// **'This took too long. Please start again.'**
  String get errorSessionExpired;

  /// No description provided for @errorUnlinked.
  ///
  /// In en, this message translates to:
  /// **'This phone is no longer linked to your Yemen ID.'**
  String get errorUnlinked;

  /// No description provided for @errorRequestGone.
  ///
  /// In en, this message translates to:
  /// **'This request is no longer waiting for an answer.'**
  String get errorRequestGone;

  /// No description provided for @errorQrExpired.
  ///
  /// In en, this message translates to:
  /// **'This QR code has expired or was already used. Ask for a new one.'**
  String get errorQrExpired;

  /// No description provided for @errorFingerprintQuality.
  ///
  /// In en, this message translates to:
  /// **'The fingerprint image wasn\'t clear enough. Please try again.'**
  String get errorFingerprintQuality;

  /// No description provided for @errorServiceBusy.
  ///
  /// In en, this message translates to:
  /// **'The verification service is busy. Please try again in a moment.'**
  String get errorServiceBusy;

  /// No description provided for @errorNotAvailable.
  ///
  /// In en, this message translates to:
  /// **'This step isn\'t available right now.'**
  String get errorNotAvailable;
}

class _L10nDelegate extends LocalizationsDelegate<L10n> {
  const _L10nDelegate();

  @override
  Future<L10n> load(Locale locale) {
    return SynchronousFuture<L10n>(lookupL10n(locale));
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['ar', 'en'].contains(locale.languageCode);

  @override
  bool shouldReload(_L10nDelegate old) => false;
}

L10n lookupL10n(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'ar':
      return L10nAr();
    case 'en':
      return L10nEn();
  }

  throw FlutterError(
    'L10n.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
