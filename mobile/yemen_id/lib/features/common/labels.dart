import 'package:flutter/material.dart';

import '../../l10n/gen/app_localizations.dart';

String purposeLabel(L10n t, String purpose) => switch (purpose) {
  'ACCOUNT_OPENING' => t.purposeACCOUNT_OPENING,
  'SERVICE_REGISTRATION' => t.purposeSERVICE_REGISTRATION,
  'KYC_UPDATE' => t.purposeKYC_UPDATE,
  _ => purpose,
};

String actionLabel(L10n t, String action) => switch (action) {
  'LOGIN' => t.actionLOGIN,
  'PAYMENT' => t.actionPAYMENT,
  'PAYMENT_NEW_RECIPIENT' => t.actionPAYMENT_NEW_RECIPIENT,
  'CREDENTIAL_CHANGE' => t.actionCREDENTIAL_CHANGE,
  'LIMIT_CHANGE' => t.actionLIMIT_CHANGE,
  'PROFILE_CHANGE' => t.actionPROFILE_CHANGE,
  _ => t.actionOTHER,
};

IconData actionIcon(String action) => switch (action) {
  'LOGIN' => Icons.login_rounded,
  'PAYMENT' => Icons.payments_outlined,
  'PAYMENT_NEW_RECIPIENT' => Icons.person_add_alt_1_outlined,
  'CREDENTIAL_CHANGE' => Icons.key_outlined,
  'LIMIT_CHANGE' => Icons.tune_rounded,
  'PROFILE_CHANGE' => Icons.manage_accounts_outlined,
  _ => Icons.task_alt_rounded,
};

String stepLabel(L10n t, String method) => switch (method) {
  'PUSH' => t.stepPUSH,
  'BIOMETRIC' => t.stepBIOMETRIC,
  'OTP' => t.stepOTP,
  _ => method,
};

/// A requested field path (`person.demographics.names…`) in plain words.
String fieldLabel(L10n t, String path) {
  final p = path.toLowerCase();
  if (p.contains('name')) return t.fieldNames;
  if (p.contains('birth') || p.contains('dob')) return t.fieldDob;
  if (p.contains('gender') || p.contains('sex')) return t.fieldGender;
  if (p.contains('card') || p.contains('document')) return t.fieldCards;
  if (p.contains('photo') || p.contains('portrait') || p.contains('face')) return t.fieldPhoto;
  if (p.contains('address')) return t.fieldAddress;
  if (p.contains('nationalnumber')) return t.fieldNationalNumber;
  if (p.contains('demographic')) return t.fieldDemographics;
  return t.fieldIdentity;
}

String displayLabel(L10n t, String key) => switch (key) {
  'amount' => t.displayAmount,
  'recipientName' => t.displayRecipientName,
  'recipientAccount' => t.displayRecipientAccount,
  'note' => t.displayNote,
  _ => key,
};
