import { api } from "@/lib/api";

type Page<T> = { content: T[]; totalElements: number; number: number; size: number };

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
  citizenId: string;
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
