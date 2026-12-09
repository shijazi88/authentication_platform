# Yemen ID (Citizen App) — Developer Specification for the Motabiq Team

| | |
|---|---|
| **Status** | Draft v0.14 — backend, portal screens and the first Flutter app built (branch `feature/cid-foundation`); the app runs with a demo ID/fingerprint SDK until the vendor is chosen |
| **Date** | 2026-12-09 |
| **Owner** | Rushd AI × Motabiq |
| **Builds on** | `authentication-middleware` (Motabiq platform) — see `docs/ARCHITECTURE.md`, `docs/ICD.md`, `docs/PII_ENCRYPTION.md` |

> Everything marked **[DECIDE]** still needs a team decision. Prices, timeouts and limits are suggested defaults, not agreed values.

## Changes from v0.1

| # | Change | Why |
|---|---|---|
| 1 | **Fingerprint only in v1.** Biometric matching uses contactless fingerprints checked by the MOI backend. Face matching moves to Phase 4, when the MOI team adds it | The MOI connector supports fingerprints only (`fingerPosition` + `image`), and returns no match score |
| 2 | **The SDK vendor converts contactless captures** to the format MOI already accepts (§7.1). A match-rate test against the test registry comes before vendor sign-off (Phase 0) | MOI expects 500 ppi greyscale contact-style images; phone photos fail without conversion |
| 3 | **Identity data comes from a fresh MOI match at consent time.** Nothing about the citizen's identity is stored | v0.1 returned "verified identity data" with no source for it |
| 4 | **The QR carries a one-time binding token, not the TOTP secret.** The secret goes straight to the app, encrypted to the device key. Built-in authenticator only in v1 | A secret inside an `otpauth://` QR is visible to the provider and anyone in its path |
| 5 | One set of operation codes (`consent_open`, `auth_otp`, `auth_push`, `auth_bio`, `doc_verify`, `device_rebind`) | §5 and §9 used different names |
| 6 | **Billing only on success**, in line with today's rule that failed requests are free | v0.1 billed consent on creation and OTP checks on failure |
| 7 | Error codes are numeric (new `15xx` range, plus `2104`), same envelope as the existing API | v0.1 used text codes |
| 8 | Verification methods are named by what they are and ranked by strength: `OTP` (1) < `PUSH` (2) < `BIOMETRIC` (3) | "L1/L2/L3" did not follow strength |
| 9 | A challenge is a **list of steps** (e.g. push, then fingerprint) | High-risk actions need two steps; v0.1 returned one level |
| 10 | Citizen status check is a `POST` with the national number in the encrypted body | A national number in the URL ends up in Cloudflare and nginx logs |
| 11 | **JWE is mandatory** on every CID provider call that carries PII | Mandatory for all tenants since 2026-09-27; v0.1 said optional |
| 12 | Consent and challenge creation both return `202 Accepted` | v0.1 mixed 201 and 202 |
| 13 | Replay nonces are kept in a database table | The platform has no Redis (in-memory Caffeine cache only) |
| 14 | New Phase 0: MOI and Central Bank approvals, SDK match-rate test, infrastructure hardening | Prerequisites for a citizen-facing service |

### Changes in v0.3

| # | Change | Why |
|---|---|---|
| 15 | **No SMS step in v1.** Enrollment no longer verifies a phone number, and no phone number is stored | Team decision; identity is proven by the document check plus the MOI fingerprint match, and the device by attestation |
| 16 | **One finger per check.** Every fingerprint check (enrollment, consent, `BIOMETRIC` step, recovery) sends one finger, so one MOI call | 1:1 verification against the national number needs only one finger |
| 17 | Key management decided (§2.3): option A for dev/test; production on a cloud KMS, or self-hosted Vault/OpenBao if regulators require keys on our own infrastructure | Open question from v0.2 |

### Changes in v0.4 (enrollment API built)

| # | Change | Why |
|---|---|---|
| 18 | The app encrypts PII to a **platform app key** from `GET /app/v1/crypto/key` (§6.1) | Cloudflare ends TLS in front of the platform and would otherwise see national numbers and fingerprints |
| 19 | Enrollment steps are authorised by an **enrollment token** (shown once at start, sent as `X-Enrollment-Token`); app attestation goes in `X-App-Attestation` | An enrollment id alone must not let anyone else continue someone's enrollment |
| 20 | Enrollment MOI calls are traced by `moi_request_id` in the MOI call log, not as `transactions` | They are platform cost; a transaction needs a provider and an API credential |
| 21 | New tables `cid_enrollments` (§3.9) and `cid_app_keys` (§3.10) | Enrollment sessions and the app key need storage |
| 22 | `CID-Sig` format pinned down (§6.2): DER ECDSA signature, hex SHA-256 of the body, path including the query | Android Keystore and iOS SecKey both produce DER signatures |
| 23 | Error codes 1509 (too many fingerprint attempts) and 1510 (enrollment expired) | Needed by the enrollment flow |
| 24 | Document images are not sent in v1; the app sends the SDK's result only | No retention rule for document images yet (§10) |

### Changes in v0.5 (consent and authenticator built)

| # | Change | Why |
|---|---|---|
| 25 | **Service provider**, not bank: consent and authentication serve any Motabiq client — banks, telecom operators, insurers, government services | Other sectors use the same flows |
| 26 | Sector-neutral consent purposes: `ACCOUNT_OPENING`, `SERVICE_REGISTRATION`, `KYC_UPDATE` **[DECIDE]** final list | Account opening alone fits only banks |
| 27 | The provider's price is **held** when it asks for consent and kept only on approval; declined, failed, expired and cancelled consents are refunded | Billing only on success, with the money reserved up front like the verify API |
| 28 | The approved identity stays available to the provider for **15 minutes**, encrypted, then is deleted; it is returned like today's verify response (HTTPS, not JWE) | Providers poll until webhooks exist; response encryption needs the provider's public key (open question) |
| 29 | QR = `yemenid://bind?t={token}&p={providerCode}`; the token is kept encrypted until claimed so a polling provider can show it again | A single-use QR in a GET response is fragile |
| 30 | Push sending is a logging stand-in until the FCM/APNs accounts exist; the app sees pending requests in `GET /app/v1/inbox` | Phase 0 dependency |
| 31 | Webhooks are not built yet; providers poll `GET /api/v1/cid/consents/{id}` | Next step |
| 32 | Error code 1511 `CONSENT_DECLINED`, recorded on the refunded transaction | Reports show why a consent was not billed |

### Changes in v0.6 (transaction confirmation built)

| # | Change | Why |
|---|---|---|
| 33 | **Sector-neutral action types** (§8): `LOGIN`, `PAYMENT`, `PAYMENT_NEW_RECIPIENT`, `CREDENTIAL_CHANGE`, `LIMIT_CHANGE`, `PROFILE_CHANGE`, `OTHER` **[DECIDE]** final list | The bank-only list (transfers, cards) did not fit telecom, insurance or government services |
| 34 | Each step's price is **held at creation** and kept only when earned: a code accepted (OTP), the citizen answers (PUSH, approve or reject), MOI gives a verdict (BIOMETRIC). Steps never reached are refunded | Billing only on success, money reserved up front |
| 35 | One app endpoint answers both PUSH and BIOMETRIC steps: `POST /app/v1/challenges/{id}/decision`; a BIOMETRIC approval carries the fingerprint JWE. The decision JWS includes the step's `method` | One shape for the app; a signature for a push cannot be replayed on a fingerprint step |
| 36 | An OTP step is completed by `POST /api/v1/cid/otp/verify` with `challengeId`; once any device-signed step exists, OTP is dropped from the plan | A code adds nothing to a signed approval |
| 37 | Per-provider policy overrides (`cid_risk_policies`, admin screen, amount thresholds) are **not built yet**; a provider raises a single request with `requestedMethod` | Next step if providers need standing rules |
| 38 | Display fields fixed: `amount`, `currency`, `recipientName`, `recipientAccount`, `note` (each ≤ 128 characters, masked by the provider) | The display hash needs a fixed shape |

### Changes in v0.7 (webhooks built)

| # | Change | Why |
|---|---|---|
| 39 | Webhooks built (§5.4): providers register up to 3 URLs in the client portal API; the signing secret is shown once | Self-service, like API keys |
| 40 | **Webhook payloads carry ids and statuses only** — never the identity; the provider fetches it with `GET /api/v1/cid/consents/{id}` | A webhook body is signed, not encrypted |
| 41 | Events are written in the same database transaction as the change (outbox) and sent by a dispatcher every 5 s | An event exists exactly when its change was committed |
| 42 | **SSRF guard**: webhook URLs must be `https` and resolve only to public addresses (checked at registration and before each delivery); redirects are never followed | The servers sit on the MOI VPN, the Docker network and the database VPC |
| 43 | Added events `challenge.failed`, `otp_binding.revoked`, `webhook.test`; `citizen.device_changed` and `citizen.suspended` wait for those features | Match what is built |

### Changes in v0.8 (portal screens built)

| # | Change | Why |
|---|---|---|
| 44 | Admin portal **Yemen ID** page (§5.5): counts, citizens list, citizen detail, suspend / reactivate / revoke, enrollment review queue | Backlog item 13 |
| 45 | Support sees national numbers **masked to the last 4 digits** and can search only by the **full** number (matched by its hash) | The number is stored encrypted; no partial-number search, no bulk exposure |
| 46 | Yemen ID admin data is for internal staff only: Super admin, Operation, Support and Auditor read; Super admin and Operation change status. Finance and the central-bank role have no access | Citizen data is not needed for billing or oversight |
| 47 | Revoking a citizen is final: it also revokes their devices and authenticators; the citizen must enroll again | Matches a lost or stolen phone |
| 48 | Client portal **Webhooks** page: add endpoint, send test, new secret, disable, recent deliveries with resend, and a developer guide; support sees a read-only Webhooks card on the client page | Backlog item 18 |

### Changes in v0.9 (device change built)

