import type { AdminRole } from "@/lib/auth";

/**
 * Role-based access control for the portal. Mirrors the backend access matrix
 * in SecurityConfig — the backend is the real gate; this layer hides routes,
 * nav items and write actions so users don't hit surprise 403s.
 *
 * PLATFORM_OPS is surfaced to users as "Operation". AUDITOR is a legacy
 * read-only role that is no longer assignable.
 */

/** Roles offered in the user-management dropdown (AUDITOR is retired). */
export const OFFERED_ROLES: AdminRole[] = [
  "SUPER_ADMIN",
  "PLATFORM_OPS",
  "FINANCE",
  "SUPPORT",
  "CENTRAL_BANK",
];

const ALL_ROLES: AdminRole[] = [
  "SUPER_ADMIN",
  "PLATFORM_OPS",
  "FINANCE",
  "SUPPORT",
  "CENTRAL_BANK",
  "AUDITOR",
];

/**
 * Internal staff roles — everyone except the external CENTRAL_BANK regulator.
 * Used to keep internal-only tooling (e.g. the Support playbook) out of the
 * regulator's view.
 */
const STAFF_ROLES: AdminRole[] = ALL_ROLES.filter((r) => r !== "CENTRAL_BANK");

/** Yemen ID citizen data and providers' webhooks (mirrors the /admin/cid/** rule). */
const CID_ROLES: AdminRole[] = ["SUPER_ADMIN", "PLATFORM_OPS", "SUPPORT", "AUDITOR"];

/** May this role see Yemen ID citizens and a client's webhooks? */
export function canViewCid(role: AdminRole | null): boolean {
  return !!role && CID_ROLES.includes(role);
}

/** First path segment → roles allowed to open that route. */
const routeAccess: Record<string, AdminRole[]> = {
  dashboard: ALL_ROLES,
  tenants: ALL_ROLES,
  plans: ALL_ROLES,
  subscriptions: ALL_ROLES,
  transactions: ALL_ROLES,
  reports: ALL_ROLES,
  catalog: ["SUPER_ADMIN", "PLATFORM_OPS"],
  billing: ["SUPER_ADMIN", "FINANCE"],
  users: ["SUPER_ADMIN"],
  settings: ["SUPER_ADMIN", "PLATFORM_OPS"],
  // Internal support playbook — staff only, not the central-bank regulator.
  support: STAFF_ROLES,
  // Client support tickets — private client conversations, staff only.
  tickets: STAFF_ROLES,
  // Yemen ID citizens — internal staff, not Finance, not the central-bank regulator.
  "yemen-id": CID_ROLES,
};

function segmentOf(path: string): string {
  return path.replace(/^\/+/, "").split("/")[0] ?? "";
}

/** May this role open this route path? Unknown routes default to allowed. */
export function canAccess(role: AdminRole | null, path: string): boolean {
  if (!role) return false;
  const allowed = routeAccess[segmentOf(path)];
  return allowed ? allowed.includes(role) : true;
}

/**
 * May this role perform operational writes (create/edit/delete on tenants,
 * plans, subscriptions, catalog)? FINANCE and AUDITOR are read-only there.
 */
export function canWrite(role: AdminRole | null): boolean {
  return role === "SUPER_ADMIN" || role === "PLATFORM_OPS";
}

/** May this role view a wallet (read-only)? Finance + Super manage it; Support can look. */
export function canViewWallet(role: AdminRole | null): boolean {
  return role === "SUPER_ADMIN" || role === "FINANCE" || role === "SUPPORT";
}

/** May this role view/manage wallets & billing? (Finance + Super.) */
export function canManageBilling(role: AdminRole | null): boolean {
  return role === "SUPER_ADMIN" || role === "FINANCE";
}

/** May this role reply to tickets and change their status? (Everyone on staff but the legacy AUDITOR.) */
export function canReplyTickets(role: AdminRole | null): boolean {
  return role === "SUPER_ADMIN" || role === "PLATFORM_OPS" || role === "FINANCE" || role === "SUPPORT";
}
