import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { myCidAuthenticators, myCidChallenges, myCidConsents, myCidCounts } from "@/api/cid";
import { Card } from "@/components/ui/Card";
import { CidRelationsPanel } from "@/components/cid/CidRelationsPanel";

/** The provider's own Yemen ID customers: approvals, authenticators and confirmed actions. */
export function PortalYemenIdPage() {
  const { t } = useTranslation();
  const counts = useQuery({ queryKey: ["t-cid-counts"], queryFn: myCidCounts, refetchInterval: 30_000 });
  const c = counts.data;
  return (
    <div className="space-y-4">
      <h1 className="text-2xl font-bold">{t("portal.yemenId.title")}</h1>
      <p className="text-sm text-text-muted">{t("portal.yemenId.intro")}</p>

      <div className="grid grid-cols-2 md:grid-cols-4 gap-3">
        {[
          ["approved", c?.consentsApproved],
          ["waiting", c?.consentsPending],
          ["authenticators", c?.authenticators],
          ["confirmed", c?.confirmationsApproved],
        ].map(([key, value]) => (
          <Card key={key as string} className="px-4 py-3">
            <div className="text-xs text-text-dim">{t(`portal.yemenId.count.${key}`)}</div>
            <div className="text-2xl font-bold mt-0.5">{value ?? "—"}</div>
          </Card>
        ))}
      </div>

      <Card>
        <CidRelationsPanel
          queryKey={["t-cid-relations"]}
          fetchers={{
            consents: (page, size) => myCidConsents(page, size),
            authenticators: (page, size) => myCidAuthenticators(page, size),
            challenges: (page, size) => myCidChallenges(page, size),
          }}
          showProvider={false}
        />
      </Card>
      <p className="text-xs text-text-dim">{t("portal.yemenId.privacy")}</p>
    </div>
  );
}
