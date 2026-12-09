// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'app_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Arabic (`ar`).
class L10nAr extends L10n {
  L10nAr([String locale = 'ar']) : super(locale);

  @override
  String get appName => 'الهوية اليمنية';

  @override
  String get poweredBy => 'بتقنية مُطابِق';

  @override
  String get tagline => 'هويتك بين يديك';

  @override
  String get welcomeTitle => 'هويتك الوطنية على هاتفك';

  @override
  String get welcomeBody =>
      'وافق على طلبات البنوك وجهات الخدمة الأخرى ببصمتك — بأمان ودون أوراق.';

  @override
  String get welcomePoint1 => 'تحقق لمرة واحدة ببطاقتك الشخصية وبصمتك';

  @override
  String get welcomePoint2 => 'أنت تقرر ما يُشارك ومع من';

  @override
  String get welcomePoint3 => 'أكّد المدفوعات وتسجيل الدخول في ثوانٍ';

  @override
  String get getStarted => 'ابدأ الآن';

  @override
  String get continueLabel => 'متابعة';

  @override
  String get cancel => 'إلغاء';

  @override
  String get retry => 'حاول مرة أخرى';

  @override
  String get done => 'تم';

  @override
  String get back => 'رجوع';

  @override
  String get close => 'إغلاق';

  @override
  String stepOf(int current, int total) {
    return 'الخطوة $current من $total';
  }

  @override
  String get numberTitle => 'أدخل رقمك الوطني';

  @override
  String get numberBody => 'الرقم المكوّن من 12 خانة على بطاقتك الشخصية.';

  @override
  String get numberLabel => 'الرقم الوطني';

  @override
  String get numberInvalid => 'أدخل الخانات الـ 12 كاملة.';

  @override
  String get moveNotice =>
      'هذا الرقم مسجّل في الهوية اليمنية على هاتف آخر. إذا تابعت وأكملت التحقق، تنتقل الهوية إلى هذا الهاتف ويتوقف الهاتف الآخر عن العمل.';

  @override
  String get docTitle => 'امسح بطاقتك الشخصية';

  @override
  String get docBody =>
      'ضع بطاقتك على سطح مستوٍ في إضاءة جيدة. نتحقق من أنها أصلية ومطابقة لرقمك.';

  @override
  String get docScan => 'مسح البطاقة';

  @override
  String get docChecking => 'جارٍ فحص بطاقتك…';

  @override
  String get docPassed => 'تم التحقق من البطاقة';

  @override
  String get docFailed => 'تعذّر التحقق من بطاقتك.';

  @override
  String get reasonNUMBER_MISMATCH =>
      'الرقم على البطاقة لا يطابق الرقم الذي أدخلته.';

  @override
  String get reasonNUMBER_UNREADABLE => 'تعذّرت قراءة الرقم على البطاقة.';

  @override
  String get reasonDOCUMENT_EXPIRED => 'انتهت صلاحية هذه البطاقة.';

  @override
  String get reasonMRZ_INVALID => 'تعذّر التحقق من الرمز على ظهر البطاقة.';

  @override
  String get reasonSDK_REJECTED => 'تعذّر التأكد من أن البطاقة أصلية.';

  @override
  String attemptsLeft(int count) {
    return 'المحاولات المتبقية: $count';
  }

  @override
  String get underReviewTitle => 'نراجع طلبك';

  @override
  String get underReviewBody =>
      'يحتاج طلبك إلى مراجعة سريعة من فريق الدعم. لا يلزمك فعل شيء الآن.';

  @override
  String get fpTitle => 'تحقق ببصمتك';

  @override
  String get fpBody =>
      'ضع إصبعًا واحدًا أمام الكاميرا. تُطابق بصمتك مع السجل الوطني للتأكد من أنك أنت.';

  @override
  String get fpCapture => 'التقاط البصمة';

  @override
  String get fpMatching => 'جارٍ مطابقة بصمتك…';

  @override
  String get fpMatched => 'تطابقت البصمة';

  @override
  String get fpNoMatch => 'لم تتطابق بصمتك. يُرجى المحاولة مرة أخرى.';

  @override
  String get secureTitle => 'تأمين هذا الهاتف';

  @override
  String get secureBody =>
      'ننشئ مفتاحًا خاصًا لا يغادر هذا الهاتف أبدًا، وتُوقَّع به كل موافقة تمنحها.';

  @override
  String get pinCreateTitle => 'أنشئ رمزًا من 6 أرقام';

  @override
  String get pinCreateBody => 'ستستخدمه لفتح تطبيق الهوية اليمنية.';

  @override
  String get pinConfirmTitle => 'أدخل الرمز مرة أخرى';

  @override
  String get pinMismatch => 'الرمزان غير متطابقين. لنبدأ من جديد.';

  @override
  String get doneTitle => 'كل شيء جاهز';

