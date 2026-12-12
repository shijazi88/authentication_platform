import { useParams, Link } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { ArrowLeft, AlertCircle } from "lucide-react";
import { useTranslation } from "react-i18next";
import { getTransaction } from "@/api/transactions";
import { listMoiCalls } from "@/api/moi";
import { JsonBlock, MoiCallRow } from "@/components/MoiCalls";
import { PageHeader } from "@/components/ui/PageHeader";
import {
  Card,
  CardBody,
  CardHeader,
  CardTitle,
} from "@/components/ui/Card";
import { Badge, statusTone, verdictTone } from "@/components/ui/Badge";
import { PageLoader } from "@/components/ui/Spinner";
import { formatDate, formatMoneyMinor, shortId } from "@/lib/format";
import { useAuth } from "@/lib/auth";
import { canWrite } from "@/lib/access";

/** Small label/value row used inside the summary card. */
function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-0.5">
      <span className="text-[11px] uppercase tracking-wide text-text-muted">
        {label}
      </span>
      <span className="text-sm text-text">{children}</span>
    </div>
  );
}

export function TransactionDetailPage() {
  const { t } = useTranslation();
  const { id = "" } = useParams();
  // The raw MOI audit lives under /admin/moi-credentials, which only
  // Super Admin and Operation may read.
  const showMoi = canWrite(useAuth((s) => s.role));

  const txQ = useQuery({
    queryKey: ["transaction", id],
    queryFn: () => getTransaction(id),
    enabled: !!id,
  });

  const moiQ = useQuery({
    queryKey: ["moi-calls", id],
    queryFn: () => listMoiCalls({ transactionId: id }),
    enabled: !!id && showMoi,
  });

  if (txQ.isLoading) return <PageLoader />;
  if (!txQ.data) return null;

  const tx = txQ.data;

  return (
    <div>
      <Link
        to="/transactions"
        className="inline-flex items-center gap-1.5 text-sm text-text-muted hover:text-text mb-3"
      >
        <ArrowLeft className="h-4 w-4 rtl-flip" />
        {t("transactions.detail.back")}
      </Link>

      <PageHeader
        title={t("transactions.detail.title")}
        description={
          <span className="font-mono text-xs">{shortId(tx.id, 14)}</span>
        }
      />

      {/* Summary */}
      <Card className="mb-4">
        <CardHeader>
          <CardTitle>{t("transactions.detail.summary")}</CardTitle>
        </CardHeader>
        <CardBody>
          <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
            <Field label={t("common.status")}>
              <Badge tone={statusTone(tx.status)}>
                {t(`status.${tx.status}`, tx.status)}
              </Badge>
            </Field>
            {tx.deviceId && (
              <Field label={t("transactions.detail.device")}>
                <span className="font-mono text-xs" dir="ltr">{tx.deviceId}</span>{" "}
                <Badge tone={tx.deviceRegistered ? "emerald" : "amber"}>
                  {tx.deviceRegistered ? t("transactions.detail.deviceRegistered") : t("transactions.detail.deviceUnregistered")}
                </Badge>
              </Field>
            )}
            <Field label={t("transactions.fields.verdict")}>
              {tx.verdict ? (
                <Badge tone={verdictTone(tx.verdict)}>{t(`verdict.${tx.verdict}`, tx.verdict)}</Badge>
              ) : (
                "—"
              )}
            </Field>
            <Field label={t("transactions.fields.latency")}>
              {tx.latencyMs != null ? `${tx.latencyMs} ms` : "—"}
            </Field>
            <Field label={t("transactions.fields.price")}>
              {tx.unitPriceMinor != null && tx.currency
                ? formatMoneyMinor(tx.unitPriceMinor, tx.currency)
                : "—"}
            </Field>
            <Field label={t("transactions.fields.billable")}>
              {tx.billable ? (
                <Badge tone="emerald">{t("common.yes")}</Badge>
              ) : (
                <Badge tone="neutral">{t("common.no")}</Badge>
              )}
            </Field>
            <Field label={t("common.createdAt")}>{formatDate(tx.createdAt)}</Field>
            {tx.imageCheck && (
              <>
                <Field label={t("transactions.detail.image.check")}>
                  <div className="flex items-center gap-2">
                    <Badge
                      tone={
                        tx.imageCheck === "PASS"
                          ? "emerald"
                          : tx.imageCheck === "WARN"
                            ? "amber"
                            : tx.imageCheck === "FAIL"
                              ? "rose"
                              : "neutral"
                      }
                    >
                      {t(`transactions.detail.image.status.${tx.imageCheck}`, tx.imageCheck)}
                    </Badge>
                    {tx.imageCheckMessage && (
                      <span className="text-xs text-text-muted">{tx.imageCheckMessage}</span>
                    )}
                  </div>
                </Field>
                <Field label={t("transactions.detail.image.details")}>
                  <span className="font-mono text-xs" dir="ltr">
                    {tx.imageFormat ?? "—"}
                    {tx.imageWidth && tx.imageHeight ? ` · ${tx.imageWidth}×${tx.imageHeight} px` : ""}
                    {tx.imagePpi ? ` · ${tx.imagePpi} ppi` : ""}
                    {tx.imageBytes ? ` · ${(tx.imageBytes / 1024).toFixed(0)} KB` : ""}
                    {tx.imageNfiq2 != null ? ` · NFIQ 2: ${tx.imageNfiq2}` : ""}
                  </span>
                </Field>
              </>
            )}
            <Field label={t("transactions.detail.providerRequestId")}>
              <span className="font-mono text-xs">
                {tx.providerRequestId ?? "—"}
              </span>
            </Field>
            <Field label={t("transactions.detail.tenantId")}>
              <Link
                to={`/tenants/${tx.tenantId}`}
                className="font-mono text-xs text-accent-cyan hover:underline"
              >
                {shortId(tx.tenantId, 12)}
              </Link>
            </Field>
            {tx.subscriptionId && (
              <Field label={t("transactions.detail.subscriptionId")}>
                <span className="font-mono text-xs">
                  {shortId(tx.subscriptionId, 12)}
                </span>
              </Field>
            )}
          </div>
          {tx.errorMessage && (
            <div className="mt-4 rounded-md border border-accent-rose/40 bg-accent-rose/5 p-3 text-sm text-accent-rose flex items-start gap-2">
              <AlertCircle className="h-4 w-4 mt-0.5 shrink-0" />
              <div>
                <div className="font-medium">
                  {t("transactions.detail.error")}
                  {tx.errorCode != null ? ` · ${tx.errorCode}` : ""}
                </div>
                <div className="text-xs mt-0.5 break-words">{tx.errorMessage}</div>
              </div>
            </div>
          )}
        </CardBody>
      </Card>

      {/* Bank-facing payloads */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 mb-4">
        <JsonBlock
          title={t("transactions.detail.bankRequest")}
          body={tx.tenantRequestJson}
          emptyLabel={t("transactions.detail.noPayload")}
        />
        <JsonBlock
          title={t("transactions.detail.bankResponse")}
          body={tx.tenantResponseJson}
          emptyLabel={t("transactions.detail.noPayload")}
        />
      </div>

      {/* Provider-facing payloads (canonical, before projection) */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 mb-4">
        <JsonBlock
          title={t("transactions.detail.providerRequest")}
          body={tx.providerRequestJson}
          emptyLabel={t("transactions.detail.noPayload")}
        />
        <JsonBlock
          title={t("transactions.detail.providerResponse")}
          body={tx.providerResponseJson}
          emptyLabel={t("transactions.detail.noPayload")}
        />
      </div>

      {/* MOI raw HTTP audit (per round-trip) */}
      {showMoi && (
        <Card>
          <CardHeader>
            <CardTitle>{t("transactions.detail.moiCalls")}</CardTitle>
            <span className="text-xs text-text-muted">
              {moiQ.data ? moiQ.data.length : 0}
            </span>
          </CardHeader>
          <CardBody className="space-y-2">
            {moiQ.isLoading && <div className="text-xs text-text-muted">{t("common.loading")}</div>}
            {moiQ.data?.length === 0 && (
              <div className="text-sm text-text-muted italic">
                {t("transactions.detail.noMoiCalls")}
              </div>
            )}
            {moiQ.data?.map((call) => (
              <MoiCallRow key={call.id} call={call} />
            ))}
          </CardBody>
        </Card>
      )}
    </div>
  );
}
