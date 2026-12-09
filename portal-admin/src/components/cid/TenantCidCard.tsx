import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Smartphone } from "lucide-react";
import { getProviderCidCounts } from "@/api/cid";
import { Card, CardHeader, CardTitle } from "@/components/ui/Card";
import { CidRelationsPanel } from "@/components/cid/CidRelationsPanel";
import { CitizenDialog, relationFetchers } from "@/pages/YemenIdPage";

/** A client's Yemen ID: who approved it, their authenticators and the actions they confirmed. */
export function TenantCidCard({ tenantId }: { tenantId: string }) {
  const { t } = useTranslation();
  const [openId, setOpenId] = useState<string | null>(null);
  const counts = useQuery({ queryKey: ["cid-provider-counts", tenantId], queryFn: () => getProviderCidCounts(tenantId) });
  const c = counts.data;
  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <Smartphone className="h-4 w-4 text-text-muted" />
          <CardTitle>{t("cidRel.cardTitle")}</CardTitle>
        </div>
        {c && (
          <div className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-text-muted">
            <span>{t("cidRel.count.consentsApproved")}: <b className="text-text">{c.consentsApproved}</b></span>
            <span>{t("cidRel.count.consentsPending")}: <b className="text-text">{c.consentsPending}</b></span>
            <span>{t("cidRel.count.authenticators")}: <b className="text-text">{c.authenticators}</b></span>
            <span>{t("cidRel.count.confirmationsApproved")}: <b className="text-text">{c.confirmationsApproved}</b></span>
          </div>
        )}
      </CardHeader>
      <CidRelationsPanel
        queryKey={["cid-provider-relations", tenantId]}
        fetchers={relationFetchers({ providerId: tenantId })}
        showProvider={false}
        onCitizen={setOpenId}
        pageSize={10}
      />
      {openId && <CitizenDialog id={openId} onClose={() => setOpenId(null)} />}
    </Card>
  );
}
