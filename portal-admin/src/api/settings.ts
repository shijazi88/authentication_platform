import { api } from "@/lib/api";
import type { ImageValidationSettings, ResilienceSettings, BreakerStatus, QualityServiceStatus, DevicePolicySettings } from "@/types/api";

export type SettingEnvelope<T> = {
  value: T;
  updatedBy: string | null;
  updatedAt: string | null;
};

export async function getImageValidationSettings(): Promise<SettingEnvelope<ImageValidationSettings>> {
  const { data } = await api.get<SettingEnvelope<ImageValidationSettings>>(
    "/admin/settings/image-validation",
  );
  return data;
}

export async function updateImageValidationSettings(
  value: ImageValidationSettings,
): Promise<SettingEnvelope<ImageValidationSettings>> {
  const { data } = await api.put<SettingEnvelope<ImageValidationSettings>>(
    "/admin/settings/image-validation",
    value,
  );
  return data;
}

export async function getQualityServiceStatus(): Promise<QualityServiceStatus> {
  const { data } = await api.get<QualityServiceStatus>("/admin/settings/image-validation/quality-service");
  return data;
}

// ── Service protection (circuit breaker + retry) ─────────────────────────────


export async function getResilienceSettings(): Promise<SettingEnvelope<ResilienceSettings>> {
  const { data } = await api.get<SettingEnvelope<ResilienceSettings>>("/admin/settings/resilience");
  return data;
}

export async function updateResilienceSettings(
  value: ResilienceSettings,
): Promise<SettingEnvelope<ResilienceSettings>> {
  const { data } = await api.put<SettingEnvelope<ResilienceSettings>>("/admin/settings/resilience", value);
  return data;
}

export async function getResilienceStatus(): Promise<BreakerStatus[]> {
  const { data } = await api.get<BreakerStatus[]>("/admin/settings/resilience/status");
  return data;
}

export async function resetCircuitBreaker(connector?: string): Promise<BreakerStatus[]> {
  const { data } = await api.post<BreakerStatus[]>(
    "/admin/settings/resilience/reset",
    null,
    { params: connector ? { connector } : {} },
  );
  return data;
}

// ── Capture device policy ───────────────────────────────────────────────────

export async function getDevicePolicy(): Promise<SettingEnvelope<DevicePolicySettings>> {
  const { data } = await api.get<SettingEnvelope<DevicePolicySettings>>("/admin/settings/device-policy");
  return data;
}

export async function updateDevicePolicy(value: DevicePolicySettings): Promise<SettingEnvelope<DevicePolicySettings>> {
  const { data } = await api.put<SettingEnvelope<DevicePolicySettings>>("/admin/settings/device-policy", value);
  return data;
}

// ── Yemen ID enrollment limits ──────────────────────────────────────────────

export type CidEnrollmentLimits = {
  maxFingerprintAttemptsPerDay: number;
  maxStartsPerNumberPerDay: number;
  maxStartsPerIpPerHour: number;
  maxDocumentAttempts: number;
};

/** The limits in force, plus the server configuration that applies when nothing is saved. */
export type CidLimitsEnvelope = SettingEnvelope<CidEnrollmentLimits> & { defaults: CidEnrollmentLimits };

export async function getCidEnrollmentLimits(): Promise<CidLimitsEnvelope> {
  const { data } = await api.get<CidLimitsEnvelope>("/admin/settings/cid-enrollment-limits");
  return data;
}

export async function updateCidEnrollmentLimits(value: CidEnrollmentLimits): Promise<CidLimitsEnvelope> {
  const { data } = await api.put<CidLimitsEnvelope>("/admin/settings/cid-enrollment-limits", value);
  return data;
}
