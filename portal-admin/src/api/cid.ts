import { api } from "@/lib/api";
import { tenantApi } from "@/lib/tenantApi";

export type Page<T> = { content: T[]; totalElements: number; number: number; size: number };

export type CitizenStatus = "PENDING" | "ACTIVE" | "SUSPENDED" | "REVOKED";
export const CITIZEN_STATUSES: CitizenStatus[] = ["ACTIVE", "PENDING", "SUSPENDED", "REVOKED"];

export type CidCounts = { active: number; pending: number; suspended: number; revoked: number; reviewQueue: number };

export type CitizenSummary = {
  id: string;
  /** Last 4 digits only, e.g. XXXX-XXXX-0424 */
  maskedNationalNumber: string;
  status: CitizenStatus;
  enrollmentLevel: string;
  devicePlatform: string | null;
  deviceLastSeenAt: string | null;
  enrolledAt: string | null;
  createdAt: string;
};

export type EnrollmentSummary = {
  id: string;
  /** Null once the citizen was removed because the enrollment was never finished. */
  citizenId: string | null;
  maskedNationalNumber: string;
  /** ENROLLMENT, or DEVICE_CHANGE when an active Yemen ID moves to a new phone. */
  kind: "ENROLLMENT" | "DEVICE_CHANGE";
  status: string;
  failureReason: string | null;
  documentAttempts: number;
  fingerprintAttempts: number;
  createdAt: string;
  completedAt: string | null;
};

export type CitizenDetail = {
  citizen: CitizenSummary;
  devices: {
    id: string;
    platform: string;
    pushProvider: string | null;
    /** False after the push service rejected the token, until the app sends a new one. */
    hasPushToken: boolean;
    status: string;
    boundAt: string;
    lastSeenAt: string | null;
  }[];
  enrollments: EnrollmentSummary[];
  /** Last 20 pushes to the citizen's phones (no content — type and outcome only). */
  notifications: {
    type: string;
    provider: string | null;
    status: "PENDING" | "SENDING" | "SENT" | "FAILED" | "SKIPPED" | "EXPIRED";
    attempts: number;
    lastError: string | null;
    createdAt: string;
    sentAt: string | null;
  }[];
};

export async function getCidCounts(): Promise<CidCounts> {
  const { data } = await api.get<CidCounts>("/admin/cid/counts");
  return data;
}

/** {@code q} must be a full national number (searched by hash); otherwise filter by status. */
export async function listCitizens(f: {
  status?: CitizenStatus;
  q?: string;
  page?: number;
  size?: number;
}): Promise<Page<CitizenSummary>> {
  const params = new URLSearchParams();
  if (f.status) params.set("status", f.status);
  if (f.q?.trim()) params.set("q", f.q.trim());
  params.set("page", String(f.page ?? 0));
  params.set("size", String(f.size ?? 25));
  const { data } = await api.get<Page<CitizenSummary>>(`/admin/cid/citizens?${params}`);
  return data;
}

export async function getCitizen(id: string): Promise<CitizenDetail> {
  const { data } = await api.get<CitizenDetail>(`/admin/cid/citizens/${id}`);
  return data;
}

export async function setCitizenStatus(id: string, status: CitizenStatus): Promise<CitizenDetail> {
  const { data } = await api.post<CitizenDetail>(`/admin/cid/citizens/${id}/status?status=${status}`);
  return data;
}

export async function listReviewQueue(page = 0, size = 25): Promise<Page<EnrollmentSummary>> {
  const { data } = await api.get<Page<EnrollmentSummary>>(
    `/admin/cid/enrollments?status=REVIEW&page=${page}&size=${size}`,
  );
  return data;
}

export async function closeReview(id: string): Promise<EnrollmentSummary> {
  const { data } = await api.post<EnrollmentSummary>(`/admin/cid/enrollments/${id}/close`);
  return data;
}

// ---- Relationships between service providers and citizens (spec §5.6) ----

export type CidConsentRow = {
  id: string;
  /** Empty in the client portal: a provider only sees its own records. */
  providerId: string | null;
  providerCode: string | null;
  providerName: string | null;
  /** Empty in the client portal (the internal id would let providers link customers). */
  citizenId: string | null;
  maskedNationalNumber: string;
  purpose: string;
  status: "PENDING" | "APPROVED" | "REJECTED" | "EXPIRED" | "CANCELLED";
  reference: string | null;
  rejectReason: string | null;
  createdAt: string;
  decidedAt: string | null;
};

export type CidAuthenticatorRow = {
  id: string;
  providerId: string | null;
  providerCode: string | null;
  providerName: string | null;
  citizenId: string | null;
  maskedNationalNumber: string;
  consentId: string;
  status: "ISSUED" | "CLAIMED" | "ACTIVE" | "LOCKED" | "REVOKED";
  /** At least one code was accepted. */
  used: boolean;
  lockedUntil: string | null;
  createdAt: string;
  claimedAt: string | null;
};

export type CidChallengeRow = {
  id: string;
  providerId: string | null;
  providerCode: string | null;
  providerName: string | null;
  citizenId: string | null;
  maskedNationalNumber: string;
  actionType: string;
  status: "PENDING" | "APPROVED" | "REJECTED" | "FAILED" | "EXPIRED" | "CANCELLED";
  reference: string | null;
  steps: { method: string; status: string }[];
  createdAt: string;
  decidedAt: string | null;
};

