import { api } from "@/lib/api";
import { tenantApi } from "@/lib/tenantApi";

/** Event types a provider can subscribe to (backend WebhookEvents). */
export const WEBHOOK_EVENTS = [
  "consent.approved",
  "consent.rejected",
  "consent.expired",
  "challenge.approved",
  "challenge.rejected",
  "challenge.failed",
  "challenge.expired",
  "challenge.cancelled",
  "otp_binding.activated",
  "otp_binding.locked",
  "otp_binding.revoked",
  "citizen.device_changed",
] as const;

export type WebhookEndpoint = {
  id: string;
  url: string;
  /** null = all events */
  events: string[] | null;
  active: boolean;
  createdBy: string | null;
  createdAt: string;
  /** Only when the endpoint is created or its secret rotated. */
  secret?: string;
};

export type WebhookDeliveryStatus = "PENDING" | "DELIVERED" | "DEAD";

export type WebhookDelivery = {
  id: string;
  eventId: string;
  eventType: string;
  status: WebhookDeliveryStatus;
  attempts: number;
  responseCode: number | null;
  lastError: string | null;
  nextRetryAt: string | null;
  createdAt: string;
  deliveredAt: string | null;
};

// ---- Client portal (the provider manages its own webhooks) ----

export async function listMyWebhooks(): Promise<WebhookEndpoint[]> {
  const { data } = await tenantApi.get<WebhookEndpoint[]>("/portal-api/webhooks");
  return data;
}

export async function createWebhook(url: string, events: string[]): Promise<WebhookEndpoint> {
  const { data } = await tenantApi.post<WebhookEndpoint>("/portal-api/webhooks", { url, events });
  return data;
}

export async function rotateWebhookSecret(id: string): Promise<WebhookEndpoint> {
  const { data } = await tenantApi.post<WebhookEndpoint>(`/portal-api/webhooks/${id}/rotate-secret`);
  return data;
}

export async function sendWebhookTest(id: string): Promise<void> {
  await tenantApi.post(`/portal-api/webhooks/${id}/test`);
}

export async function disableWebhook(id: string): Promise<void> {
  await tenantApi.delete(`/portal-api/webhooks/${id}`);
}

export async function listMyWebhookDeliveries(id: string): Promise<WebhookDelivery[]> {
  const { data } = await tenantApi.get<WebhookDelivery[]>(`/portal-api/webhooks/${id}/deliveries`);
  return data;
}

export async function resendWebhookDelivery(deliveryId: string): Promise<void> {
  await tenantApi.post(`/portal-api/webhooks/deliveries/${deliveryId}/retry`);
}

// ---- Admin (read-only view of a provider's webhooks) ----

export async function listTenantWebhooks(tenantId: string): Promise<WebhookEndpoint[]> {
  const { data } = await api.get<WebhookEndpoint[]>(`/admin/tenants/${tenantId}/webhooks`);
  return data;
}

export async function listTenantWebhookDeliveries(tenantId: string, id: string): Promise<WebhookDelivery[]> {
  const { data } = await api.get<WebhookDelivery[]>(`/admin/tenants/${tenantId}/webhooks/${id}/deliveries`);
  return data;
}
