import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import { Webhook, Plus, ShieldAlert, Send, RefreshCw, Ban, RotateCcw, BookOpen } from "lucide-react";
import {
  WEBHOOK_EVENTS,
  createWebhook,
  disableWebhook,
  listMyWebhookDeliveries,
  listMyWebhooks,
  resendWebhookDelivery,
  rotateWebhookSecret,
  sendWebhookTest,
  type WebhookDelivery,
  type WebhookEndpoint,
} from "@/api/webhooks";
import { Card, CardBody, CardHeader, CardTitle } from "@/components/ui/Card";
import { Table, TBody, THead, Th, Td, Tr } from "@/components/ui/Table";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { CopyButton } from "@/components/ui/CopyButton";
import { PageLoader } from "@/components/ui/Spinner";
import { cn } from "@/lib/cn";
import { formatDate, formatRelative } from "@/lib/format";

const DELIVERY_TONE = { DELIVERED: "emerald", PENDING: "amber", DEAD: "rose" } as const;

/** The provider registers URLs that receive signed notifications about Yemen ID requests. */
export function PortalWebhooksPage() {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ["t-webhooks"], queryFn: listMyWebhooks });
  const [picked, setSelected] = useState<string | null>(null);
  // Show the first active endpoint's deliveries until the user picks another row.
  const selected = picked ?? (q.data?.find((ep) => ep.active) ?? q.data?.[0])?.id ?? null;
  const deliveriesQ = useQuery({
    queryKey: ["t-webhook-deliveries", selected],
    queryFn: () => listMyWebhookDeliveries(selected!),
    enabled: !!selected,
    refetchInterval: 10_000,
  });

  const [createOpen, setCreateOpen] = useState(false);
  const [url, setUrl] = useState("");
  const [events, setEvents] = useState<string[]>([]);
  const [secretShown, setSecretShown] = useState<WebhookEndpoint | null>(null);

  const onErr = (e: any) => toast.error(e?.response?.data?.message ?? t("portal.webhooks.error"));
  const refresh = () => {
    qc.invalidateQueries({ queryKey: ["t-webhooks"] });
    qc.invalidateQueries({ queryKey: ["t-webhook-deliveries"] });
  };

  const createMut = useMutation({
    mutationFn: () => createWebhook(url.trim(), events),
    onSuccess: (ep) => {
      refresh();
      setCreateOpen(false);
      setUrl("");
      setEvents([]);
      setSelected(ep.id);
      setSecretShown(ep);
    },
    onError: onErr,
  });
  const rotateMut = useMutation({
    mutationFn: (id: string) => rotateWebhookSecret(id),
    onSuccess: (ep) => setSecretShown(ep),
    onError: onErr,
  });
  const testMut = useMutation({
    mutationFn: (id: string) => sendWebhookTest(id),
    onSuccess: (_, id) => {
      setSelected(id);
      refresh();
      toast.success(t("portal.webhooks.testSent"));
    },
    onError: onErr,
  });
  const disableMut = useMutation({
    mutationFn: (id: string) => disableWebhook(id),
    onSuccess: () => {
      refresh();
      toast.success(t("portal.webhooks.disabled"));
    },
    onError: onErr,
  });
  const resendMut = useMutation({
    mutationFn: (deliveryId: string) => resendWebhookDelivery(deliveryId),
    onSuccess: () => {
      refresh();
      toast.success(t("portal.webhooks.resent"));
    },
    onError: onErr,
  });

  const toggleEvent = (e: string) =>
    setEvents((cur) => (cur.includes(e) ? cur.filter((x) => x !== e) : [...cur, e]));

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold">{t("portal.webhooks.title")}</h1>
        <Button leftIcon={<Plus className="h-4 w-4" />} onClick={() => setCreateOpen(true)}>
          {t("portal.webhooks.add")}
        </Button>
      </div>
      <p className="text-sm text-text-muted">{t("portal.webhooks.intro")}</p>

      <Card>
        {q.isLoading ? (
          <PageLoader />
        ) : q.data?.length ? (
          <Table>
            <THead>
              <Tr>
                <Th>{t("portal.webhooks.url")}</Th>
                <Th>{t("portal.webhooks.events")}</Th>
                <Th>{t("common.status")}</Th>
                <Th>{t("common.createdAt")}</Th>
                <Th>{t("common.actions")}</Th>
              </Tr>
            </THead>
            <TBody>
              {q.data.map((ep) => (
                <Tr
                  key={ep.id}
                  className={cn("cursor-pointer", selected === ep.id && "bg-bg-hover/40")}
                  onClick={() => setSelected(ep.id)}
                >
                  <Td>
                    <span className="font-mono text-xs break-all" dir="ltr">
                      {ep.url}
                    </span>
                  </Td>
                  <Td className="text-xs text-text-muted">
                    {ep.events?.length ? ep.events.map((e) => t(`portal.webhooks.event.${e}`)).join(" · ") : t("portal.webhooks.allEvents")}
                  </Td>
                  <Td>
                    <Badge tone={ep.active ? "emerald" : "neutral"}>
                      {ep.active ? t("common.active") : t("portal.webhooks.disabledBadge")}
                    </Badge>
                  </Td>
                  <Td className="text-xs text-text-muted">{formatDate(ep.createdAt)}</Td>
                  <Td onClick={(e) => e.stopPropagation()}>
                    {ep.active && (
                      <div className="flex items-center gap-1">
                        <Button
                          variant="ghost"
                          size="sm"
                          leftIcon={<Send className="h-3.5 w-3.5" />}
                          loading={testMut.isPending && testMut.variables === ep.id}
                          onClick={() => testMut.mutate(ep.id)}
                        >
                          {t("portal.webhooks.test")}
                        </Button>
                        <Button
                          variant="ghost"
                          size="sm"
                          leftIcon={<RefreshCw className="h-3.5 w-3.5" />}
                          loading={rotateMut.isPending && rotateMut.variables === ep.id}
                          onClick={() => {
                            if (confirm(t("portal.webhooks.rotateConfirm"))) rotateMut.mutate(ep.id);
                          }}
                        >
                          {t("portal.webhooks.rotate")}
                        </Button>
                        <Button
                          variant="ghost"
                          size="sm"
                          leftIcon={<Ban className="h-3.5 w-3.5" />}
                          loading={disableMut.isPending && disableMut.variables === ep.id}
                          onClick={() => {
                            if (confirm(t("portal.webhooks.disableConfirm"))) disableMut.mutate(ep.id);
                          }}
                        >
                          {t("portal.webhooks.disable")}
                        </Button>
                      </div>
                    )}
                  </Td>
                </Tr>
              ))}
            </TBody>
          </Table>
        ) : (
          <CardBody className="px-6 py-10 text-center text-sm text-text-muted">
            <Webhook className="h-6 w-6 mx-auto mb-2 text-text-dim" />
            {t("portal.webhooks.empty")}
          </CardBody>
        )}
      </Card>

      {selected && (
        <Card>
          <CardHeader>
            <CardTitle>{t("portal.webhooks.deliveries")}</CardTitle>
            <span className="text-xs text-text-dim">{t("portal.webhooks.deliveriesHint")}</span>
          </CardHeader>
          {deliveriesQ.isLoading ? (
            <PageLoader />
          ) : deliveriesQ.data?.length ? (
            <DeliveriesTable
              rows={deliveriesQ.data}
              onResend={(id) => resendMut.mutate(id)}
              resending={resendMut.isPending ? resendMut.variables : undefined}
            />
          ) : (
            <CardBody className="text-sm text-text-muted">{t("portal.webhooks.noDeliveries")}</CardBody>
          )}
        </Card>
      )}

      {/* How to check a notification */}
      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <BookOpen className="h-4 w-4 text-text-muted" />
            <CardTitle>{t("portal.webhooks.guideTitle")}</CardTitle>
          </div>
        </CardHeader>
        <CardBody className="space-y-4 text-sm">
          <p className="text-text-muted">{t("portal.webhooks.guideIntro")}</p>
          <pre className="font-mono text-xs bg-bg-elevated/60 rounded-lg p-3 overflow-x-auto whitespace-pre" dir="ltr">
            {`X-Motabiq-Event: consent.approved
X-Motabiq-Event-Id: 0193d4…
X-Motabiq-Timestamp: 1765270992
X-Motabiq-Signature: v1=<hex HMAC-SHA256(secret, timestamp + "." + body)>`}
          </pre>
          <pre className="font-mono text-xs bg-bg-elevated/60 rounded-lg p-3 overflow-x-auto whitespace-pre" dir="ltr">
            {`// Node.js
const crypto = require("crypto");
const expected = "v1=" + crypto.createHmac("sha256", secret)
  .update(req.headers["x-motabiq-timestamp"] + "." + rawBody).digest("hex");
const ok = crypto.timingSafeEqual(Buffer.from(expected), Buffer.from(req.headers["x-motabiq-signature"]));`}
          </pre>
          <div className="rounded-lg border border-accent-amber/30 bg-accent-amber/[0.06] p-3 text-xs text-text-muted space-y-1">
            <div>• {t("portal.webhooks.noteTime")}</div>
            <div>• {t("portal.webhooks.noteDedupe")}</div>
            <div>• {t("portal.webhooks.noteFast")}</div>
            <div>• {t("portal.webhooks.noteData")}</div>
          </div>
        </CardBody>
      </Card>

      {/* Add endpoint */}
      <Dialog
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        title={t("portal.webhooks.add")}
        size="lg"
        footer={
          <>
            <Button variant="ghost" onClick={() => setCreateOpen(false)}>
              {t("common.cancel")}
            </Button>
            <Button loading={createMut.isPending} disabled={!url.trim()} onClick={() => createMut.mutate()}>
              {t("portal.webhooks.add")}
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          <div>
            <Label htmlFor="wh-url">{t("portal.webhooks.url")}</Label>
            <Input
              id="wh-url"
              dir="ltr"
              placeholder="https://example.com/motabiq/events"
              value={url}
              onChange={(e) => setUrl(e.target.value)}
            />
            <p className="text-xs text-text-dim mt-1">{t("portal.webhooks.urlHint")}</p>
          </div>
          <div>
            <Label>{t("portal.webhooks.events")}</Label>
            <p className="text-xs text-text-dim mb-2">{t("portal.webhooks.eventsHint")}</p>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-1.5">
              {WEBHOOK_EVENTS.map((e) => (
                <label key={e} className="flex items-center gap-2 text-sm cursor-pointer">
                  <input type="checkbox" checked={events.includes(e)} onChange={() => toggleEvent(e)} />
                  {t(`portal.webhooks.event.${e}`)}
                </label>
              ))}
            </div>
          </div>
        </div>
      </Dialog>

      {/* Secret shown once */}
      <Dialog
        open={secretShown !== null}
        onClose={() => setSecretShown(null)}
        title={t("portal.webhooks.secretTitle")}
        size="lg"
        footer={<Button onClick={() => setSecretShown(null)}>{t("common.done")}</Button>}
      >
        <div className="space-y-4">
          <div className="flex items-start gap-2 rounded-lg border border-accent-amber/30 bg-accent-amber/[0.06] p-3">
            <ShieldAlert className="h-4 w-4 text-accent-amber shrink-0 mt-0.5" />
            <p className="text-xs text-text-muted">{t("portal.webhooks.secretWarning")}</p>
          </div>
          <div className="flex items-center gap-2">
            <code className="flex-1 font-mono text-xs bg-bg-elevated/60 rounded-lg px-3 py-2 break-all" dir="ltr">
              {secretShown?.secret}
            </code>
            <CopyButton value={secretShown?.secret ?? ""} />
          </div>
        </div>
      </Dialog>
    </div>
  );
}

