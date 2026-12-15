// Yemen Demo Bank — browser side. Talks only to its own server (/api/...), which holds the API key.

const T = {
  en: {
    dir: "ltr", other: "العربية", bank: "Yemen Demo Bank", mark: "Y", tagline: "Internet banking · Yemen ID demo",
    loginTitle: "Demo access", loginHint: "Enter the demo password to continue.", password: "Password", enter: "Enter",
    wrongPassword: "Wrong password.", signOut: "Sign out",
    prod: "Production", test: "Test",
    bannerProd: "Production: real customers, real fingerprints, real charges to Yemen Demo Bank's wallet.",
    bannerTest: "Test server: demo data — use a phone enrolled on the test server.",
    customer: "Customer", customerHint: "The customer's national number. They must have enrolled in the Yemen ID app.",
    number: "National number", chipConsent: "Consent approved", chipAuth: "Authenticator active", chipNone: "Not connected yet",
    tabOpen: "Open an account", tabSignin: "Sign in with a code", tabApprove: "Approve a transaction", tabPay: "Payment to a new recipient", tabSecure: "Security change",
    approveTitle: "Approve a transaction — yes or no", approveHint: "The customer sees the transaction in Yemen ID and taps Approve or Decline. No fingerprint is needed.",
    payee: "Pay to", payeeAccount: "Account", sendApprove: "Send to the customer",
    openTitle: "Open an account with Yemen ID", openHint: "The customer gets a request in the Yemen ID app and approves it with a fingerprint. Yemen Demo Bank then receives the verified identity and a QR code for sign-in codes.",
    purpose: "Purpose", ACCOUNT_OPENING: "Open an account", SERVICE_REGISTRATION: "Register a service", KYC_UPDATE: "Update customer details",
    ask: "Ask for approval in Yemen ID", cancel: "Cancel request", again: "Start again",
    waiting: "Waiting for the customer", waitingHint: "A request is on the customer's phone. Ask them to open Yemen ID and approve it with their fingerprint.",
    expiresIn: "Expires in", approved: "Approved — identity verified", approvedHint: "The customer approved with a fingerprint that matched the national registry.",
    rejected: "Declined", REJECTED_CITIZEN_DECLINED: "The customer declined the request. Nothing was shared or charged.",
    REJECTED_BIOMETRIC_FAILED: "The fingerprint did not match three times. Nothing was shared or charged.",
    expired: "Request expired", expiredHint: "The customer did not answer in time. Nothing was charged.",
    cancelled: "Request cancelled", cancelledHint: "Yemen Demo Bank withdrew the request. Nothing was charged.",
    identity: "Verified identity", nameAr: "Name (Arabic)", nameEn: "Name (Latin)", dob: "Date of birth", nationality: "Nationality",
    nationalNumber: "National number", score: "Fingerprint match", allData: "All data received", noIdentity: "The plan releases the verdict only — no personal data.",
    qrTitle: "Add Yemen Demo Bank to the customer's Yemen ID", qrStep1: "Customer opens Yemen ID → Codes → Scan QR code.", qrStep2: "They scan this code.", qrStep3: "They type the 6-digit code the app shows here:",
    qrValid: "Valid for", qrGone: "The QR has expired. A new consent gives a new one.", activate: "Activate",
    authActive: "Authenticator active", authActiveHint: "The customer can now sign in and confirm actions with Yemen ID codes.",
    signinTitle: "Sign in with a Yemen ID code", signinHint: "The customer opens Yemen ID → Codes and types the code shown for Yemen Demo Bank.",
    code: "6-digit code", signIn: "Sign in", signedIn: "Signed in", welcome: "Welcome back",
    payTitle: "Payment to a new recipient", payHint: "A first payment to a new recipient: the customer approves in Yemen ID, then confirms with a fingerprint.",
    amount: "Amount (YER)", recipient: "Recipient name", account: "Recipient account", note: "Note", newRecipient: "First payment to this recipient (approve + fingerprint)",
    shownAs: "Shown to the customer as", sendPay: "Send for confirmation",
    secureTitle: "Confirm a security change", secureHint: "Sensitive changes are confirmed with a fresh fingerprint in Yemen ID.",
    action: "Change", CREDENTIAL_CHANGE: "Change internet banking password", LIMIT_CHANGE: "Raise the daily transfer limit", PROFILE_CHANGE: "Update contact details (approve in app)",
    sendSecure: "Send for confirmation",
    chWaiting: "Waiting for the customer to confirm", steps: "Steps", PUSH: "Approve in the app", BIOMETRIC: "Fingerprint", OTP: "Code",
    chApproved: "Confirmed by the customer", chApprovedHint: "Every step was completed and signed by the customer's phone.",
    chRejected: "Declined by the customer", chFailed: "Fingerprint did not match", chExpired: "Expired — the customer did not answer", chCancelled: "Cancelled",
    log: "Behind the scenes", logHint: "Every call Yemen Demo Bank makes to MOTABIQ.", logEmpty: "Nothing yet.", clear: "Clear",
    needNumber: "Enter the customer's 12-digit national number first.", needCode: "Enter the 6-digit code.",
    errors: { 1501: "This national number has no Yemen ID. Ask the customer to install the app and enroll.", 1502: "This customer's Yemen ID is suspended.",
      1503: "A request to this customer is already waiting.", 1504: "The customer has not added Yemen Demo Bank's authenticator yet (open an account first).",
      1505: "Wrong or already used code — ask for the current one.", 1506: "Too many wrong codes. The authenticator is locked for a while.",
      1513: "The customer must approve a consent from Yemen Demo Bank first.", 1403: "Yemen Demo Bank's wallet balance is too low.", 1202: "Yemen Demo Bank's plan does not include this." },
    failed: "Request failed",
  },
  ar: {
    dir: "rtl", other: "English", bank: "بنك اليمن التجريبي", mark: "ي", tagline: "الخدمات المصرفية عبر الإنترنت · عرض الهوية اليمنية",
    loginTitle: "دخول العرض", loginHint: "أدخل كلمة مرور العرض للمتابعة.", password: "كلمة المرور", enter: "دخول",
    wrongPassword: "كلمة المرور غير صحيحة.", signOut: "خروج",
    prod: "الإنتاج", test: "الاختبار",
    bannerProd: "الإنتاج: عملاء حقيقيون وبصمات حقيقية ورسوم فعلية على محفظة بنك اليمن التجريبي.",
    bannerTest: "خادم الاختبار: بيانات تجريبية — استخدم هاتفاً مسجلاً على خادم الاختبار.",
    customer: "العميل", customerHint: "الرقم الوطني للعميل. يجب أن يكون مسجلاً في تطبيق الهوية اليمنية.",
    number: "الرقم الوطني", chipConsent: "تمت الموافقة", chipAuth: "المصادِق مفعّل", chipNone: "غير مرتبط بعد",
    tabOpen: "فتح حساب", tabSignin: "الدخول برمز", tabApprove: "الموافقة على عملية", tabPay: "دفعة لمستفيد جديد", tabSecure: "تغيير أمني",
    approveTitle: "الموافقة على عملية — نعم أو لا", approveHint: "يرى العميل العملية في الهوية اليمنية ويضغط موافقة أو رفض. لا حاجة إلى بصمة.",
    payee: "الدفع إلى", payeeAccount: "الحساب", sendApprove: "إرسال إلى العميل",
    openTitle: "فتح حساب بالهوية اليمنية", openHint: "يصل طلب إلى تطبيق الهوية اليمنية لدى العميل فيوافق عليه ببصمته، ثم يستلم بنك اليمن التجريبي الهوية الموثّقة ورمز QR لرموز الدخول.",
    purpose: "الغرض", ACCOUNT_OPENING: "فتح حساب", SERVICE_REGISTRATION: "تسجيل خدمة", KYC_UPDATE: "تحديث بيانات العميل",
    ask: "اطلب الموافقة عبر الهوية اليمنية", cancel: "إلغاء الطلب", again: "ابدأ من جديد",
    waiting: "بانتظار العميل", waitingHint: "وصل الطلب إلى هاتف العميل. اطلب منه فتح الهوية اليمنية والموافقة ببصمته.",
    expiresIn: "ينتهي خلال", approved: "تمت الموافقة — الهوية موثّقة", approvedHint: "وافق العميل ببصمة طابقت السجل الوطني.",
    rejected: "مرفوض", REJECTED_CITIZEN_DECLINED: "رفض العميل الطلب. لم تتم مشاركة أي بيانات ولا رسوم.",
    REJECTED_BIOMETRIC_FAILED: "لم تتطابق البصمة ثلاث مرات. لم تتم مشاركة أي بيانات ولا رسوم.",
    expired: "انتهت صلاحية الطلب", expiredHint: "لم يرد العميل في الوقت المحدد. لا رسوم.",
    cancelled: "أُلغي الطلب", cancelledHint: "سحب بنك اليمن التجريبي الطلب. لا رسوم.",
    identity: "الهوية الموثّقة", nameAr: "الاسم (عربي)", nameEn: "الاسم (لاتيني)", dob: "تاريخ الميلاد", nationality: "الجنسية",
    nationalNumber: "الرقم الوطني", score: "مطابقة البصمة", allData: "كل البيانات المستلمة", noIdentity: "الباقة تُرسل النتيجة فقط — بدون بيانات شخصية.",
    qrTitle: "أضف بنك اليمن التجريبي إلى الهوية اليمنية لدى العميل", qrStep1: "يفتح العميل الهوية اليمنية ← الرموز ← مسح رمز QR.", qrStep2: "يمسح هذا الرمز.", qrStep3: "يكتب هنا الرمز المكوّن من 6 أرقام الذي يظهر في التطبيق:",
    qrValid: "صالح لمدة", qrGone: "انتهت صلاحية رمز QR. موافقة جديدة تعطي رمزاً جديداً.", activate: "تفعيل",
    authActive: "المصادِق مفعّل", authActiveHint: "يستطيع العميل الآن الدخول وتأكيد العمليات برموز الهوية اليمنية.",
    signinTitle: "الدخول برمز الهوية اليمنية", signinHint: "يفتح العميل الهوية اليمنية ← الرموز ويكتب الرمز الظاهر لبنك اليمن التجريبي.",
    code: "رمز من 6 أرقام", signIn: "دخول", signedIn: "تم الدخول", welcome: "مرحباً بعودتك",
    payTitle: "دفعة لمستفيد جديد", payHint: "أول دفعة لمستفيد جديد: يوافق العميل في الهوية اليمنية ثم يؤكد ببصمته.",
    amount: "المبلغ (ريال)", recipient: "اسم المستفيد", account: "حساب المستفيد", note: "ملاحظة", newRecipient: "أول دفعة لهذا المستفيد (موافقة + بصمة)",
    shownAs: "تظهر للعميل هكذا", sendPay: "إرسال للتأكيد",
    secureTitle: "تأكيد تغيير أمني", secureHint: "التغييرات الحساسة تُؤكَّد ببصمة جديدة في الهوية اليمنية.",
    action: "التغيير", CREDENTIAL_CHANGE: "تغيير كلمة مرور الخدمات المصرفية", LIMIT_CHANGE: "رفع حد التحويل اليومي", PROFILE_CHANGE: "تحديث بيانات التواصل (موافقة في التطبيق)",
    sendSecure: "إرسال للتأكيد",
    chWaiting: "بانتظار تأكيد العميل", steps: "الخطوات", PUSH: "موافقة في التطبيق", BIOMETRIC: "بصمة", OTP: "رمز",
    chApproved: "أكّده العميل", chApprovedHint: "اكتملت كل الخطوات ووقّعها هاتف العميل.",
    chRejected: "رفضه العميل", chFailed: "لم تتطابق البصمة", chExpired: "انتهت الصلاحية — لم يرد العميل", chCancelled: "أُلغي",
    log: "خلف الكواليس", logHint: "كل طلب يرسله بنك اليمن التجريبي إلى مطابق.", logEmpty: "لا شيء بعد.", clear: "مسح",
    needNumber: "أدخل أولاً الرقم الوطني للعميل (12 رقماً).", needCode: "أدخل الرمز المكوّن من 6 أرقام.",
    errors: { 1501: "لا توجد هوية يمنية لهذا الرقم الوطني. اطلب من العميل تثبيت التطبيق والتسجيل.", 1502: "الهوية اليمنية لهذا العميل موقوفة.",
      1503: "يوجد طلب بانتظار هذا العميل بالفعل.", 1504: "لم يضف العميل مصادِق بنك اليمن التجريبي بعد (افتح حساباً أولاً).",
      1505: "رمز غير صحيح أو مستخدم — اطلب الرمز الحالي.", 1506: "رموز خاطئة كثيرة. المصادِق مقفل لفترة.",
      1513: "يجب أن يوافق العميل أولاً على طلب من بنك اليمن التجريبي.", 1403: "رصيد محفظة بنك اليمن التجريبي غير كافٍ.", 1202: "باقة بنك اليمن التجريبي لا تشمل هذه العملية." },
    failed: "تعذّر الطلب",
  },
};

