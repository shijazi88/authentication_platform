import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Webhook } from "lucide-react";
import { listTenantWebhookDeliveries, listTenantWebhooks } from "@/api/webhooks";
import { Card, CardBody, CardHeader, CardTitle } from "@/components/ui/Card";
import { Table, TBody, THead, Th, Td, Tr } from "@/components/ui/Table";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { PageLoader } from "@/components/ui/Spinner";
import { DeliveriesTable } from "@/pages/portal/PortalWebhooksPage";
import { formatDate } from "@/lib/format";

/** Read-only: the client's webhook endpoints and their recent deliveries, for support. */
export function TenantWebhooksCard({ tenantId }: { tenantId: string }) {
  const { t } = useTranslation();
  const q = useQuery({ queryKey: ["tenant-webhooks", tenantId], queryFn: () => listTenantWebhooks(tenantId) });
  const [openId, setOpenId] = useState<string | null>(null);
  const deliveriesQ = useQuery({
    queryKey: ["tenant-webhook-deliveries", tenantId, openId],
    queryFn: () => listTenantWebhookDeliveries(tenantId, openId!),
    enabled: !!openId,
  });

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <Webhook className="h-4 w-4 text-text-muted" />
          <CardTitle>{t("tenantWebhooks.title")}</CardTitle>
        </div>
      </CardHeader>
      {q.isLoading ? (
        <PageLoader />
      ) : q.data?.length ? (
        <Table>
          <THead>
            <Tr>
              <Th>{t("portal.webhooks.url")}</Th>
              <Th>{t("portal.webhooks.events")}</Th>
              <Th>{t("common.status")}</Th>
              <Th>{t("tenantWebhooks.createdBy")}</Th>
              <Th>{t("common.actions")}</Th>
            </Tr>
          </THead>
          <TBody>
            {q.data.map((ep) => (
              <Tr key={ep.id}>
                <Td className="font-mono text-xs break-all" dir="ltr">{ep.url}</Td>
                <Td className="text-xs text-text-muted">
                  {ep.events?.length ? ep.events.length : t("portal.webhooks.allEvents")}
                </Td>
                <Td>
                  <Badge tone={ep.active ? "emerald" : "neutral"}>
                    {ep.active ? t("common.active") : t("portal.webhooks.disabledBadge")}
                  </Badge>
                </Td>
                <Td className="text-xs text-text-muted">
                  {ep.createdBy ?? "—"} · {formatDate(ep.createdAt)}
                </Td>
                <Td>
                  <Button variant="ghost" size="sm" onClick={() => setOpenId(ep.id)}>
                    {t("portal.webhooks.deliveries")}
                  </Button>
                </Td>
              </Tr>
            ))}
          </TBody>
        </Table>
      ) : (
        <CardBody className="text-sm text-text-muted">{t("tenantWebhooks.empty")}</CardBody>
      )}

      <Dialog
        open={openId !== null}
        onClose={() => setOpenId(null)}
        title={t("portal.webhooks.deliveries")}
        size="xl"
        footer={<Button onClick={() => setOpenId(null)}>{t("common.done")}</Button>}
      >
        {deliveriesQ.isLoading ? (
          <PageLoader />
        ) : deliveriesQ.data?.length ? (
          <DeliveriesTable rows={deliveriesQ.data} />
        ) : (
          <p className="text-sm text-text-muted">{t("portal.webhooks.noDeliveries")}</p>
        )}
      </Dialog>
    </Card>
  );
}