| # | Change | Why |
|---|---|---|
| 49 | **Moving to a new phone uses the enrollment steps** (§4.5): `enroll/start` for an `ACTIVE` national number returns `kind: DEVICE_CHANGE`; ID card + one fingerprint at MOI + new device key, same limits | One flow for the app; full re-verification as §8 requires |
| 50 | The **old phone keeps working until the move completes**, and gets a push (`DEVICE_CHANGE_STARTED`) when one starts; on completion it is `REPLACED` and gets `DEVICE_REPLACED` | A failed or abandoned move never locks the citizen out; the real owner is warned |
| 51 | On completion: pending confirmation requests become **`CANCELLED`** (unearned steps refunded with 1512, `challenge.cancelled` with `reason: DEVICE_CHANGED`); each authenticator gets a **new secret in the `enroll/{id}/device` response**; pending consents stay and can be answered on the new phone | Requests meant for the old phone are not approved on a new one; consents carry no money |
| 52 | New event **`citizen.device_changed`** to every provider with an approved consent or an authenticator for the citizen: `{consentIds, bindingId, changedAt}` | A move is a risk signal providers may act on (e.g. a cooling-off period) |
| 53 | A **`REVOKED`** citizen may enroll again from scratch (`kind: ENROLLMENT`); a **`SUSPENDED`** one still gets 1502 (support reactivates first). Suspending or revoking closes any enrollment or move in progress (`CITIZEN_SUSPENDED` / `CITIZEN_REVOKED`) | Matches what support is told when revoking; a move cannot reactivate a blocked citizen |
| 54 | `device_rebind` stays unbilled (platform cost, like enrollment) until the [DECIDE] in §9 is settled | No provider asked for the move |

### Changes in v0.10 (push sending built)

| # | Change | Why |
|---|---|---|
| 55 | Real push to **FCM (HTTP v1, service account)** and **APNs (HTTP/2, `.p8` token auth)** replaces the logging stand-in (§6.3). Credentials come from mounted files or base64 environment values; a provider without them is skipped | Ready for the Phase 0 accounts; nothing breaks before they exist |
| 56 | **Push outbox** (`cid_push_messages`, V34): written in the request's transaction, sent **right after commit**, retried after 5 s, 20 s and 1 min on temporary errors | The app never fetches a request that is not saved yet; a rolled-back request sends nothing; restarts lose nothing |
| 57 | The phone shows **localization keys, not text** (`yid_push_<type>_title/_body`); data carries `type`, `id`, `messageId` only | Nothing about the provider, amount or person on a locked screen; Arabic/English live in the app |
| 58 | A token the push service rejects (FCM `UNREGISTERED`, APNs `410` / `BadDeviceToken`) is **cleared** until the app sends a new one | Stop sending to dead tokens; support sees "No push token" |
| 59 | A push never fails the provider's call; **2104 stays reserved** | The app also polls `GET /app/v1/inbox` |
| 60 | Support sees the last 20 pushes per citizen (type, outcome, reason) in the admin Yemen ID page | "I did not get a notification" tickets |

### Changes in v0.11 (the app, first build)

| # | Change | Why |
|---|---|---|
| 61 | **Flutter app** in its own repository, `motabiq_mobile` (iOS 15+, Android 7+): enrollment and move to a new phone, requests (consents, confirmations), codes (built-in authenticator), settings; MOTABIQ theme, Arabic first + English, light and dark | Backlog item 12; one codebase for both platforms |
| 62 | Device key in the **Secure Enclave** / **Android Keystore** through the app's own platform channel (sign + ECDH on the same key); Android < 12 keeps a software key sealed by a Keystore AES key | Android Keystore supports ECDH only from API 31 |
| 63 | The app signs requests and codes with the **server's clock** (from the `Date` header) | Cheap phones often have wrong clocks; the server allows ±60 s |
| 64 | The ID card / fingerprint **SDK is a seam** (`IdentitySdk`); a demo stands in on dev and test servers until the vendor is chosen | Phase 0 decision pending |
| 65 | App PIN (6 digits, PBKDF2-SHA256, growing pauses after 5 wrong) + device biometrics; auto-lock after 60 s in the background | §7 local unlock |

### Changes in v0.12 (consent before confirmations)

| # | Change | Why |
|---|---|---|
| 66 | A provider may send confirmation requests only to a citizen who has **approved a consent from that provider** since their current enrollment; otherwise `409 / 1513 CONSENT_REQUIRED`, before any price is held | Without it, any MOTABIQ client knowing a national number could push requests to the citizen's phone |
| 67 | A move to a new phone keeps consents valid (the enrollment date is kept); a fresh enrollment after a revoke does not — every provider asks again | A revoke ends the old relationship |

### Changes in v0.13 (who approved whom)

| # | Change | Why |
|---|---|---|
| 68 | Support sees every **provider ↔ citizen relationship** — consents, authenticators, confirmations — on the client page, in the citizen's details and in a *Service providers* tab (§5.6) | "Which customers approved this bank?", "which providers has this citizen approved?" |
| 69 | Each provider sees **its own** in the client portal (*Yemen ID* page), with masked numbers and its own references, **without citizen ids** | The internal citizen id is the same for every provider and would let providers link customers |

### Changes in v0.14 (test and production demo)

| # | Change | Why |
|---|---|---|
| 70 | **Test servers only:** `PLATFORM_CID_DEMO_FINGERPRINTS=true` answers the app's two demo captures (base64 "GOOD" / "BAD") without MOI, with a made-up identity. Works only while app attestation is off, so it is inert on production; any real capture still goes to MOI; bank verifications are untouched | Phones can be tested before the SDK vendor is chosen |
| 71 | `PLATFORM_CID_REAL_FINGERPRINTS=false` refuses every capture that is not a demo one with `422 / 1514 REAL_FINGERPRINTS_OFF`, before image checks and before MOI. Production runs Yemen ID with demo fingerprints **and** this switch off (user decision, 2026-12-09), so no citizen's fingerprint reaches MOI from Yemen ID; the production app build also hides the demo "upload image" option. Test keeps real fingerprints on | Try Yemen ID on production (providers, portal, app) without any MOI calls until the SDK is ready |

---

## 0. Naming — read this first

The platform **already has** a service called `YEMEN_ID`: it is the MOI national-ID backend (`connector/yemenid`, `service_definitions.code = 'YEMEN_ID'`, called via `POST /api/v1/verify/identity`).

The new product, the **Yemen ID citizen app**, is a different thing. To avoid collisions in code, DB and API paths, this spec uses the internal code **`CITIZEN_ID`** / package **`citizenid`** / API prefix **`/cid`** for the new product. **[DECIDE]** final internal name.

| Term | Meaning |
|---|---|
| **MOI backend** | Existing national identity backend reached through the `yemenid` connector |
| **Yemen ID app** | New mobile app the citizen installs (product name) |
| **CID platform** | New server-side modules in Motabiq that serve the app and service providers |
| **Citizen** | A person with a national number who enrolls in the app |
| **Service provider / tenant** | Existing Motabiq tenant (HTTP Basic credentials, wallet, plan) |
| **Device key** | Asymmetric key pair generated inside the phone's secure hardware |
| **Challenge** | A request from a service provider asking the citizen to confirm a transaction |
| **Step** | One verification inside a challenge: `OTP`, `PUSH` or `BIOMETRIC` |

---

## 1. What we are building

1. **Enrollment** — the citizen installs the Yemen ID app, scans the ID document and captures a fingerprint with the phone camera (contactless). The SDK converts the print to the format MOI accepts, and Motabiq verifies it against the MOI backend. Result: an active citizen record bound to one device. There is no SMS step in v1.
2. **Consent for onboarding** — a service provider (bank, telecom operator, insurer, government service …) asks for the citizen's consent for a national number; the citizen gets a push in the app, approves, and gives a fresh fingerprint. Motabiq matches it at MOI and returns the MOI identity data (projected by the provider's plan) plus a **one-time binding QR** to the provider.
3. **Authenticator binding** — the provider shows the QR to its customer; the customer scans it with the Yemen ID app. The app receives its TOTP secret directly from Motabiq. The first code typed into the provider's channel confirms the binding.
4. **Transaction authentication** — for later actions (payments, PIN or password changes, SIM replacement, limit changes…) the provider asks Motabiq to confirm the action. The risk policy decides the steps:

   | Method | Rank | What the citizen does | Business price name |
   |---|---|---|---|
   | `OTP` | 1 | Reads a 6-digit TOTP code from the app | L2 Authentication |
   | `PUSH` | 2 | Taps approve in the app; the decision is signed by the device key | L3 Push approval |
   | `BIOMETRIC` | 3 | Gives a fresh contactless fingerprint, matched at MOI (face in Phase 4) | L1 Biometric |

5. **Billing** — each of the above is a billable operation charged to the provider's wallet **only when it succeeds**, using the existing catalog → plan → billing → wallet pipeline.

Out of scope for v1: face matching (Phase 4), SMS phone verification, external authenticators such as Google Authenticator, offline biometric matching on the phone, web version of the app.

---

## 2. High-level architecture

```mermaid
flowchart LR
    subgraph phone["Citizen phone"]
        app["Yemen ID app<br/>• Biometric SDK (contactless finger, document)<br/>• Push inbox<br/>• TOTP authenticator<br/>• Device key (TEE / Secure Enclave)"]
    end

    subgraph motabiq["Motabiq platform (Spring Boot monolith)"]
        appapi["app.motabiq.ai /app/v1/** (new)<br/>device-signed requests"]
        bankapi["/api/v1/cid/** (new)<br/>HTTP Basic + JWE (mandatory)"]
        cid["citizenid (new)<br/>registry · devices"]
        consent["consent (new)"]
        authn["authn (new)<br/>challenges · steps · TOTP"]
        notify["notify (new)<br/>push providers"]
        doc["docverify (new)"]
        gw["gateway (existing)<br/>verify orchestrator"]
        bill["billing + wallet (existing)"]
        tx["transactions (existing)"]
    end

    moi["MOI backend<br/>(yemenid connector, fingerprint)"]
    fcm["FCM / APNs / HMS"]
    bank["Provider systems"]

    app --> appapi
    bank --> bankapi
    appapi --> cid & consent & authn & doc
    bankapi --> consent & authn
    cid --> gw --> moi
    consent --> gw
    authn --> gw
    consent & authn --> notify --> fcm --> app
    consent & authn --> tx --> bill
    consent & authn -. webhooks .-> bank
```