export type CidProviderCounts = {
  consentsApproved: number;
  consentsPending: number;
  consentsDeclined: number;
  authenticators: number;
  confirmationsApproved: number;
  confirmationsPending: number;
  confirmationsOther: number;
};

export type RelationFilter = { providerId?: string; citizenId?: string; page?: number; size?: number };

function relationParams(f: RelationFilter) {
  const p = new URLSearchParams();
  if (f.providerId) p.set("providerId", f.providerId);
  if (f.citizenId) p.set("citizenId", f.citizenId);
  p.set("page", String(f.page ?? 0));
  p.set("size", String(f.size ?? 25));
  return p;
}

export async function listCidConsents(f: RelationFilter): Promise<Page<CidConsentRow>> {
  const { data } = await api.get<Page<CidConsentRow>>(`/admin/cid/consents?${relationParams(f)}`);
  return data;
}

export async function listCidAuthenticators(f: RelationFilter): Promise<Page<CidAuthenticatorRow>> {
  const { data } = await api.get<Page<CidAuthenticatorRow>>(`/admin/cid/authenticators?${relationParams(f)}`);
  return data;
}

export async function listCidChallenges(f: RelationFilter): Promise<Page<CidChallengeRow>> {
  const { data } = await api.get<Page<CidChallengeRow>>(`/admin/cid/challenges?${relationParams(f)}`);
  return data;
}

export async function getProviderCidCounts(providerId: string): Promise<CidProviderCounts> {
  const { data } = await api.get<CidProviderCounts>(`/admin/cid/providers/${providerId}/counts`);
  return data;
}

// Client portal: the signed-in provider's own records.

export async function myCidCounts(): Promise<CidProviderCounts> {
  const { data } = await tenantApi.get<CidProviderCounts>("/portal-api/cid/counts");
  return data;
}

export async function myCidConsents(page = 0, size = 25): Promise<Page<CidConsentRow>> {
  const { data } = await tenantApi.get<Page<CidConsentRow>>(`/portal-api/cid/consents?page=${page}&size=${size}`);
  return data;
}

export async function myCidAuthenticators(page = 0, size = 25): Promise<Page<CidAuthenticatorRow>> {
  const { data } = await tenantApi.get<Page<CidAuthenticatorRow>>(`/portal-api/cid/authenticators?page=${page}&size=${size}`);
  return data;
}

export async function myCidChallenges(page = 0, size = 25): Promise<Page<CidChallengeRow>> {
  const { data } = await tenantApi.get<Page<CidChallengeRow>>(`/portal-api/cid/challenges?page=${page}&size=${size}`);
  return data;
}

// ---- support trail: enrollments and fingerprint checks (V35)

export const ENROLLMENT_STATUSES = ["STARTED", "DOCUMENT_OK", "BIOMETRIC_OK", "COMPLETED", "REVIEW", "FAILED"] as const;
export type EnrollmentStatus = (typeof ENROLLMENT_STATUSES)[number];

/** Every enrollment (or one status), newest first. */
export async function listEnrollments(params: { status?: EnrollmentStatus; page?: number; size?: number }):
    Promise<Page<EnrollmentSummary>> {
  const { data } = await api.get<Page<EnrollmentSummary>>("/admin/cid/enrollments", {
    params: { status: params.status || undefined, page: params.page ?? 0, size: params.size ?? 25 },
  });
  return data;
}

export const CHECK_FLOWS = ["ENROLLMENT", "DEVICE_CHANGE", "CONSENT", "CHALLENGE"] as const;
export type CheckFlow = (typeof CHECK_FLOWS)[number];
export const CHECK_OUTCOMES = [
  "MATCH", "NO_MATCH", "NOT_FOUND", "MOI_ERROR", "QUALITY_REJECTED", "REAL_OFF", "DEMO_MATCH", "DEMO_NO_MATCH", "PENDING",
] as const;
export type CheckOutcome = (typeof CHECK_OUTCOMES)[number];

/** One fingerprint the app sent: quality figures and MOI's answer. The image is never stored. */
export type FingerprintCheck = {
  id: string;
  createdAt: string;
  flow: CheckFlow;
  flowId: string | null;
  citizenId: string | null;
  maskedNationalNumber: string;
  providerId: string | null;
  providerCode: string | null;
  providerName: string | null;
  fingerPosition: number | null;
  demo: boolean;
  imageFormat: string | null;
  imageWidth: number | null;
  imageHeight: number | null;
  imageBytes: number | null;
  ppi: number | null;
  wsqRatio: number | null;
  nfiq2: number | null;
  qualityStatus: string | null;
  qualityMessage: string | null;
  outcome: CheckOutcome | string;
  errorCode: number | null;
  errorMessage: string | null;
  /** The MOI call log's transaction id (raw request/response). */
  moiRequestId: string | null;
  moiDurationMs: number | null;
};

export async function listFingerprintChecks(params: {
  flow?: CheckFlow;
  outcome?: CheckOutcome;
  citizenId?: string;
  flowId?: string;
  providerId?: string;
  page?: number;
  size?: number;
}): Promise<Page<FingerprintCheck>> {
  const { data } = await api.get<Page<FingerprintCheck>>("/admin/cid/fingerprint-checks", {
    params: {
      flow: params.flow || undefined,
      outcome: params.outcome || undefined,
      citizenId: params.citizenId || undefined,
      flowId: params.flowId || undefined,
      providerId: params.providerId || undefined,
      page: params.page ?? 0,
      size: params.size ?? 25,
    },
  });
  return data;
}
