import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import type { CidAuthenticatorRow, CidChallengeRow, CidConsentRow, Page } from "@/api/cid";
import { Table, TBody, THead, Th, Td, Tr } from "@/components/ui/Table";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { PageLoader } from "@/components/ui/Spinner";
import { cn } from "@/lib/cn";
import { formatDate } from "@/lib/format";

export type RelationFetchers = {
  consents: (page: number, size: number) => Promise<Page<CidConsentRow>>;
  authenticators: (page: number, size: number) => Promise<Page<CidAuthenticatorRow>>;
  challenges: (page: number, size: number) => Promise<Page<CidChallengeRow>>;
};

type Tab = "consents" | "authenticators" | "challenges";

const CONSENT_TONE = { PENDING: "amber", APPROVED: "emerald", REJECTED: "rose", EXPIRED: "neutral", CANCELLED: "neutral" } as const;
const AUTH_TONE = { ISSUED: "amber", CLAIMED: "cyan", ACTIVE: "emerald", LOCKED: "amber", REVOKED: "neutral" } as const;
const CHALLENGE_TONE = {
  PENDING: "amber", APPROVED: "emerald", REJECTED: "rose", FAILED: "rose", EXPIRED: "neutral", CANCELLED: "neutral",
} as const;
const STEP_TONE: Record<string, string> = {
  APPROVED: "text-accent-green", PENDING: "text-accent-amber", REJECTED: "text-accent-rose", FAILED: "text-accent-rose",
};

/**
 * Consents · Authenticators · Confirmations between service providers and citizens. Used for one
 * provider (client page, client portal), one citizen (citizen details) or everyone (Yemen ID page).
 */