### 2.1 New modules (same monolith, new packages)

```
src/main/java/com/middleware/platform/
├── citizenid/     · citizen registry, enrollment, device binding, re-binding
├── docverify/     · ID document capture result, OCR fields, authenticity checks
├── consent/       · provider → citizen consent requests, binding tokens
├── authn/         · transaction challenges and steps, TOTP secrets, risk policy
├── notify/        · push abstraction: FCM, APNs, HMS [DECIDE]
└── webhook/       · signed outbound events to providers, retries, delivery log
```

Reuse, don't rebuild:

| Existing | Reused for |
|---|---|
| `gateway` verify orchestrator + `yemenid` connector | Fingerprint match at MOI for enrollment, consent, `BIOMETRIC` steps and re-binding |
| Image validation + NFIQ 2 (`V20`, `V21`, `V22`) | Format and quality gate on converted contactless prints |
| `iam` HTTP Basic + IP allowlist | Provider auth on `/api/v1/cid/**` |
| JWE payload encryption (`docs/PII_ENCRYPTION.md`) | Encrypting PII in provider requests and responses (mandatory) |
| Field projection / `plan_field_entitlements` | Which MOI identity fields each provider receives after consent |
| `transactions` + `billing_events` + `wallet` | Every billable CID action becomes a transaction → billing event → wallet debit |
| Error envelope (`ErrorCode`, numeric codes) | New `15xx` codes (§11) |
| Provider-facing message rules (`BankFacingMessages`) | No MOI, HTTP or internal component names in provider- and citizen-facing errors |
| Audit log | Admin actions on citizen records |

### 2.2 Infrastructure prerequisites (Phase 0)

The citizen app adds a public, citizen-facing surface that carries biometrics. Before the pilot:

| Item | Today | Needed |
|---|---|---|
| Firewall | Ports 80 and 22 open to anyone on both droplets | DigitalOcean cloud firewall: 80/443 from Cloudflare only, 22 from team addresses only |
| TLS to origin | Cloudflare **Flexible** (plain HTTP to the droplet) | Cloudflare **Full (strict)** with an origin certificate on nginx |
| App hostname | — | `app.motabiq.ai` for `/app/v1/**`, with its own Cloudflare rate-limit rules and a bot-check exception for the app (the browser check returns 1010 to non-browser clients) |
| Rate limiting | None in the application | DB-backed counters in the app (§6) plus Cloudflare rules |
| Push | Sending built (§6.3), skipped until configured | A Firebase project + service account (FCM) and an Apple Developer team `.p8` key for the app's bundle id (APNs); HMS if decided |
| Key management | Column encryption key in the droplet's environment | Envelope encryption with a master key outside the database — options in §2.3 |
| Capacity | One 2 vCPU / 4 GB droplet, no failover | Size for the pilot's citizen numbers **[DECIDE]**; plan a second droplet behind a load balancer before general release |

### 2.3 Key management

**What is encrypted:** national numbers (plus the HMAC pepper used for `national_number_hash`), TOTP secrets, push tokens, webhook secrets and OCR fields from documents. TOTP secrets are decrypted on every `/otp/verify`, so key access must be fast.

**Design, the same for every option — envelope encryption:**
- Each record (or each table, per period) gets its own data key (AES-256-GCM). The data key encrypts the field; the stored row holds the ciphertext and the *wrapped* data key.
- A **master key** wraps and unwraps data keys. It never sits in the database.
- The app reaches the master key through one interface, `KeyProvider` (`wrap`, `unwrap`), and caches unwrapped data keys in memory for a few minutes. Switching options later means one new `KeyProvider` and a re-wrap job; no data is re-encrypted.

**Where the master key lives — options:**