const store = {
  get: (k, d) => { try { return localStorage.getItem(k) ?? d; } catch { return d; } },
  set: (k, v) => { try { localStorage.setItem(k, v); } catch { /* private mode */ } },
};
const S = {
  lang: store.get("lang", "ar"), env: store.get("env", "prod"), envs: [], authed: false,
  number: store.get("number", ""), tab: "open", busy: false, error: "",
  consent: null, consentGone: false, authActive: false, bindingId: null, qrDeadline: 0,
  signedIn: null, challenge: null, log: [], identity: null, pay: null,
  purpose: "ACCOUNT_OPENING", secAction: "CREDENTIAL_CHANGE", tx: null, challengeTab: null,
};
const txDefaults = () => S.lang === "ar"
  ? { amount: "12500", payee: "المؤسسة العامة للكهرباء", account: "100200301020", note: "فاتورة كهرباء نوفمبر" }
  : { amount: "12500", payee: "Public Electricity Corporation", account: "100200301020", note: "November electricity bill" };
const payDefaults = () => S.lang === "ar"
  ? { amount: "75000", recipient: "محمد أحمد العريقي", account: "200300457730", note: "إيجار شهر ديسمبر", newRecipient: true }
  : { amount: "250000", recipient: "Mohammed Ahmed", account: "200300457730", note: "December rent", newRecipient: true };