  @override
  String get doneBody => 'الهوية اليمنية جاهزة على هذا الهاتف.';

  @override
  String doneMovedBody(int count) {
    return 'انتقلت الهوية اليمنية إلى هذا الهاتف. أدوات التحقق المنقولة: $count';
  }

  @override
  String get openApp => 'افتح الهوية اليمنية';

  @override
  String get demoBadge => 'تجريبي';

  @override
  String get demoNote => 'الوضع التجريبي: لا يُلتقط مسح أو بصمة حقيقية.';

  @override
  String get demoMatching => 'إصبع مطابق';

  @override
  String get demoOther => 'إصبع مختلف';

  @override
  String get unlockTitle => 'أدخل رمزك';

  @override
  String get unlockBiometric => 'استخدم البصمة أو الوجه';

  @override
  String get unlockReason => 'افتح الهوية اليمنية';

  @override
  String pinWrong(int count) {
    return 'رمز خاطئ. المحاولات قبل الإيقاف المؤقت: $count';
  }

  @override
  String pinLocked(int seconds) {
    return 'محاولات خاطئة كثيرة. حاول بعد $seconds ثانية.';
  }

  @override
  String get navRequests => 'الطلبات';

  @override
  String get navCodes => 'الرموز';

  @override
  String get navSettings => 'الإعدادات';

  @override
  String get requestsTitle => 'الطلبات';

  @override
  String get requestsEmptyTitle => 'لا توجد طلبات حاليًا';

  @override
  String get requestsEmptyBody =>
      'عندما تطلب جهة خدمة موافقتك، يظهر الطلب هنا.';

  @override
  String get consentRequest => 'طلب موافقة';

  @override
  String get confirmRequest => 'طلب تأكيد';

  @override
  String expiresIn(String time) {
    return 'ينتهي خلال $time';
  }

  @override
  String get expired => 'انتهت المهلة';

  @override
  String get purposeACCOUNT_OPENING => 'فتح حساب';

  @override
  String get purposeSERVICE_REGISTRATION => 'التسجيل في خدمة';

  @override
  String get purposeKYC_UPDATE => 'تحديث بياناتك';

  @override
  String get actionLOGIN => 'تسجيل الدخول';

  @override
  String get actionPAYMENT => 'دفع';

  @override
  String get actionPAYMENT_NEW_RECIPIENT => 'دفع إلى مستفيد جديد';

  @override
  String get actionCREDENTIAL_CHANGE => 'تغيير الرمز السري أو كلمة المرور';

  @override
  String get actionLIMIT_CHANGE => 'تغيير الحدود';

  @override
  String get actionPROFILE_CHANGE => 'تغيير بيانات التواصل';

  @override
  String get actionOTHER => 'طلب';

  @override
  String consentAsks(String provider) {
    return '$provider تطلب موافقتك';
  }

  @override
  String get consentPurposeLabel => 'الغرض';

  @override
  String get consentWillShare => 'إذا وافقت، يحصلون على';

  @override
  String get fieldIdentity => 'هويتك الموثّقة';

  @override
  String get fieldNames => 'اسمك الكامل';

  @override
  String get fieldDob => 'تاريخ الميلاد';

  @override
  String get fieldGender => 'الجنس';

  @override
  String get fieldCards => 'بيانات البطاقة الشخصية';

  @override
  String get fieldPhoto => 'الصورة';

  @override
  String get fieldAddress => 'العنوان';

  @override
  String get fieldNationalNumber => 'الرقم الوطني';

  @override
  String get fieldDemographics => 'البيانات الشخصية';

  @override
  String get consentFingerprintNote =>
      'ستؤكد ببصمتك. لا يُشارك أي شيء إذا رفضت.';

  @override
  String get approve => 'موافقة';

  @override
  String get approveWithFingerprint => 'الموافقة بالبصمة';

  @override
  String get decline => 'رفض';

  @override
  String get declineConfirmTitle => 'رفض هذا الطلب؟';

  @override
  String declineConfirmBody(String provider) {
    return 'سيتم إبلاغ $provider بأنك رفضت.';
  }

  @override
  String get approvedTitle => 'تمت الموافقة';

  @override
  String approvedConsentBody(String provider) {
    return 'وصلت موافقتك إلى $provider. إذا عرضوا عليك رمز QR فامسحه من صفحة الرموز.';
  }

  @override
  String approvedChallengeBody(String provider) {
    return 'تم إبلاغ $provider بتأكيدك.';
  }

  @override
  String get declinedTitle => 'تم الرفض';

  @override
  String get declinedBody => 'لم تتم مشاركة أي شيء.';

  @override
  String get failedTitle => 'تعذّر التأكيد';

  @override
  String get failedBody => 'محاولات بصمة كثيرة. يُرجى التواصل مع جهة الخدمة.';