| Option | How it works | Strengths | Weaknesses | Rough cost |
|---|---|---|---|---|
| A. Environment key (today's approach) | Master key in `/opt/motabiq/.env`, like `PLATFORM_COLUMN_ENCRYPTION_KEY` | Nothing new to run; fastest | Key is on the droplet disk and in droplet backups; root on the droplet means key + data; manual rotation; no audit of key use | Free |
| B. Self-hosted Vault / OpenBao (Transit engine) | A separate small droplet runs Vault; the app asks it to wrap/unwrap data keys | Key never leaves Vault; audit log; built-in rotation; stays on infrastructure we control | We operate it: unsealing after restarts, backups, high availability; a second server to secure | One extra droplet (~$12–24/month) plus ops time |
| C. External cloud KMS (e.g. AWS KMS in Frankfurt, same city as our droplets) | The cloud KMS holds the master key in its HSMs; the app calls it to wrap/unwrap | Fully managed, HSM-backed, audit trail, automatic rotation, low latency from fra1 | A second cloud provider; the master key sits with a foreign provider, which regulators may question | About $1 per key per month plus a few cents per 10,000 calls (very low with caching) |
| D. Dedicated HSM (cloud HSM or an HSM appliance) | A hardware module only we control | Highest assurance; may be what a regulator demands | Expensive and complex | Typically $1,000+/month |

**Decision (2026-12-09):**
- Build the `KeyProvider` interface now; development and test run on **option A**, so nothing waits.
- Production pilot: **option C** (external cloud KMS in Frankfurt) if MOI and the Central Bank accept a foreign cloud KMS; otherwise **option B** (self-hosted Vault/OpenBao). The question goes to the regulators in the Phase 0 approval talks.
- Option D only if a regulator requires it.
- Option A is not used in production for CID data.

---

## 3. Data model (new Flyway migrations, `V28+`)

All IDs `varchar(36)` UUID v7, timestamps `datetime(6)`, InnoDB, utf8mb4 — same conventions as existing tables.

### 3.1 `cid_citizens`
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | |
| national_number_hash | varchar(64) unique | HMAC-SHA256 with server pepper — lookup key |
| national_number_enc | varbinary | Encrypted national number (envelope encryption, §2.3) |
| status | varchar(20) | `PENDING`, `ACTIVE`, `SUSPENDED`, `REVOKED` |
| enrollment_level | varchar(20) | `DOC_FINGER` in v1; `DOC_FACE_FINGER` from Phase 4 |
| moi_request_id | varchar(36) | Request id of the enrollment MOI match; the raw call is in the MOI call log (`/admin/moi-credentials/calls?transactionId=…`) |
| doc_check_result | varchar(20) | `PASS`, `FAIL`, `REVIEW` |
| enrolled_at, updated_at | datetime(6) | |

> No identity data (name, date of birth, address) and no biometric images or templates are stored. Identity data is fetched fresh from MOI at consent time (§4.2). The MOI connector returns no match score, so v0.1's `face_score` / `finger_score` columns are dropped.

### 3.2 `cid_devices`
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | |
| citizen_id | FK | |
| public_key_jwk | text | EC P-256 public key |
| key_attestation | text | Android Key Attestation chain / iOS App Attest object |
| platform | varchar(10) | `ANDROID`, `IOS` |
| push_provider | varchar(10) | `FCM`, `APNS`, `HMS` |
| push_token_enc | varbinary | |
| status | varchar(20) | `ACTIVE`, `REPLACED`, `REVOKED` |
| bound_at, last_seen_at | datetime(6) | |

Rule: **one ACTIVE device per citizen** in v1. Binding a new device sets the old one to `REPLACED` (only after full re-verification).

### 3.3 `cid_documents`
`id, citizen_id, doc_type (NATIONAL_ID), ocr_national_number_hash, ocr_name_enc, ocr_dob_enc, expiry_date, mrz_valid bool, tamper_score, result, created_at`

`face_to_doc_score` is added in Phase 4 with face matching.

### 3.4 `cid_consents`
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | Returned to the provider as `consentId` |
| tenant_id | FK tenants | Requesting service provider |
| citizen_id | FK | |
| purpose | varchar(30) | `ACCOUNT_OPENING`, `SERVICE_REGISTRATION`, `KYC_UPDATE` **[DECIDE]** |
| bank_reference | varchar(64) | Provider's own reference, echoed back |
| status | varchar(20) | `PENDING`, `APPROVED`, `REJECTED`, `EXPIRED`, `CANCELLED` |
| reject_reason | varchar(30) | `CITIZEN_DECLINED`, `BIOMETRIC_FAILED` |
| expires_at | datetime(6) | Default now + 10 min **[DECIDE]** |
| decided_at | datetime(6) | |
| approval_signature | text | JWS from device key over the canonical consent payload |
| approval_method | varchar(20) | `FINGERPRINT` in v1 (fresh MOI match) |
| moi_tx_id | varchar(36) | FK → transactions: the MOI match made at approval |
| biometric_attempts | int | Fingerprint attempts within this consent (max 3) |
| fields_released | json | Field paths released (after entitlement projection) |

### 3.5 `cid_otp_bindings` (built-in authenticator)
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | |
| tenant_id, citizen_id | FK | One binding per (service provider, citizen) |
| consent_id | FK | Binding is only possible after an approved consent |
| device_id | FK cid_devices | Device that claimed the binding and holds the secret |
| secret_enc | varbinary | TOTP secret, envelope-encrypted |
| binding_token_hash | varchar(64) | Hash of the one-time token inside the QR |
| token_expires_at | datetime(6) | Default 5 min |
| token_claimed_at | datetime(6) | Set when the app claims the token → QR dead |
| status | varchar(20) | `ISSUED`, `CLAIMED`, `ACTIVE`, `LOCKED`, `REVOKED` |
| last_used_step | bigint | TOTP time-step of the last accepted code (replay protection) |
| failed_attempts | int | Lockout counter |
| locked_until | datetime(6) | |

### 3.6 `cid_challenges` and `cid_challenge_steps`

`cid_challenges`
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | `challengeId` |
| tenant_id, citizen_id | FK | |
| action_type | varchar(30) | `LOGIN`, `PAYMENT`, `PAYMENT_NEW_RECIPIENT`, `CREDENTIAL_CHANGE`, `LIMIT_CHANGE`, `PROFILE_CHANGE`, `OTHER` (§8) |
| requested_method | varchar(10) | What the provider asked for (may be raised by policy) |
| display_payload | json | What the citizen sees: `amount`, `currency`, `recipientName`, `recipientAccount`, `note` (masked by the provider) |
| display_hash | char(64) | SHA-256 of challenge id, provider name, action and the display fields in a fixed order — signed by the device ("what you see is what you sign") |
| provider_reference | varchar(64) | |
| policy_raised | boolean | The policy asked for more than the provider did |
| current_step | int | The step the citizen is on |
| status | varchar(20) | `PENDING`, `APPROVED`, `REJECTED`, `EXPIRED`, `FAILED`, `CANCELLED` (ended by the platform, e.g. a move to a new phone) |
| expires_at | datetime(6) | Default 2 min **[DECIDE]** |
| created_at, decided_at | datetime(6) | |

`cid_challenge_steps`
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | |
| challenge_id | FK | |
| step_order | int | 1, 2 … — steps run in order |
| method | varchar(10) | `OTP`, `PUSH`, `BIOMETRIC` |
| status | varchar(20) | `WAITING`, `PENDING`, `APPROVED`, `REJECTED`, `FAILED`, `EXPIRED`, `SKIPPED` (never reached) |
| attempts | int | Fingerprint attempts (`BIOMETRIC`, max 3) |
| signature | text | Device JWS (`PUSH`, `BIOMETRIC`) |
| transaction_id | varchar(36) | The step's held price; also the MOI call log key for `BIOMETRIC` |
| unit_price_minor, currency | | The held price |
| decided_at | datetime(6) | |

The challenge is `APPROVED` when every step is `APPROVED`; it is `REJECTED` or `FAILED` as soon as any step is.

### 3.7 `cid_risk_policies`
**Not built yet.** Per-provider mapping `action_type → ordered list of methods` (+ amount thresholds), editable in the admin portal, may only raise the defaults in §8. Until then the defaults apply and a provider raises a single request with `requestedMethod`.

### 3.8 `cid_app_nonces`
`nonce (PK), device_id, expires_at` — replay protection for the app API (§6). A scheduled job deletes expired rows.

### 3.9 `cid_enrollments` (built, V29)
| Column | Type | Notes |
|---|---|---|
| id | varchar(36) PK | `enrollmentId` |
| citizen_id | FK | The citizen being enrolled (or moving to a new phone) |
| kind | varchar(20) | `ENROLLMENT` or `DEVICE_CHANGE` (V33) |
| token_hash | char(64) | SHA-256 of the enrollment token; the token itself is shown once |
| status | varchar(20) | `STARTED`, `DOCUMENT_OK`, `BIOMETRIC_OK`, `COMPLETED`, `REVIEW`, `FAILED` |
| document_id | FK cid_documents | The passing document |
| document_attempts | int | Max 3 per enrollment, then `FAILED` |
| fingerprint_attempts | int | MOI calls by this enrollment; summed per citizen over 24 h (max 3, then `REVIEW`) |
| moi_request_id | varchar(36) | Request id of the MOI `MATCH` |
| failure_reason | varchar(40) | e.g. `DOCUMENT_ATTEMPTS`, `FINGERPRINT_ATTEMPTS`, `SDK_REVIEW`, `CLOSED_BY_SUPPORT`, `CITIZEN_SUSPENDED`, `CITIZEN_REVOKED` |
| client_ip | varchar(64) | |
| expires_at | datetime(6) | Start + 30 min |
| created_at, updated_at, completed_at | datetime(6) | |

### 3.10 `cid_app_keys` (built, V29)
`kid (PK), public_jwk, private_key_enc (PKCS#8, envelope-encrypted), status (ACTIVE | RETIRED), created_at, retired_at`. RSA-3072, created on first use. Retired keys still decrypt until apps have refreshed.

### 3.11 `webhook_endpoints`, `webhook_deliveries` (built, V32)
`webhook_endpoints: id, tenant_id, url, secret_enc (column-encrypted), events (json, null = all), active, created_by, created_at, updated_at` ·
`webhook_deliveries: id, endpoint_id, tenant_id, event_id, event_type, payload, status (PENDING | DELIVERED | DEAD), attempts, next_retry_at, response_code, last_error, created_at, updated_at, delivered_at` — unique per (endpoint, event). Generic tables: other platform events can use them later.

### 3.12 `cid_push_messages` (built, V34)
One push to one device (outbox). `id` (also sent as `messageId`), `citizen_id`, `device_id`, `type` (`CONSENT`, `CHALLENGE`, `DEVICE_CHANGE_STARTED`, `DEVICE_REPLACED`), `ref_id` (what the app fetches), `provider`, `status` (`PENDING`, `SENDING`, `SENT`, `FAILED`, `SKIPPED`, `EXPIRED`), `attempts`, `next_attempt_at`, `expires_at`, `provider_message_id`, `last_error`, timestamps. No PII; the token stays encrypted on `cid_devices`. Kept 30 days.

---

## 4. Flows

### 4.1 Enrollment (fingerprint, v1)

```mermaid
sequenceDiagram
    participant C as Citizen (app)
    participant M as Motabiq /app/v1
    participant MOI as MOI backend
    C->>M: GET /app/v1/crypto/key
    C->>M: POST /app/v1/enroll/start {nationalNumber} (JWE) + X-App-Attestation
    M-->>C: enrollmentId + enrollmentToken (shown once)
    C->>C: Scan ID card front/back (SDK: OCR, MRZ, tamper)
    C->>M: POST /enroll/{id}/document {SDK result} (JWE) + X-Enrollment-Token
    M->>M: OCR number == entered number? doc checks
    C->>C: Contactless finger capture (SDK: finger liveness, quality,<br/>convert to 500 ppi greyscale WSQ/PNG, pick the best finger)
    C->>M: POST /enroll/{id}/biometrics {fingerPosition, image} (JWE)
    M->>M: existing image validation + NFIQ 2 ≥ CID minimum
    M->>MOI: verify(nationalNumber, fingerprint) via existing gateway
    MOI-->>M: MATCH / NO_MATCH
    C->>C: Generate device key pair in TEE/Secure Enclave
    C->>M: POST /enroll/{id}/device {publicKeyJwk, attestation, pushToken}
    M-->>C: citizen ACTIVE
```

Pass rule (all must hold): document `PASS` · OCR number = entered number · finger liveness pass (SDK) · converted image passes the existing format rules and the CID NFIQ 2 minimum · MOI verdict `MATCH` · attestation valid.

- **One finger per check.** The SDK may capture several fingers in one shot; the app sends only the best-quality finger with its `fingerPosition`. One check = one MOI call. This applies to enrollment, consent, `BIOMETRIC` steps and recovery.
- No SMS step in v1. Abuse of `enroll/start` is held back by app attestation and rate limits per IP and per national number.
- The CID NFIQ 2 minimum is a separate setting from the fingerprint-scanner minimum, calibrated on Phase 0 test data, because contactless prints score differently.
- Failure handling: max 3 fingerprint attempts (MOI calls) per 24h per national number, then the enrollment goes to `REVIEW` and new starts return 1509. Bad captures (1003/1004) never reach MOI and do not count.
- A start for an `ACTIVE` national number is a move to a new phone (§4.5, `kind: DEVICE_CHANGE`); a `REVOKED` one enrolls again from scratch; a `SUSPENDED` one gets 1502.

**Document step (built).** The app sends the SDK's result; the platform applies its own rules:

| Field (in the JWE) | Rule |
|---|---|
| `sdkVerdict` (`PASS` / `FAIL` / `REVIEW`, required) | `FAIL` → `SDK_REJECTED`; `REVIEW` → review |
| `ocrNationalNumber` | Must equal the entered number (by hash) → else `NUMBER_MISMATCH` / `NUMBER_UNREADABLE` |
| `expiryDate` (`YYYY-MM-DD`) | In the past → `DOCUMENT_EXPIRED` |
| `mrzValid` | `false` → `MRZ_INVALID` |
| `tamperScore` | Above `platform.cid.enrollment.max-tamper-score` → review (unset until the SDK's scale is known) |
| `ocrName`, `ocrDob` | Stored envelope-encrypted |

Any failure → `FAIL` (retry up to 3 scans); otherwise any review reason → `REVIEW` (stops, admin queue); else `PASS`.

### 4.2 Account opening consent

```mermaid
sequenceDiagram
    participant B as Service provider
    participant M as Motabiq
    participant C as Citizen (app)
    participant MOI as MOI backend
    B->>M: POST /api/v1/cid/consents (JWE) {nationalNumber, purpose, reference}
    M->>M: citizen ACTIVE? create consent PENDING
    M-->>B: 202 {consentId, status: PENDING, expiresAt}
    M->>C: Push "Provider X asks for your consent" (no PII)
    C->>M: GET /app/v1/consents/{id}
    C->>C: Citizen approves → contactless fingerprint → sign with device key
    C->>M: POST /app/v1/consents/{id}/decision {decision, jws, finger (JWE)}
    M->>M: verify JWS with device public key
    M->>MOI: verify(nationalNumber, fingerprint)
    MOI-->>M: MATCH + person data
    M->>M: project person data by the provider's field entitlements<br/>create binding token · bill consent_open
    M-->>B: webhook consent.approved {consentId, identity (JWE), qrPayload}
    B->>M: (alt) GET /api/v1/cid/consents/{id}
```

- On `NO_MATCH` the consent stays `PENDING` and the citizen can retry (max 3 attempts within the expiry). After the third failure: `REJECTED`, `reject_reason = BIOMETRIC_FAILED`.
- The MOI person data is used once to build the provider's response and is **not stored**.
- A citizen decline is `REJECTED`, `reject_reason = CITIZEN_DECLINED`. Rejected and expired consents are not billed.

### 4.3 Authenticator binding (QR)

1. On approval Motabiq creates a binding with a **one-time binding token** (5-min TTL). No TOTP secret exists yet.
2. The provider receives the QR **payload** (not an image) and renders it only inside an authenticated session (provider app, internet banking, branch or shop screen). Never by email, SMS or chat.
3. QR content (only the Yemen ID app understands it; it holds no secret):
   ```
   yemenid://bind?t={bindingToken}&p={providerCode}
   ```
4. The app scans it and calls `POST /app/v1/otp-bindings/claim {token}` (device-signed). Motabiq checks the token is unused, unexpired and belongs to this citizen, then:
   - generates a 160-bit TOTP secret and stores it envelope-encrypted;
   - returns the secret to the app as a JWE encrypted to the device's public key (`ECDH-ES+A256KW`, `A256GCM`);
   - marks the binding `CLAIMED` and the token dead;
   - revokes any older authenticator the citizen had for the same provider.
   The JWE payload is `{secret (base32), algorithm: SHA1, digits: 6, period: 30}`.
5. The app stores the secret in Keystore/Keychain and shows the first code. The customer types it in the provider's channel → the provider calls `POST /api/v1/cid/otp/verify` (JWE `{nationalNumber, code}`) → binding `ACTIVE`, `auth_otp` billed. A wrong or reused code is free and returns 422 / 1505; 5 wrong codes in a row lock the authenticator for 15 minutes (423 / 1506), 10 revoke it.
6. Re-issuing a QR requires a **new citizen approval**.

The provider never sees the secret. External authenticators (Google Authenticator) are out of scope for v1.

### 4.4 Transaction authentication

```mermaid
sequenceDiagram
    participant B as Service provider
    participant M as Motabiq
    participant C as Citizen (app)
    participant MOI as MOI backend
    B->>M: POST /api/v1/cid/challenges (JWE) {nationalNumber, actionType, display, requestedMethod?}
    M->>M: risk policy → ordered steps (never weaker than requested)
    M-->>B: 202 {challengeId, steps[], status: PENDING}
    loop each step in order
        alt PUSH
            M->>C: push → app shows details → approve → JWS over display_hash + method
            C->>M: POST /app/v1/challenges/{id}/decision {decision, jws}
        else BIOMETRIC
            M->>C: push → app shows details and opens contactless finger capture
            C->>M: POST /app/v1/challenges/{id}/decision {decision, jws, fingerprint (JWE)}
            M->>MOI: verify(nationalNumber, fingerprint)
        else OTP
            Note over B,M: Provider collects the 6-digit code itself
            B->>M: POST /api/v1/cid/otp/verify (JWE) {nationalNumber, code, challengeId}
        end
    end
    M-->>B: GET /api/v1/cid/challenges/{id} (webhooks later)
```

- **Consent first:** a provider can send confirmation requests only to a citizen who has approved a consent from that provider since their current enrollment (§4.2); otherwise 409 / 1513, nothing is held or billed.
- A step's answer is signed over the challenge's `displayHash` **and** the step's `method`.
- REJECT at any step ends the challenge (`REJECTED`); later steps are `SKIPPED` and refunded.
- A BIOMETRIC step allows 3 fingerprint attempts; after the third `NO_MATCH` the step and the challenge are `FAILED`.
- An OTP step is answered by the provider: `POST /api/v1/cid/otp/verify` with `{nationalNumber, code, challengeId}`. A challenge that needs OTP is refused with 409 / 1504 when the citizen has no authenticator for this provider.
- Unfinished challenges expire after 2 minutes **[DECIDE]**; the current step becomes `EXPIRED`, the rest `SKIPPED`, all refunded.

TOTP verification rules (RFC 6238): window ±1 step, reject `step ≤ last_used_step` (replay), 5 failures → binding `LOCKED` for 15 min, 10 → `REVOKED` **[DECIDE]**.

### 4.5 Device change / recovery (built)
New phone → full re-verification through the enrollment steps (§4.1): ID card + one contactless fingerprint at MOI + a new device key. There is no shortcut through the old phone, so a lost or broken phone is recovered the same way.

1. `POST /app/v1/enroll/start` for an `ACTIVE` national number answers `kind: DEVICE_CHANGE`. The old phone gets a push `DEVICE_CHANGE_STARTED` (no details) and **keeps working** until the move completes; an abandoned or failed move changes nothing.
2. `document` and `biometrics` as in §4.1, with the same limits (3 scans, 3 fingerprints per 24 h, then `REVIEW` — the admin queue shows the type *Move to new phone*). The MOI call is logged with channel `CID_DEVICE_CHANGE`.
3. `POST /app/v1/enroll/{id}/device` binds the new key. In the same transaction:
   - the old device becomes `REPLACED` (its signatures are refused from now on) and gets a push `DEVICE_REPLACED`, so the app can wipe its keys and secrets;
   - every `PENDING` challenge becomes `CANCELLED`: steps not decided are `SKIPPED` and refunded (1512), and the provider gets `challenge.cancelled` with `reason: DEVICE_CHANGED`;
   - every usable authenticator (`CLAIMED`, `ACTIVE`, `LOCKED`) gets a **new secret** encrypted to the new device's key; codes from the old phone stop working at once. Status, lock and failure counters are kept. A QR not claimed yet can still be claimed from the new phone;
   - each provider with an approved consent or an authenticator for the citizen gets `citizen.device_changed`;
   - pending consents stay pending and appear in the new phone's inbox;
   - the citizen keeps their enrollment date and level.

Response of `enroll/{id}/device` after a move:
```json
{ "deviceId": "0193…", "citizenStatus": "ACTIVE", "kind": "DEVICE_CHANGE",
  "authenticators": [ { "bindingId": "0193…", "providerName": "Example Telecom",
                        "encryptedSecret": "eyJ…(JWE ECDH-ES+A256KW to the new device key)",
                        "algorithm": "SHA1", "digits": 6, "period": 30 } ] }
```
The app stores each secret like a freshly claimed one (§4.3 step 5). For a first enrollment `kind` is `ENROLLMENT` and `authenticators` is empty.

**Blocked citizens.** `SUSPENDED` → 1502 at every step (support reactivates first). `REVOKED` → the next start is a fresh `ENROLLMENT`; old devices and authenticators stay revoked, so providers must ask for consent and bind again. Suspending or revoking from the admin portal also fails any enrollment or move in progress (`CITIZEN_SUSPENDED` / `CITIZEN_REVOKED`).

---

## 5. Service provider API — `/api/v1/cid/**`

Same conventions as the existing ICD: HTTP Basic `clientId:clientSecret`, IP allowlist, `X-Request-Id`, JSON UTF-8, error envelope `{errorCode, error, message}`. **JWE is mandatory** (`docs/PII_ENCRYPTION.md`) on every request that carries a national number and on every response that carries identity data; a plain body returns `400 / 1001`.

| Method | Path | Purpose | Billable op |
|---|---|---|---|
| POST | `/api/v1/cid/consents` | Ask the citizen for consent (built) | `consent_open` (held, kept on approval) |
| GET | `/api/v1/cid/consents/{consentId}` | Status + identity + QR (built) | — |
| POST | `/api/v1/cid/consents/{consentId}/cancel` | Provider cancels a pending request; refunded (built) | — |
| POST | `/api/v1/cid/challenges` | Ask the citizen to confirm an action (built) | per step, held, kept when earned (§9) |
| GET | `/api/v1/cid/challenges/{challengeId}` | Status, steps and signatures (built) | — |
| POST | `/api/v1/cid/otp/verify` | Verify a 6-digit code (built) | `auth_otp` (when accepted) |
| POST | `/api/v1/cid/otp-bindings/{id}/revoke` | Provider revokes authenticator binding (built) | — |
| POST | `/api/v1/cid/citizens/status` | Is this citizen enrolled and active? (number in JWE body) | **[DECIDE]** free with a rate limit, or billed |

### 5.1 Create consent
```http
POST /api/v1/cid/consents
Authorization: Basic …
X-Request-Id: 7f6c…
Content-Type: application/json

{ "encryptedPayload": "<JWE>" }
```
Plaintext inside the JWE:
```json
{
  "nationalNumber": "1234-5678-9012",
  "purpose": "SERVICE_REGISTRATION",
  "reference": "SIM-2026-000123",
  "requestedFields": ["person.demographics", "person.cards"]
}
```
```json
202 Accepted
{
  "consentId": "0193a6…",
  "status": "PENDING",
  "expiresAt": "2026-12-09T09:10:00Z"
}
```
Errors: `404 / 1501`, `423 / 1502`, `409 / 1503`, `402 / 1403`, `403 / 1202` (plan does not include `CITIZEN_ID/consent_open`), `400 / 1002` (unknown purpose) (§11). `requestedFields` can only narrow what the plan allows. `purpose` is one of `ACCOUNT_OPENING` (bank, wallet or telecom account), `SERVICE_REGISTRATION` (SIM line, insurance policy, utility, government service) or `KYC_UPDATE` (refresh data the provider holds). The plan's `consent_open` price is held in the wallet now and refunded unless the citizen approves.

### 5.2 Consent result (GET or webhook)
```json
{
  "consentId": "0193a6…",
  "status": "APPROVED",
  "decidedAt": "2026-12-09T09:03:12Z",
  "approvalMethod": "FINGERPRINT",
  "evidence": { "signature": "eyJhbGciOiJFUzI1NiJ9…", "deviceId": "0193…" },
  "fieldsReleased": ["person.demographics"],
  "identity": { "person": { "demographics": { "…": "…" } } },
  "authenticator": {
    "bindingId": "0193b2…",
    "status": "ISSUED",
    "qrPayload": "yemenid://bind?t=…&p=SABAFON",
    "qrExpiresAt": "2026-12-09T09:08:12Z"
  }
}
```
- `identity` = the MOI answer projected by the provider's plan (the same field rules as the verify API), narrowed by `requestedFields`. It is returned on every GET for **15 minutes** after approval, then deleted.
- `qrPayload` is returned while the token can still be claimed (5 minutes); after that `authenticator.status` only.
- A declined consent shows `status: REJECTED`, `rejectReason: CITIZEN_DECLINED` (or `BIOMETRIC_FAILED` after 3 non-matching fingerprints).
- **Open question:** encrypt `identity` to the provider (needs each provider's public key on file).

### 5.3 Create challenge (built)
Plaintext inside the JWE:
```json
{
  "nationalNumber": "1234-5678-9012",
  "actionType": "PAYMENT_NEW_RECIPIENT",
  "requestedMethod": "PUSH",
  "display": {
    "amount": "250000",
    "currency": "YER",
    "recipientName": "Ahmed S***",
    "recipientAccount": "****4521",
    "note": "First payment to a new recipient"
  },
  "reference": "TRX-88231"
}
```
```json
202 Accepted
{
  "challengeId": "0193c1…",
  "status": "PENDING",
  "actionType": "PAYMENT_NEW_RECIPIENT",
  "reference": "TRX-88231",
  "requestedMethod": "PUSH",
  "policyRaised": true,
  "steps": [
    { "order": 1, "method": "PUSH",      "status": "PENDING" },
    { "order": 2, "method": "BIOMETRIC", "status": "WAITING" }
  ],
  "expiresAt": "2026-12-09T09:05:00Z"
}
```
- The policy can **add or strengthen** steps (here a new recipient adds a fingerprint step after the push). It never weakens what the provider asked for.
- Every step's price is held now (402 / 1403 if the wallet cannot cover them all; 403 / 1202 if the plan lacks a step's operation).
- `GET /api/v1/cid/challenges/{id}` returns the same shape; each finished step carries `decidedAt` and, for PUSH and BIOMETRIC, the citizen's signed decision (`signature`).
- Errors: `404 / 1501`, `423 / 1502`, `409 / 1513` (the citizen has not approved a consent from this provider since enrolling), `409 / 1504` (OTP needed but no authenticator), `400 / 1002` (unknown `actionType` or display field).

### 5.4 Webhooks (built)

**Registering (client portal API, signed-in provider user):**

| Method | Path | Purpose |
|---|---|---|
| GET | `/portal-api/webhooks` | List endpoints (secrets never shown) |
| POST | `/portal-api/webhooks` | `{url, events?}` → endpoint + `secret` (shown once). Max 3 active |
| POST | `/portal-api/webhooks/{id}/rotate-secret` | New secret, shown once; the old one stops at once |
| POST | `/portal-api/webhooks/{id}/test` | Queue a `webhook.test` event |
| GET | `/portal-api/webhooks/{id}/deliveries` | Last 50 deliveries with status, attempts, response code, error |
| POST | `/portal-api/webhooks/deliveries/{deliveryId}/retry` | Send a dead delivery again |
| DELETE | `/portal-api/webhooks/{id}` | Disable the endpoint |

Support can read the same lists at `GET /admin/tenants/{tenantId}/webhooks[/{id}/deliveries]`.

**Events:** `consent.approved`, `consent.rejected`, `consent.expired`, `challenge.approved`, `challenge.rejected`, `challenge.failed`, `challenge.expired`, `challenge.cancelled`, `otp_binding.activated`, `otp_binding.locked`, `otp_binding.revoked`, `citizen.device_changed`, `webhook.test`. Later: `citizen.suspended`.

**Request:**
```http
POST {provider webhook url}
Content-Type: application/json
X-Motabiq-Event: consent.approved
X-Motabiq-Event-Id: 0193d4…
X-Motabiq-Timestamp: 1765270992
X-Motabiq-Signature: v1=hex(HMAC-SHA256(secret, timestamp + "." + body))

{ "eventId": "0193d4…", "type": "consent.approved", "createdAt": "2026-12-09T09:03:12Z",
  "data": { "consentId": "0193a6…", "status": "APPROVED", "purpose": "SERVICE_REGISTRATION",
            "reference": "SIM-2026-000123", "rejectReason": null } }
```
- `data` holds ids and statuses only (consents: consentId, status, purpose, reference, rejectReason · challenges: challengeId, status, actionType, reference, steps, and `reason` when cancelled · authenticator: bindingId, consentId, status, lockedUntil, reason · device change: consentIds, bindingId, changedAt). Fetch details with GET.
- A 2xx answer is delivered. Anything else, a timeout (5 s connect, 10 s total) or a refused address is retried after 1 m, 5 m, 15 m, 1 h and 6 h; then the delivery is `DEAD` and can be resent from the portal.
- Providers must check the signature, reject timestamps older than 5 minutes, and dedupe on `X-Motabiq-Event-Id` (a delivery can arrive twice).
- URLs must be `https` and resolve only to public addresses (no private, loopback, link-local or carrier-NAT ranges); this is checked at registration and before each delivery. Redirects are never followed.
- Providers that cannot receive webhooks poll the GET endpoints.

### 5.5 Portal screens and the support API (built)

**Client portal → Webhooks** (uses §5.4): endpoints table with *Send test*, *New secret* and *Disable*; the secret is shown once in a dialog; *Recent deliveries* for the selected endpoint (first active one by default, refreshed every 10 s) with *Resend* on failed ones; a *For your developers* card with the headers, a Node.js signature check and the rules above.

**Admin portal → Yemen ID** (`/admin/cid/**`; read: Super admin, Operation, Support, Auditor; write: Super admin, Operation):

| Method | Path | Purpose |
|---|---|---|
| GET | `/admin/cid/counts` | Active, enrolling, suspended, revoked citizens and enrollments waiting for review |
| GET | `/admin/cid/citizens?status&q&page&size` | Citizens, newest first; `q` = full national number (hash lookup), numbers masked `XXXX-XXXX-1234` |
| GET | `/admin/cid/citizens/{id}` | Citizen, devices and the last 20 enrollments |
| POST | `/admin/cid/citizens/{id}/status?status=` | `SUSPENDED` (from `ACTIVE`), `ACTIVE` (from `SUSPENDED`), `REVOKED` (from any but `REVOKED`; also revokes devices and authenticators) |
| GET | `/admin/cid/enrollments?status=REVIEW&page&size` | Review queue (default status `REVIEW`) |
| POST | `/admin/cid/enrollments/{id}/close` | `REVIEW` → `FAILED` with reason `CLOSED_BY_SUPPORT`; the citizen can start again |

Every change is written to the audit log (`/admin/**` writes). The client page also shows a read-only **Webhooks** card (`GET /admin/tenants/{tenantId}/webhooks[/{id}/deliveries]`, internal staff only).

### 5.6 Who approved whom (built)

**Support** (`/admin/cid/**`, same roles as §5.5). All filters optional, newest first, paged (`page`, `size` ≤ 100):

| Method | Path | Rows |
|---|---|---|
| GET | `/admin/cid/consents?providerId&citizenId&status` | provider, masked number, purpose, status, reference, requested / decided |
| GET | `/admin/cid/authenticators?providerId&citizenId&status` | provider, masked number, status (`ISSUED` = QR not scanned yet), used, issued / added |
| GET | `/admin/cid/challenges?providerId&citizenId&status` | provider, masked number, action, steps with their status, status, reference |
| GET | `/admin/cid/providers/{providerId}/counts` | approved / waiting / declined consents, authenticators in use, approved / waiting / other confirmations |

Shown on the client page (*Yemen ID* card), in a citizen's details (*Service providers*) and on the Yemen ID page (*Service providers* tab); a masked number opens the citizen.

**Client portal** (`/portal-api/cid/**`, the signed-in provider only): `GET /counts`, `/consents`, `/authenticators`, `/challenges` — the same rows without `providerId` and `citizenId`. The portal's *Yemen ID* page shows them.

---

## 6. App API — `/app/v1/**` on `app.motabiq.ai`

Separate security chain from `/api/v1` and `/admin`.

- **Before enrollment**: anonymous + app attestation token (`X-App-Attestation`: Play Integrity / App Attest) + rate limits per IP (10/hour) and per national number (5/day). Later enrollment steps also need `X-Enrollment-Token`.
- **After enrollment**: every request signed by the device key (§6.2).
- Biometrics and national numbers travel as JWE to the platform app key (§6.1).
- Until the real attestation checks exist, `platform.cid.attestation.mode=required` (the default) refuses every app; `off` is for development and test only.

### 6.1 App encryption key (built)

`GET /app/v1/crypto/key` (anonymous) returns `{kid, alg: "RSA-OAEP-256", enc: "A256GCM", jwk}`. The app encrypts each PII body as a compact JWE with that `kid` in the header and sends `{"encryptedPayload": "<JWE>"}`. An unknown `kid` returns 400 / 1001: fetch the key again.

### 6.2 Device signature `CID-Sig` (built)

```
Authorization: CID-Sig keyId={deviceId}, ts={unix seconds}, nonce={uuid}, sig={base64url}

signed text = METHOD + "\n" + PATH[?QUERY] + "\n" + ts + "\n" + nonce + "\n" + hex(sha256(body))
sig         = ECDSA P-256 with SHA-256, DER-encoded (Android Keystore / iOS SecKey default), base64url
```

Server checks, in order: header well-formed · |ts − now| ≤ 60 s · device `ACTIVE` · citizen `ACTIVE` (else 1502) · signature valid · nonce unused (`cid_app_nonces`, 5 min). Failures return 401 / 1101. The nonce is spent only after the signature checks out. Signed bodies are limited to 64 KB.

| Method | Path | Purpose |
|---|---|---|
| GET | `/app/v1/crypto/key` | App encryption key (built) |
| POST | `/app/v1/enroll/start` | Begin enrollment (built) |
| POST | `/app/v1/enroll/{id}/document` | SDK document result, JWE (built) |
| POST | `/app/v1/enroll/{id}/biometrics` | One converted fingerprint, JWE (built) |
| POST | `/app/v1/enroll/{id}/device` | Bind device key + push token (built) |
| GET | `/app/v1/inbox` | Pending consents and challenges (built) |
| GET | `/app/v1/consents/{id}` | Consent details incl. `displayHash` (built) |
| POST | `/app/v1/consents/{id}/decision` | Approve/reject with JWS (+ fingerprint JWE on approve) (built) |
| GET | `/app/v1/challenges/{id}` | Challenge details, steps, `currentMethod`, `displayHash` (built) |
| POST | `/app/v1/challenges/{id}/decision` | Answer the current `PUSH` or `BIOMETRIC` step with JWS (+ fingerprint JWE for BIOMETRIC) (built) |
| POST | `/app/v1/otp-bindings/claim` | Claim a binding token, receive the TOTP secret (JWE to device key) (built) |
| PUT | `/app/v1/device/push-token` | Refresh push token (built, signed) |
| GET | `/app/v1/history` | Citizen's own consent/approval history |
| POST | `/app/v1/report` | "I didn't request this" — flags challenge + notifies the provider |

**Decision JWS** (ES256 in the standard JOSE format, `kid` = deviceId; must be at most 5 minutes old), payload:
```json
{ "typ": "cid-decision", "id": "{consentId|challengeId}", "decision": "APPROVE",
  "displayHash": "sha256…", "method": "PUSH", "iat": 1765270992 }
```

**Push payload carries no PII** — only `{type, id}`; the app fetches details over the signed API. Types: `CONSENT`, `CHALLENGE`, `DEVICE_CHANGE_STARTED` (to the current phone when a move to another phone starts), `DEVICE_REPLACED` (to the old phone when the move completes).

### 6.3 Push notifications (built)

**Flow.** A service records the push in its own transaction (`cid_push_messages`, §3.12) and it is sent right after commit on a small thread pool, outside any database transaction. A sweeper (every 10 s) retries temporary errors after 5 s, 20 s and 1 min, then marks the push `FAILED`; a push older than its lifetime (10 min for requests, 24 h for security notices) is `EXPIRED` instead of sent. A push never fails the provider's call: the app also polls `GET /app/v1/inbox`.

**Token.** The app sends `{pushProvider, pushToken}` at `enroll/{id}/device` and whenever the push service gives it a new one (`PUT /app/v1/device/push-token`). `pushProvider` is `FCM` (Android, or iOS through Firebase) or `APNS` (iOS directly). A token the service rejects as dead is cleared until the app sends a new one.

**What is sent** (identical meaning on both services; no text, no PII):

| | FCM (HTTP v1) | APNs (HTTP/2) |
|---|---|---|
| Endpoint | `POST https://fcm.googleapis.com/v1/projects/{project}/messages:send` | `POST https://api.push.apple.com/3/device/{token}` |
| Auth | OAuth token from the service account (scope `firebase.messaging`), cached ~55 min | ES256 JWT (`kid` = key id, `iss` = team id) from the `.p8` key, reused 40 min |
| Visible part | `android.notification.title_loc_key` / `body_loc_key`, `channel_id: yemen_id`, `tag: {id}`; `priority: HIGH`, `ttl`. An `apns` block with the same keys serves iOS apps on FCM | `aps.alert.title-loc-key` / `loc-key`, `sound: default`, `thread-id: yemen_id`; headers `apns-push-type: alert`, `apns-priority: 10`, `apns-expiration`, `apns-id = messageId` |
| Data | `data: {type, id, messageId}` | top-level `type`, `id`, `messageId` |

The app dedupes on `messageId` (a push may arrive twice after a restart) and always reloads from the signed API — the push only says *look*.

**Localization keys the app must define** (Android string resources and iOS `Localizable.strings`); suggested text:

| Key | English | العربية |
|---|---|---|
| `yid_push_consent_title` / `_body` | Approval needed / A service provider is asking for your approval. Open Yemen ID to review. | مطلوب موافقتك / جهة خدمة تطلب موافقتك. افتح تطبيق الهوية اليمنية للمراجعة. |
| `yid_push_challenge_title` / `_body` | Confirm a request / Please confirm a request from your service provider. | تأكيد طلب / يُرجى تأكيد طلب من جهة الخدمة. |
| `yid_push_device_change_started_title` / `_body` | Setting up on a new phone / Your Yemen ID is being set up on another phone. If this wasn't you, contact support. | إعداد على هاتف جديد / يجري إعداد هويتك اليمنية على هاتف آخر. إن لم تكن أنت، تواصل مع الدعم. |
| `yid_push_device_replaced_title` / `_body` | Moved to a new phone / Your Yemen ID now works on your new phone only. | نُقلت إلى هاتف جديد / تعمل هويتك اليمنية الآن على هاتفك الجديد فقط. |

On `DEVICE_REPLACED` the app should also delete its device key and authenticator secrets.

**Configuration** (unset = provider skipped):

| Variable | Value |
|---|---|
| `PLATFORM_CID_PUSH_FCM_CREDENTIALS_FILE` or `…_FCM_CREDENTIALS_BASE64` | Firebase service-account JSON (role *Firebase Cloud Messaging API Admin*), as a mounted file or base64 |
| `PLATFORM_CID_PUSH_FCM_PROJECT_ID` | Optional; defaults to the JSON's `project_id` |
| `PLATFORM_CID_PUSH_APNS_TEAM_ID`, `…_APNS_KEY_ID`, `…_APNS_BUNDLE_ID` | Apple team id, the `.p8` key's id, the app's bundle id |
| `PLATFORM_CID_PUSH_APNS_PRIVATE_KEY_FILE` or `…_APNS_PRIVATE_KEY_BASE64` | The `.p8` key |
| `PLATFORM_CID_PUSH_APNS_ENVIRONMENT` | `production` (default) or `sandbox` for development builds |

HMS (Huawei phones without Google services) is still **[DECIDE]**; HMS devices are recorded as skipped and use the inbox.

---

## 7. Mobile app requirements

The app lives in its own repository, **`motabiq_mobile`** (github.com/shijazi88/motabiq_mobile, Flutter); its README covers running it against a local backend from this repo and the tests. Built so far: everything below except the vendor SDK, push wiring, attestation and screenshot blocking.

| Area | Requirement |
|---|---|
| Biometric SDK | Contactless finger capture with finger liveness (presentation attack detection), quality score, best-finger selection and conversion to MOI's format (§7.1); ID document capture with OCR/MRZ + tamper checks. Face capture arrives in Phase 4. **[DECIDE]** vendor, after the Phase 0 match-rate test |
| Key storage | Android Keystore (StrongBox when available) / iOS Secure Enclave; key non-exportable, user-auth-bound for approvals |
| Attestation | Play Integrity + Key Attestation (Android), App Attest (iOS) |
| Local unlock | App PIN + device biometric to open the app; a fresh contactless fingerprint is required for consent and `BIOMETRIC` steps |
| Authenticator | RFC 6238 TOTP; secret received only through `otp-bindings/claim`, stored in Keystore/Keychain; screenshot blocking on the code screen |
| Hardening | Root/jailbreak detection, certificate pinning, no PII in logs or push |
| Languages | Arabic (RTL, default) + English |
| Offline | TOTP codes work offline; everything else needs network |
| Push | FCM + APNs (§6.3): send the token at device binding and on refresh, define the localization keys, dedupe on `messageId`, wipe keys on `DEVICE_REPLACED`; **[DECIDE]** Huawei HMS for devices without Google services |

### 7.1 Fingerprint output the SDK must produce

The converted image goes through the same server checks as today's fingerprint scanners, so the SDK output must meet them:

| Rule | Requirement |
|---|---|
| Container | WSQ (compression ≤ 15:1), or PNG colour type 0 (8-bit greyscale). No palette, RGB, RGBA or grey+alpha |
| Resolution | 500 ppi contact-equivalent (a PNG `pHYs` chunk, if present, must say 490–510 ppi) |
| Size | 200–2000 px per side; ≤ 2 MB decoded |
| Appearance | Dark ridges on a light background, as a contact scanner produces (the vendor inverts and flattens the phone image) |
| Content | Not blank; at least 25 % of the image contains ridge texture |
| Quality | NFIQ 2 at or above the CID minimum (calibrated in Phase 0) |

---

## 8. Risk policy (default seed for `cid_risk_policies`)

Sector-neutral, so banks, telecom operators, insurers and government services share one list **[DECIDE]**:

| Action | Examples | Risk | Steps (in order) |
|---|---|---|---|
| `LOGIN` | Sign in, view a balance or statement | Low | `OTP` |
| `PAYMENT` | Payment to a saved recipient, own accounts, bill payment | Medium | `PUSH` |
| `PAYMENT_NEW_RECIPIENT` | First payment to someone new; an amount above the provider's limit | High | `PUSH`, then `BIOMETRIC` |
| `CREDENTIAL_CHANGE` | PIN or password change, card issue, SIM replacement | High | `BIOMETRIC` |
| `LIMIT_CHANGE` | Raising transaction or spending limits | High | `BIOMETRIC` |
| `PROFILE_CHANGE` | Phone, email or address change | Medium | `PUSH` |
| `OTHER` | Anything else | Medium | `PUSH` |
| Device change, recovery, onboarding consent | — | Critical | Full re-verification (document + fingerprint at MOI) |

Rules (built in `RiskPolicy`):
- Methods rank `OTP` (1) < `PUSH` (2) < `BIOMETRIC` (3).
- A provider's `requestedMethod` stronger than every default step is added; a weaker one changes nothing. The response says `policyRaised: true` when the steps are stronger than requested.
- Once a device-signed step exists, `OTP` is dropped.
- The platform floor can never be lowered.

---

## 9. Billing

Use the existing pipeline: **service_operations (price) → plan_entitlements (override) → transaction → billing_events → wallet debit**. Add a new service and operations (codes follow the existing lowercase style, e.g. `verify`):

```sql
-- V3x__seed_cid_catalog.sql (sketch)
insert into service_definitions (id, code, name, connector_key, active, created_at)
values ('…', 'CITIZEN_ID', 'Yemen ID Citizen App', 'CITIZEN_ID', true, now(6));

-- default_unit_price values are placeholders — set by business
insert into service_operations (id, service_id, code, name, default_unit_price, currency, active, created_at) values
 ('…','…','auth_bio',     'Biometric confirmation',   0, 'YER', true, now(6)),
 ('…','…','auth_otp',     'OTP confirmation',         0, 'YER', true, now(6)),
 ('…','…','auth_push',    'Push approval',            0, 'YER', true, now(6)),
 ('…','…','consent_open', 'Account opening bundle',   0, 'YER', true, now(6)),
 ('…','…','doc_verify',   'Document verification',    0, 'YER', true, now(6)),
 ('…','…','device_rebind','Device re-binding',        0, 'YER', true, now(6));
```

**Rule: billed only on success.** Expired requests, provider failures, MOI errors and rejected captures are free, as with today's verification.

| Business price level | Operation code | Billed when |
|---|---|---|
| L1 Biometric | `auth_bio` | Once per `BIOMETRIC` step when MOI has given a verdict: a `MATCH`, or the third `NO_MATCH` (same rule as today's verification, where a non-match is billed). A citizen REJECT before any verdict, bad captures (1003/1004) and MOI errors are free |
| L2 Authentication | `auth_otp` | A code is accepted. Wrong codes are free |
| L3 Push approval | `auth_push` | The citizen answers the push (approve or reject). Expired, skipped or undelivered pushes are free |
| Account opening bundle | `consent_open` | The consent is `APPROVED` (includes the MOI match). Rejected, expired and cancelled consents are free |
| Document verification (standalone) | `doc_verify` | A check returns a result **[DECIDE]** whether this is sold standalone in v1 |
| Device re-binding | `device_rebind` | A re-binding succeeds — charged to **[DECIDE]** the citizen's primary provider or platform cost. Until decided: platform cost, not billed (the move is built, §4.5) |
| Monthly subscription | existing `plans.base_fee_minor` | Monthly per tenant |
| Setup fee | manual wallet ledger entry (existing admin top-up/adjust flow) | One-time |
| Volume packages | `plan_entitlements.unit_price_override` + `monthly_quota` | Per plan |

Implementation notes:
- Each billable CID action creates a row in the existing `transactions` table (new `operation_id`), so `billing_events.uk_billing_transaction` keeps preventing double charges.
- A two-step challenge produces one transaction per billed step (e.g. `auth_push` + `auth_bio`).
- Wallet: reserve with `WalletService.reserve` when the step starts; release the reservation when it ends without success.
- Enrollment is **free for the citizen**; the MOI cost at enrollment is platform cost **[DECIDE]** (or charged to the first consenting provider via the bundle).
- Reports: extend `TenantReportsController` with per-operation counts for the CID service.

---

## 10. Security & compliance checklist

- [ ] MOI agreement covers citizen enrollment and authentication use; Central Bank approval for the authentication service
- [ ] Infrastructure prerequisites in §2.2 done (firewall, Full strict TLS, app hostname, rate limits)
- [ ] All PII at rest encrypted (envelope encryption, master key outside the DB, §2.3); national number searchable only by HMAC hash
- [ ] No biometric images, templates or MOI identity data stored for CID
- [ ] TOTP secrets encrypted at rest; never logged; delivered only to the device, encrypted to its key; never seen by the provider
- [ ] Binding token one-time, 5-min TTL, dead after the first claim
- [ ] Device key non-exportable, attestation verified at binding
- [ ] All decisions signed by the device (JWS) and stored as evidence for disputes
- [ ] "What you see is what you sign": `display_hash` in signature must match stored challenge
- [ ] Push and webhook payloads contain no PII
- [ ] Webhook URLs limited to public https addresses (SSRF guard), no redirects
- [ ] Replay protection: nonce + timestamp on app API, `last_used_step` on TOTP, event ID on webhooks
- [ ] Rate limits: enrollment per national number/IP; OTP verify per binding; challenges per citizen per minute; citizen status checks per provider
- [ ] Finger liveness on every capture; existing image rules + CID NFIQ 2 minimum on every print
- [ ] Field-level entitlements decide which identity fields each provider receives (reuse projector)
- [ ] Full audit trail: who requested, what was shown, who approved, from which device, when
- [ ] Provider- and citizen-facing messages never name MOI, HTTP details or internal components
- [ ] Citizen can see their history and report unrecognised requests
- [ ] Data retention and deletion policy for enrollment document images **[DECIDE]**
- [ ] Penetration test before pilot

---

## 11. Error codes (new)

Same envelope and numbering as the existing API: `{"errorCode": 1501, "error": "CITIZEN_NOT_ENROLLED", "message": "…"}`. The `15xx` range is new to CID; existing codes keep their meaning.

| HTTP | Code | Name | Meaning |
|---|---|---|---|
| 404 | 1501 | `CITIZEN_NOT_ENROLLED` | No active Yemen ID for this national number |
| 423 | 1502 | `CITIZEN_SUSPENDED` | Citizen suspended or revoked |
| 409 | 1503 | `CONSENT_ALREADY_PENDING` | Same provider already has a pending consent |
| 409 | 1504 | `NO_ACTIVE_BINDING` | OTP requested but no active authenticator for this provider |
| 422 | 1505 | `OTP_INVALID` | Wrong or reused code |
| 423 | 1506 | `OTP_LOCKED` | Too many failures |
| 410 | 1507 | `CHALLENGE_EXPIRED` | Past expiry |
| 410 | 1508 | `BINDING_TOKEN_EXPIRED` | QR token expired or already claimed |
| 429 | 1509 | `ENROLLMENT_ATTEMPTS_EXCEEDED` | 3 fingerprint attempts in 24 h for this national number |
| 410 | 1510 | `ENROLLMENT_EXPIRED` | Enrollment session older than 30 min |
| 409 | 1511 | `CONSENT_DECLINED` | Recorded on the transaction of a declined consent (refunded) |
| 409 | 1512 | `CHALLENGE_CANCELLED` | Recorded on the refunded steps of a challenge cancelled by the platform (e.g. a move to a new phone) |
| 409 | 1513 | `CONSENT_REQUIRED` | Confirmation requested for a citizen who has not approved a consent from this provider since enrolling |
| 422 | 1514 | `REAL_FINGERPRINTS_OFF` | App-side only: the server takes demo fingerprints only (`PLATFORM_CID_REAL_FINGERPRINTS=false`); nothing is sent to MOI and the attempt does not count |
| 400 | 1001 | `BAD_REQUEST` | Existing: plaintext body or undecryptable JWE |
| 400 | 1003 / 1004 | existing | Fingerprint quality / format rejected (not billed) |
| 402 | 1403 | `INSUFFICIENT_FUNDS` | Existing wallet rule |
| 503 | 2104 | `PUSH_UNAVAILABLE` | Reserved: a push failure never fails the provider's call (the app polls its inbox, §6.3) |
| 503 | 2101–2103 | existing | MOI error / timeout / unavailable (not billed) |

---

## 12. Non-functional targets (proposed)

| Item | Target |
|---|---|
| Service provider API p95 latency (create consent/challenge) | < 500 ms (excl. citizen action) |
| Push delivery p95 | < 5 s |
| `BIOMETRIC` step end-to-end p95 | < 4 s after capture (depends on MOI) |
| Availability | Same SLO as current verify API |
| Scale (v1 design point) | **[DECIDE]** citizens / daily challenges |

---

## 13. Delivery backlog

**Phase 0 — Prerequisites**
1. MOI agreement for citizen enrollment and authentication; Central Bank approval
2. Shortlist SDK vendors; run a contactless match-rate test against the test registry with converted prints **[DECIDE]** pass threshold
3. Calibrate the CID NFIQ 2 minimum from the test data
4. Infrastructure hardening (§2.2): cloud firewall, Full strict TLS, `app.motabiq.ai`, Cloudflare rules, push accounts
5. Key management: `KeyProvider` interface + option A for dev/test; ask regulators about option C vs B (§2.3)
6. Name decision

**Phase 1 — App & enrollment**
7. Package skeleton (`citizenid`, `docverify`, `notify`)
8. Migrations: citizens, devices, documents, app nonces
9. Enrollment API + MOI fingerprint verification via existing gateway
10. Device key binding + attestation verification
11. Push module (FCM/APNs) + token management (built; needs the accounts)
12. Mobile app: onboarding, document, contactless finger capture, PIN, inbox shell (built in Flutter with a demo SDK; real SDK, push and attestation open)
13. Admin portal: citizens list, review queue, suspend/revoke (built)

**Phase 2 — Provider consent & binding**
14. Migrations: consents, otp_bindings, webhooks
15. `/api/v1/cid/consents` + app decision with fingerprint + JWS verification + MOI identity projection
16. Binding token, `otp-bindings/claim`, TOTP secret delivery, `/otp/verify`, lockout
17. Built-in authenticator in the app
18. Webhook delivery + retries + portal API + portal screen (built)
19. Catalog seed + billing for `consent_open`, `auth_otp`
20. Pilot with one service provider (sandbox → production)

**Phase 3 — Transaction authentication**
21. Migrations: challenges, challenge steps (built); per-provider risk policies (open)
22. `/api/v1/cid/challenges` with the step-based policy engine (built)
23. `PUSH` and `BIOMETRIC` (fingerprint) steps; OTP step through the code check (built)
24. Billing for `auth_push`, `auth_bio` (built), `device_rebind` (open — platform cost until decided); tenant reports
25. Device change / recovery flow (built)
26. Postman collection + ICD update (`docs/ICD.md` new chapter) + provider handover doc
27. Security review + pen test

**Phase 4 — Face (when the MOI team adds face matching)**
28. Face capture with liveness in the app; face-to-document check
29. Face as a `BIOMETRIC` option; `enrollment_level = DOC_FACE_FINGER`

---

## 14. Open questions for the team

1. Final internal name (`CITIZEN_ID`?) and public API prefix.
2. MOI agreement scope and Central Bank approval: who leads, and the timeline.
3. SDK vendor (details requested from the provider), and the match-rate threshold that counts as a pass in the Phase 0 test.
4. Huawei HMS support for the Yemeni market?
5. Regulators' answer on a foreign cloud KMS, which picks option C or B for production (§2.3).
6. Who pays the MOI cost at enrollment and at device re-binding.
7. Consent and challenge expiry times; OTP lockout thresholds.
8. Is the citizen status check free (rate-limited) or billed?
9. Pilot service provider and target date.
10. Final list of consent purposes (now `ACCOUNT_OPENING`, `SERVICE_REGISTRATION`, `KYC_UPDATE`) and whether purposes differ by sector.
11. Should the consent identity be encrypted to the provider? That needs each provider's public key on file.
12. CID prices per operation (seeded at 0) and which plans include them.
13. Final list of action types (§8), and whether providers need standing policy overrides (amount thresholds) or per-request `requestedMethod` is enough.

Resolved: no SMS step in v1; one finger per check; JWE mandatory; fingerprint first, face in Phase 4.