/** Recent deliveries; a delivery that gave up can be sent again. Shared with the admin view (no resend there). */
export function DeliveriesTable({
  rows,
  onResend,
  resending,
}: {
  rows: WebhookDelivery[];
  onResend?: (id: string) => void;
  resending?: string;
}) {
  const { t } = useTranslation();
  return (
    <Table>
      <THead>
        <Tr>
          <Th>{t("portal.webhooks.eventCol")}</Th>
          <Th>{t("common.status")}</Th>
          <Th>{t("portal.webhooks.attempts")}</Th>
          <Th>{t("portal.webhooks.response")}</Th>
          <Th>{t("portal.webhooks.when")}</Th>
          {onResend && <Th>{t("common.actions")}</Th>}
        </Tr>
      </THead>
      <TBody>
        {rows.map((d) => (
          <Tr key={d.id}>
            <Td className="text-sm">{t(`portal.webhooks.event.${d.eventType}`, { defaultValue: d.eventType })}</Td>
            <Td>
              <Badge tone={DELIVERY_TONE[d.status]}>{t(`portal.webhooks.status.${d.status}`)}</Badge>
            </Td>
            <Td className="text-xs">{d.attempts}</Td>
            <Td className="text-xs text-text-muted" dir="ltr">
              {d.lastError ?? (d.responseCode ? `HTTP ${d.responseCode}` : "—")}
            </Td>
            <Td className="text-xs text-text-muted">
              {d.status === "PENDING" && d.nextRetryAt
                ? t("portal.webhooks.nextTry", { when: formatRelative(d.nextRetryAt) })
                : formatRelative(d.deliveredAt ?? d.createdAt)}
            </Td>
            {onResend && (
              <Td>
                {d.status === "DEAD" && (
                  <Button
                    variant="ghost"
                    size="sm"
                    leftIcon={<RotateCcw className="h-3.5 w-3.5" />}
                    loading={resending === d.id}
                    onClick={() => onResend(d.id)}
                  >
                    {t("portal.webhooks.resend")}
                  </Button>
                )}
              </Td>
            )}
          </Tr>
        ))}
      </TBody>
    </Table>
  );
}