const t = (k) => T[S.lang][k] ?? T.en[k] ?? k;
const esc = (v) => String(v ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const $ = (sel) => document.querySelector(sel);
let pollTimer = null;

// ---------------------------------------------------------------- server calls

async function api(method, path, body) {
  const res = await fetch(`api/${path}`, {
    method, headers: { "Content-Type": "application/json" }, credentials: "same-origin",
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const data = await res.json().catch(() => ({}));
  if (res.status === 401 && path !== "login") { S.authed = false; render(); throw new Error(t("loginTitle")); }
  if (!res.ok) throw new Error(data.message || `HTTP ${res.status}`);
  return data;
}

const lastSeen = new Map(); // status checks: only a change of status is logged

/** A provider call through the demo server; logged in "Behind the scenes". Returns the upstream result. */
async function call(method, path, body, note) {
  const r = await api(method, `${S.env}/${path}`, body);
  const seen = `${r.status}:${r.data?.status}:${(r.data?.steps || []).map((x) => x.status).join(",")}`;
  if (note !== "status" || lastSeen.get(r.path) !== seen) {
    lastSeen.set(r.path, seen);
    const label = note === "status" ? `→ ${r.data?.status ?? r.status}` : note;
    S.log.unshift({ at: new Date(), method: r.method, path: r.path, status: r.status, ms: r.ms, note: label, data: r.data });
    S.log = S.log.slice(0, 60);
    renderLog();
  }
  if (r.status >= 400) {
    const code = r.data?.errorCode;
    throw new Error((T[S.lang].errors[code] || r.data?.message || t("failed")) + (code ? ` (${r.status} · ${code})` : ` (${r.status})`));
  }
  return r.data;
}

const validNumber = () => /^\d{4}-?\d{4}-?\d{4}$/.test(S.number.trim());
const masked = (n) => n.replace(/\D/g, "").replace(/^(\d{4})(\d{4})(\d{4})$/, "$1-$2-$3");

async function act(fn) {
  if (S.busy) return;
  S.error = ""; S.busy = true; render();
  try { await fn(); } catch (e) { S.error = e.message; }
  S.busy = false; render();
}

// ---------------------------------------------------------------- flows

function stopPoll() { clearTimeout(pollTimer); pollTimer = null; }

function resetJourney() {
  stopPoll();
  Object.assign(S, { consent: null, consentGone: false, authActive: false, bindingId: null, qrDeadline: 0, signedIn: null, challenge: null, challengeTab: null, identity: null, error: "" });
}

async function askConsent(purpose) {
  if (!validNumber()) throw new Error(t("needNumber"));
  const ref = "ACC-" + Date.now().toString().slice(-6);
  const created = await call("POST", "consents", { nationalNumber: masked(S.number), purpose, reference: ref }, t(purpose));
  S.consent = { ...created, purpose, reference: ref };
  pollConsent();
}

function pollConsent() {
  stopPoll();
  pollTimer = setTimeout(async () => {
    try {
      const c = await call("GET", `consents/${S.consent.consentId}`, undefined, "status");
      S.consent = c;
      if (c.status === "APPROVED") {
        if (c.identity) S.identity = c.identity;
        if (c.authenticator?.qrPayload) { S.bindingId = c.authenticator.bindingId; S.qrDeadline = Date.parse(c.authenticator.qrExpiresAt); }
        if (c.authenticator && ["ACTIVE", "CLAIMED"].includes(c.authenticator.status)) S.bindingId = c.authenticator.bindingId;
      }
      render();
      if (c.status === "PENDING") pollConsent();
    } catch (e) { S.error = e.message; render(); pollConsent(); }
  }, 2500);
}

async function cancelConsent() {
  stopPoll();
  S.consent = await call("POST", `consents/${S.consent.consentId}/cancel`, undefined, t("cancel"));
}

async function verifyCode(rawCode, purpose) {
  const code = (rawCode || "").replace(/\s/g, "");
  if (!/^\d{6}$/.test(code)) throw new Error(t("needCode"));
  if (!validNumber()) throw new Error(t("needNumber"));
  const r = await call("POST", "otp/verify", { nationalNumber: masked(S.number), code }, purpose);
  S.authActive = r.bindingStatus === "ACTIVE";
  S.bindingId = r.bindingId;
  return r;
}

async function sendChallenge(actionType, display, note) {
  if (!validNumber()) throw new Error(t("needNumber"));
  const ref = "TRX-" + Date.now().toString().slice(-6);
  S.challenge = await call("POST", "challenges", { nationalNumber: masked(S.number), actionType, display, reference: ref }, note);
  S.challengeTab = S.tab;
  pollChallenge();
}

function pollChallenge() {
  stopPoll();
  pollTimer = setTimeout(async () => {
    try {
      S.challenge = await call("GET", `challenges/${S.challenge.challengeId}`, undefined, "status");
      render();
      if (S.challenge.status === "PENDING") pollChallenge();
    } catch (e) { S.error = e.message; render(); pollChallenge(); }
  }, 2500);
}

function maskName(n) {
  const parts = n.trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return "";
  return parts.length === 1 ? parts[0] : `${parts[0]} ${parts[1][0]}***`;
}
const maskAccount = (a) => { const d = a.replace(/\D/g, ""); return d ? "****" + d.slice(-4) : ""; };

// ---------------------------------------------------------------- views

const fmtLeft = (deadline) => {
  const s = Math.max(0, Math.round((deadline - Date.now()) / 1000));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
};

function identityView() {
  const id = S.identity;
  const p = id?.person;
  if (!p || !p.demographics) return `<p class="sub" style="margin-top:12px">${t("noIdentity")}</p>`;
  const d = p.demographics || {};
  const items = [
    [t("nameAr"), d.names?.arabic?.full], [t("nameEn"), d.names?.latin?.full],
    [t("dob"), (d.dateOfBirth || "").slice(0, 10)], [t("nationality"), d.nationality?.id],
    [t("nationalNumber"), p.nationalNumber], [t("score"), id.verification?.biometrics?.score != null ? `${id.verification.biometrics.score} / 100` : null],
  ].filter(([, v]) => v);
  return `<h3>${t("identity")}</h3>
    <div class="id-grid">${items.map(([k, v]) => `<div class="id-item"><b>${esc(k)}</b><span>${esc(v)}</span></div>`).join("")}</div>
    <details><summary>${t("allData")}</summary><pre>${esc(JSON.stringify(id, null, 2))}</pre></details>`;
}

function qrView() {
  if (S.authActive) {
    return `<div class="state ok"><h3>✓ ${t("authActive")}</h3><p>${t("authActiveHint")}</p></div>`;
  }
  const payload = S.consent?.authenticator?.qrPayload;
  if (!payload) return "";
  if (S.qrDeadline && S.qrDeadline < Date.now()) return `<div class="state warn"><p>${t("qrGone")}</p></div>`;
  return `<div class="qr-box">
    <div id="qr" data-payload="${esc(payload)}"></div>
    <div>
      <h3 style="margin-top:0">${t("qrTitle")}</h3>
      <div>${t("qrValid")} <span class="timer" data-deadline="${S.qrDeadline}">${fmtLeft(S.qrDeadline)}</span></div>
      <ol><li>${t("qrStep1")}</li><li>${t("qrStep2")}</li><li>${t("qrStep3")}</li></ol>
      <div class="row"><input id="firstCode" class="field code-in" inputmode="numeric" maxlength="7" placeholder="000000" autocomplete="one-time-code">
      <button class="btn" data-act="activate" ${S.busy ? "disabled" : ""}>${t("activate")}</button></div>
    </div></div>`;
}

function openView() {
  const c = S.consent;
  let body = "";
  if (!c) {
    body = `<div class="row">
      <div class="field" style="max-width:280px"><label>${t("purpose")}</label>
        <select id="purpose">${["ACCOUNT_OPENING", "SERVICE_REGISTRATION", "KYC_UPDATE"].map((p) => `<option value="${p}" ${S.purpose === p ? "selected" : ""}>${t(p)}</option>`).join("")}</select></div>
      <button class="btn" data-act="ask" style="align-self:flex-end" ${S.busy ? "disabled" : ""}>${t("ask")}</button></div>`;
  } else if (c.status === "PENDING") {
    body = `<div class="state wait"><h3><span class="pulse"></span>${t("waiting")}</h3><p>${t("waitingHint")}</p>
      <p style="margin-top:8px">${t("expiresIn")} <span class="timer" data-deadline="${Date.parse(c.expiresAt)}">${fmtLeft(Date.parse(c.expiresAt))}</span></p>
      <div class="row"><button class="btn ghost" data-act="cancel">${t("cancel")}</button></div></div>`;
  } else if (c.status === "APPROVED") {
    body = `<div class="state ok"><h3>✓ ${t("approved")}</h3><p>${t("approvedHint")}</p></div>${identityView()}${qrView()}
      <div class="row"><button class="btn ghost" data-act="restart">${t("again")}</button></div>`;
  } else {
    const msg = c.status === "REJECTED" ? t(`REJECTED_${c.rejectReason}`) : c.status === "EXPIRED" ? t("expiredHint") : t("cancelledHint");
    const title = c.status === "REJECTED" ? t("rejected") : c.status === "EXPIRED" ? t("expired") : t("cancelled");
    body = `<div class="state ${c.status === "REJECTED" ? "bad" : "warn"}"><h3>${title}</h3><p>${msg}</p></div>
      <div class="row"><button class="btn ghost" data-act="restart">${t("again")}</button></div>`;
  }
  return `<h2>${t("openTitle")}</h2><p class="sub">${t("openHint")}</p>${body}`;
}

function signinView() {
  const name = S.identity?.person?.demographics?.names?.[S.lang === "ar" ? "arabic" : "latin"]?.full;
  const done = S.signedIn ? `<div class="state ok"><h3>✓ ${t("signedIn")}</h3><p>${t("welcome")}${name ? `, ${esc(name)}` : ""} · ${S.signedIn.toLocaleTimeString()}</p></div>` : "";
  return `<h2>${t("signinTitle")}</h2><p class="sub">${t("signinHint")}</p>
    <div class="row"><input id="signinCode" class="field code-in" inputmode="numeric" maxlength="7" placeholder="000000" autocomplete="one-time-code">
    <button class="btn" data-act="signin" ${S.busy ? "disabled" : ""}>${t("signIn")}</button></div>${done}`;
}

function challengeView() {
  const c = S.challenge;
  if (!c || S.challengeTab !== S.tab) return "";
  const steps = `<div class="steps">${(c.steps || []).map((s) => `<span class="step ${s.status}">${s.order}. ${t(s.method)} · ${esc(s.status)}</span>`).join("")}</div>`;
  if (c.status === "PENDING") {
    return `<div class="state wait"><h3><span class="pulse"></span>${t("chWaiting")}</h3>
      <p>${t("expiresIn")} <span class="timer" data-deadline="${Date.parse(c.expiresAt)}">${fmtLeft(Date.parse(c.expiresAt))}</span></p>${steps}</div>`;
  }
  const map = { APPROVED: ["ok", t("chApproved"), t("chApprovedHint")], REJECTED: ["bad", t("chRejected"), ""], FAILED: ["bad", t("chFailed"), ""],
                EXPIRED: ["warn", t("chExpired"), ""], CANCELLED: ["warn", t("chCancelled"), ""] };
  const [cls, title, hint] = map[c.status] || ["warn", c.status, ""];
  return `<div class="state ${cls}"><h3>${cls === "ok" ? "✓ " : ""}${title}</h3>${hint ? `<p>${hint}</p>` : ""}${steps}</div>`;
}

function payView() {
  const f = S.pay || (S.pay = payDefaults());
  return `<h2>${t("payTitle")}</h2><p class="sub">${t("payHint")}</p>
    <div class="pay-grid">
      <div class="field"><label>${t("amount")}</label><input id="amount" type="number" min="1" value="${esc(f.amount)}" dir="ltr"></div>
      <div class="field"><label>${t("recipient")}</label><input id="recipient" value="${esc(f.recipient)}"></div>
      <div class="field"><label>${t("account")}</label><input id="account" value="${esc(f.account)}" dir="ltr"></div>
      <div class="field"><label>${t("note")}</label><input id="note" value="${esc(f.note)}"></div>
    </div>
    <p class="sub" style="margin:10px 0 0">${t("shownAs")}: <b id="preview"></b></p>
    <div class="row"><button class="btn" data-act="pay" ${S.busy || S.challenge?.status === "PENDING" ? "disabled" : ""}>${t("sendPay")}</button></div>
    ${challengeView()}`;
}

function approveView() {
  const f = S.tx || (S.tx = txDefaults());
  return `<h2>${t("approveTitle")}</h2><p class="sub">${t("approveHint")}</p>
    <div class="pay-grid">
      <div class="field"><label>${t("amount")}</label><input id="txAmount" type="number" min="1" value="${esc(f.amount)}" dir="ltr"></div>
      <div class="field"><label>${t("payee")}</label><input id="txPayee" value="${esc(f.payee)}"></div>
      <div class="field"><label>${t("payeeAccount")}</label><input id="txAccount" value="${esc(f.account)}" dir="ltr"></div>
      <div class="field"><label>${t("note")}</label><input id="txNote" value="${esc(f.note)}"></div>
    </div>
    <div class="row"><button class="btn" data-act="approveTx" ${S.busy || S.challenge?.status === "PENDING" ? "disabled" : ""}>${t("sendApprove")}</button></div>
    ${challengeView()}`;
}

function secureView() {
  return `<h2>${t("secureTitle")}</h2><p class="sub">${t("secureHint")}</p>
    <div class="row"><div class="field" style="max-width:380px"><label>${t("action")}</label>
      <select id="secAction">${["CREDENTIAL_CHANGE", "LIMIT_CHANGE", "PROFILE_CHANGE"].map((a) => `<option value="${a}" ${S.secAction === a ? "selected" : ""}>${t(a)}</option>`).join("")}</select></div>
      <button class="btn" data-act="secure" style="align-self:flex-end" ${S.busy || S.challenge?.status === "PENDING" ? "disabled" : ""}>${t("sendSecure")}</button></div>
    ${challengeView()}`;
}

function renderLog() {
  const el = $("#logList");
  if (!el) return;
  el.innerHTML = S.log.length ? S.log.map((e) => `<div class="ev">
      <div class="ev-top"><span class="badge s${String(e.status)[0]}">${e.status}</span><span class="mono ev-path">${esc(e.method)} ${esc(e.path)}</span></div>
      <div class="ev-note"><bdi>${esc(e.at.toLocaleTimeString(S.lang === "ar" ? "ar-YE" : "en-GB"))}</bdi> · <bdi>${e.ms} ms</bdi>${e.note ? " · " + esc(e.note) : ""}</div>
      <details><summary>JSON</summary><pre>${esc(JSON.stringify(e.data, null, 2))}</pre></details></div>`).join("")
    : `<div class="empty">${t("logEmpty")}</div>`;
}

function renderLogin() {
  return `<div class="login card">
    <div class="logo"><div class="logo-mark">${t("mark")}</div><div>${t("bank")}<small>${t("tagline")}</small></div></div>
    <h2>${t("loginTitle")}</h2><p class="sub">${t("loginHint")}</p>
    <form id="loginForm"><div class="field"><label>${t("password")}</label><input id="pw" type="password" autocomplete="current-password" autofocus></div>
    <div class="err">${esc(S.error)}</div>
    <div class="row" style="justify-content:space-between"><button class="btn" type="submit">${t("enter")}</button>
    <button class="btn ghost" type="button" data-act="lang">${t("other")}</button></div></form>
    <div class="foot">MOTABIQ · Yemen ID</div></div>`;
}

function render() {
  document.documentElement.lang = S.lang;
  document.documentElement.dir = t("dir");
  const app = $("#app");
  if (!S.authed) { app.innerHTML = renderLogin(); return; }
  const chips = S.authActive ? `<span class="chip ok">✓ ${t("chipConsent")}</span><span class="chip ok">✓ ${t("chipAuth")}</span>`
    : S.consent?.status === "APPROVED" ? `<span class="chip ok">✓ ${t("chipConsent")}</span>` : `<span class="chip">${t("chipNone")}</span>`;
  const tabs = [["open", "tabOpen"], ["signin", "tabSignin"], ["approve", "tabApprove"], ["pay", "tabPay"], ["secure", "tabSecure"]];
  const view = { open: openView, signin: signinView, approve: approveView, pay: payView, secure: secureView }[S.tab]();
  app.innerHTML = `
    <div class="top"><div class="top-in">
      <div class="logo"><div class="logo-mark">${t("mark")}</div><div>${t("bank")}<small>${t("tagline")}</small></div></div>
      <div class="spacer"></div>
      <div class="seg">${S.envs.map((e) => `<button data-env="${e.key}" class="${S.env === e.key ? "on" : ""}" ${e.configured ? "" : "disabled"}>${t(e.key)}</button>`).join("")}</div>
      <button class="link" data-act="lang">${t("other")}</button>
      <button class="link" data-act="logout">${t("signOut")}</button>
    </div></div>
    <div class="banner">${S.env === "prod" ? t("bannerProd") : t("bannerTest")}</div>
    <div class="wrap">
      <main>
        <div class="card">
          <h1>${t("customer")}</h1><p class="sub">${t("customerHint")}</p>
          <div class="cust"><div class="field" style="max-width:320px"><label>${t("number")}</label>
            <input id="number" class="num" value="${esc(S.number)}" inputmode="numeric" maxlength="14" placeholder="0000-0000-0000"></div></div>
          <div class="chips">${chips}</div>
          <div class="tabs">${tabs.map(([k, l], i) => `<button class="tab ${S.tab === k ? "on" : ""}" data-tab="${k}"><span class="n">${i + 1}</span>${t(l)}</button>`).join("")}</div>
        </div>
        <div class="card">${view}${S.error ? `<div class="state bad" style="margin-top:14px"><p style="color:var(--bad)">${esc(S.error)}</p></div>` : ""}</div>
      </main>
      <aside class="card log"><h2>${t("log")}</h2><p class="sub">${t("logHint")}</p><div class="log-list" id="logList"></div>
        <div class="row"><button class="btn ghost" data-act="clearlog">${t("clear")}</button></div></aside>
    </div>`;
  renderLog();
  const qr = $("#qr");
  if (qr && window.QRCode) new window.QRCode(qr, { text: qr.dataset.payload, width: 440, height: 440, correctLevel: window.QRCode.CorrectLevel.M });
  else if (qr) setTimeout(render, 300); // QR library still loading
  updatePreview();
}

function updatePreview() {
  const el = $("#preview");
  if (!el) return;
  const amount = Number($("#amount").value || 0).toLocaleString(S.lang === "ar" ? "ar-YE" : "en-US");
  el.textContent = `${amount} YER · ${maskName($("#recipient").value)} · ${maskAccount($("#account").value)}`;
}

// ---------------------------------------------------------------- events

document.addEventListener("click", (e) => {
  const b = e.target.closest("button");
  if (!b) return;
  if (b.dataset.tab) { S.tab = b.dataset.tab; S.error = ""; render(); return; }
  if (b.dataset.env && b.dataset.env !== S.env) { S.env = b.dataset.env; store.set("env", S.env); resetJourney(); render(); return; }
  switch (b.dataset.act) {
    case "lang": S.lang = S.lang === "ar" ? "en" : "ar"; store.set("lang", S.lang); S.pay = null; S.tx = null; render(); break;
    case "logout": api("POST", "logout").finally(() => { S.authed = false; resetJourney(); render(); }); break;
    case "ask": { const purpose = $("#purpose").value; act(() => askConsent(purpose)); break; }
    case "cancel": act(cancelConsent); break;
    case "restart": resetJourney(); render(); break;
    case "activate": { const code = $("#firstCode").value; act(() => verifyCode(code, t("activate"))); break; }
    case "signin": { const code = $("#signinCode").value; act(async () => { await verifyCode(code, t("signIn")); S.signedIn = new Date(); }); break; }
    case "pay": {
      // Read the form before act() redraws the page.
      const display = { amount: String(Math.round(Number($("#amount").value || 0))), currency: "YER",
        recipientName: maskName($("#recipient").value), recipientAccount: maskAccount($("#account").value), note: $("#note").value };
      act(() => sendChallenge("PAYMENT_NEW_RECIPIENT", display, t("tabPay")));
      break;
    }
    case "approveTx": {
      // A plain transaction: the customer only approves or declines (one PUSH step, no fingerprint).
      const display = { amount: String(Math.round(Number($("#txAmount").value || 0))), currency: "YER",
        recipientName: $("#txPayee").value.trim().slice(0, 128), recipientAccount: maskAccount($("#txAccount").value), note: $("#txNote").value };
      act(() => sendChallenge("PAYMENT", display, t("tabApprove")));
      break;
    }
    case "secure": { const a = $("#secAction").value; act(() => sendChallenge(a, { note: t(a) }, t(a))); break; }
    case "clearlog": S.log = []; lastSeen.clear(); renderLog(); break;
  }
});

document.addEventListener("input", (e) => {
  if (e.target.id === "number") { S.number = e.target.value; store.set("number", S.number); }
  if (["amount", "recipient", "account", "note"].includes(e.target.id) && S.pay) { S.pay[e.target.id] = e.target.value; updatePreview(); }
  const txField = { txAmount: "amount", txPayee: "payee", txAccount: "account", txNote: "note" }[e.target.id];
  if (txField && S.tx) S.tx[txField] = e.target.value;
  if (e.target.id === "purpose") S.purpose = e.target.value;
  if (e.target.id === "secAction") S.secAction = e.target.value;
});

document.addEventListener("submit", async (e) => {
  if (e.target.id !== "loginForm") return;
  e.preventDefault();
  try { await api("POST", "login", { password: $("#pw").value }); S.authed = true; S.error = ""; }
  catch { S.error = t("wrongPassword"); }
  render();
});

// Countdown labels tick without redrawing the page.
setInterval(() => {
  document.querySelectorAll("[data-deadline]").forEach((el) => {
    el.textContent = fmtLeft(Number(el.dataset.deadline));
    if (Number(el.dataset.deadline) < Date.now() && el.closest(".qr-box")) render();
  });
}, 1000);

(async () => {
  const s = await api("GET", "session").catch(() => ({ authenticated: false, envs: [] }));
  S.authed = s.authenticated; S.envs = s.envs || [];
  if (!S.envs.find((e) => e.key === S.env && e.configured)) S.env = S.envs.find((e) => e.configured)?.key || "prod";
  render();
})();