  @override
  String challengeAsks(String provider) {
    return '$provider تطلب تأكيدك';
  }

  @override
  String get displayAmount => 'المبلغ';

  @override
  String get displayRecipientName => 'المستفيد';

  @override
  String get displayRecipientAccount => 'الحساب';

  @override
  String get displayNote => 'ملاحظة';

  @override
  String get stepsLabel => 'الخطوات';

  @override
  String get stepPUSH => 'الموافقة في التطبيق';

  @override
  String get stepBIOMETRIC => 'البصمة';

  @override
  String get stepOTP => 'الرمز';

  @override
  String otpStepBody(String provider) {
    return 'أعطِ $provider الرمز الظاهر في صفحة الرموز لإكمال الطلب.';
  }

  @override
  String get openCodes => 'افتح الرموز';

  @override
  String get nextStepFingerprint => 'خطوة أخيرة: أكّد ببصمتك.';

  @override
  String get codesTitle => 'الرموز';

  @override
  String get codesEmptyTitle => 'لا توجد أدوات تحقق بعد';

  @override
  String get codesEmptyBody =>
      'بعد موافقتك لجهة خدمة، قد تعرض عليك رمز QR. امسحه هنا لتحصل على رموز الدخول.';

  @override
  String get addCode => 'مسح رمز QR';

  @override
  String get copied => 'تم نسخ الرمز';

  @override
  String newCodeIn(int seconds) {
    return 'رمز جديد خلال $seconds ث';
  }

  @override
  String get scanTitle => 'امسح رمز QR';

  @override
  String get scanBody => 'وجّه الكاميرا نحو رمز QR الذي تعرضه جهة الخدمة.';

  @override
  String get pasteLink => 'إدخال الرمز يدويًا';

  @override
  String get pasteHint => 'yemenid://bind?…';

  @override
  String get invalidQr => 'هذا ليس رمز QR للهوية اليمنية.';

  @override
  String authenticatorAdded(String provider) {
    return 'أُضيفت أداة تحقق لـ $provider';
  }

  @override
  String get settingsTitle => 'الإعدادات';

  @override
  String get language => 'اللغة';

  @override
  String get languageSystem => 'لغة الهاتف';

  @override
  String get english => 'English';

  @override
  String get arabic => 'العربية';

  @override
  String get appearance => 'المظهر';

  @override
  String get themeSystem => 'تلقائي';

  @override
  String get themeLight => 'فاتح';

  @override
  String get themeDark => 'داكن';

  @override
  String get security => 'الأمان';

  @override
  String get biometricUnlock => 'الفتح بالبصمة أو الوجه';

  @override
  String get lockNow => 'قفل الآن';

  @override
  String get about => 'حول التطبيق';

  @override
  String version(String version) {
    return 'الإصدار $version';
  }

  @override
  String get deviceLabel => 'هذا الهاتف';

  @override
  String get hardwareKey => 'المفتاح محمي بعتاد آمن';

  @override
  String get softwareKey => 'المفتاح محمي بالتطبيق';

  @override
  String get serverLabel => 'الخادم';

  @override
  String get removeTitle => 'إزالة الهوية اليمنية من هذا الهاتف';

  @override
  String get removeBody =>
      'يُحذف مفتاحك ورموزك من هذا الهاتف. لاستخدام الهوية اليمنية مجددًا ستحتاج إلى بطاقتك وبصمتك.';

  @override
  String get remove => 'إزالة';

  @override
  String get errorGeneric => 'حدث خطأ. يُرجى المحاولة مرة أخرى.';

  @override
  String get errorNetwork => 'لا يوجد اتصال. تحقق من الإنترنت وحاول مرة أخرى.';

  @override
  String get errorSuspended =>
      'هذه الهوية اليمنية معلّقة. يُرجى التواصل مع الدعم.';

  @override
  String get errorAttempts =>
      'محاولات كثيرة. يُرجى المحاولة غدًا أو التواصل مع الدعم.';

  @override
  String get errorSessionExpired =>
      'استغرق الأمر وقتًا طويلًا. يُرجى البدء من جديد.';

  @override
  String get errorUnlinked => 'لم يعد هذا الهاتف مرتبطًا بهويتك اليمنية.';

  @override
  String get errorRequestGone => 'لم يعد هذا الطلب بانتظار ردك.';

  @override
  String get errorQrExpired =>
      'انتهت صلاحية رمز QR أو استُخدم من قبل. اطلب رمزًا جديدًا.';

  @override
  String get errorFingerprintQuality =>
      'صورة البصمة غير واضحة بما يكفي. يُرجى المحاولة مرة أخرى.';

  @override
  String get errorServiceBusy => 'خدمة التحقق مشغولة. يُرجى المحاولة بعد قليل.';

  @override
  String get errorNotAvailable => 'هذه الخطوة غير متاحة الآن.';
}