export function CidRelationsPanel({
  queryKey,
  fetchers,
  showProvider = true,
  showCitizen = true,
  onCitizen,
  pageSize = 25,
}: {
  queryKey: unknown[];
  fetchers: RelationFetchers;
  showProvider?: boolean;
  showCitizen?: boolean;
  /** Makes the masked number a link (support: open the citizen). */
  onCitizen?: (citizenId: string) => void;
  pageSize?: number;
}) {
  const { t } = useTranslation();
  const [tab, setTab] = useState<Tab>("consents");
  const [page, setPage] = useState(0);
  const q = useQuery({
    queryKey: [...queryKey, tab, page],
    queryFn: () =>
      (tab === "consents"
        ? fetchers.consents(page, pageSize)
        : tab === "authenticators"
          ? fetchers.authenticators(page, pageSize)
          : fetchers.challenges(page, pageSize)) as Promise<Page<CidConsentRow | CidAuthenticatorRow | CidChallengeRow>>,
  });
  const total = q.data?.totalElements ?? 0;
  const pages = Math.max(1, Math.ceil(total / pageSize));

  const citizen = (row: { citizenId: string | null; maskedNationalNumber: string }) =>
    onCitizen && row.citizenId ? (
      <button className="font-mono text-xs text-accent-azure hover:underline" dir="ltr" onClick={() => onCitizen(row.citizenId!)}>
        {row.maskedNationalNumber}
      </button>
    ) : (
      <span className="font-mono text-xs" dir="ltr">{row.maskedNationalNumber}</span>
    );
  const provider = (row: { providerName: string | null; providerCode: string | null }) => (
    <div>
      <div className="text-sm">{row.providerName ?? "—"}</div>
      <div className="text-[11px] text-text-dim font-mono" dir="ltr">{row.providerCode}</div>
    </div>
  );

  return (
    <div>
      <div className="flex gap-1.5 px-4 pt-3 pb-2">
        {(["consents", "authenticators", "challenges"] as Tab[]).map((tb) => (
          <button
            key={tb}
            onClick={() => {
              setTab(tb);
              setPage(0);
            }}
            className={cn(
              "h-8 px-3 rounded-md text-xs font-medium border transition-all",
              tab === tb
                ? "bg-bg-hover/60 border-border/25 text-text"
                : "border-transparent text-text-muted hover:text-text hover:bg-bg-hover/40",
            )}
          >
            {t(`cidRel.tabs.${tb}`)}
          </button>
        ))}
      </div>

      {q.isLoading ? (
        <PageLoader />
      ) : !q.data?.content.length ? (
        <p className="px-4 pb-4 pt-1 text-sm text-text-muted">{t(`cidRel.empty.${tab}`)}</p>
      ) : tab === "consents" ? (
        <Table>
          <THead>
            <Tr>
              {showProvider && <Th>{t("cidRel.provider")}</Th>}
              {showCitizen && <Th>{t("cid.nationalNumber")}</Th>}
              <Th>{t("cidRel.purpose")}</Th>
              <Th>{t("common.status")}</Th>
              <Th>{t("cidRel.reference")}</Th>
              <Th>{t("cidRel.requested")}</Th>
              <Th>{t("cidRel.decided")}</Th>
            </Tr>
          </THead>
          <TBody>
            {(q.data.content as CidConsentRow[]).map((r) => (
              <Tr key={r.id}>
                {showProvider && <Td>{provider(r)}</Td>}
                {showCitizen && <Td>{citizen(r)}</Td>}
                <Td className="text-xs">{t(`cidRel.purposes.${r.purpose}`, { defaultValue: r.purpose })}</Td>
                <Td>
                  <Badge tone={CONSENT_TONE[r.status]}>{t(`cidRel.consentStatus.${r.status}`)}</Badge>
                </Td>
                <Td className="text-xs font-mono" dir="ltr">{r.reference ?? "—"}</Td>
                <Td className="text-xs text-text-muted">{formatDate(r.createdAt)}</Td>
                <Td className="text-xs text-text-muted">{r.decidedAt ? formatDate(r.decidedAt) : "—"}</Td>
              </Tr>
            ))}
          </TBody>
        </Table>
      ) : tab === "authenticators" ? (
        <Table>
          <THead>
            <Tr>
              {showProvider && <Th>{t("cidRel.provider")}</Th>}
              {showCitizen && <Th>{t("cid.nationalNumber")}</Th>}
              <Th>{t("common.status")}</Th>
              <Th>{t("cidRel.used")}</Th>
              <Th>{t("cidRel.issued")}</Th>
              <Th>{t("cidRel.added")}</Th>
            </Tr>
          </THead>
          <TBody>
            {(q.data.content as CidAuthenticatorRow[]).map((r) => (
              <Tr key={r.id}>
                {showProvider && <Td>{provider(r)}</Td>}
                {showCitizen && <Td>{citizen(r)}</Td>}
                <Td>
                  <Badge tone={AUTH_TONE[r.status]}>{t(`cidRel.authStatus.${r.status}`)}</Badge>
                </Td>
                <Td className="text-xs">{r.used ? t("common.yes") : t("common.no")}</Td>
                <Td className="text-xs text-text-muted">{formatDate(r.createdAt)}</Td>
                <Td className="text-xs text-text-muted">{r.claimedAt ? formatDate(r.claimedAt) : "—"}</Td>
              </Tr>
            ))}
          </TBody>
        </Table>
      ) : (
        <Table>
          <THead>
            <Tr>
              {showProvider && <Th>{t("cidRel.provider")}</Th>}
              {showCitizen && <Th>{t("cid.nationalNumber")}</Th>}
              <Th>{t("cidRel.action")}</Th>
              <Th>{t("cidRel.steps")}</Th>
              <Th>{t("common.status")}</Th>
              <Th>{t("cidRel.reference")}</Th>
              <Th>{t("cidRel.requested")}</Th>
            </Tr>
          </THead>
          <TBody>
            {(q.data.content as CidChallengeRow[]).map((r) => (
              <Tr key={r.id}>
                {showProvider && <Td>{provider(r)}</Td>}
                {showCitizen && <Td>{citizen(r)}</Td>}
                <Td className="text-xs">{t(`cidRel.actions.${r.actionType}`, { defaultValue: r.actionType })}</Td>
                <Td className="text-xs">
                  {r.steps.map((s, i) => (
                    <span key={i} className={cn("me-2", STEP_TONE[s.status] ?? "text-text-dim")}>
                      {t(`cidRel.methods.${s.method}`, { defaultValue: s.method })}
                    </span>
                  ))}
                </Td>
                <Td>
                  <Badge tone={CHALLENGE_TONE[r.status]}>{t(`cidRel.challengeStatus.${r.status}`)}</Badge>
                </Td>
                <Td className="text-xs font-mono" dir="ltr">{r.reference ?? "—"}</Td>
                <Td className="text-xs text-text-muted">{formatDate(r.createdAt)}</Td>
              </Tr>
            ))}
          </TBody>
        </Table>
      )}

      {pages > 1 && (
        <div className="flex items-center justify-end gap-2 px-4 py-3 text-xs text-text-muted">
          <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("common.prev")}
          </Button>
          <span>
            {page + 1} / {pages}
          </span>
          <Button variant="ghost" size="sm" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)}>
            {t("common.next")}
          </Button>
        </div>
      )}
    </div>
  );
}
