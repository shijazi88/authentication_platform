import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ChevronDown, ChevronRight, AlertCircle } from "lucide-react";
import { useTranslation } from "react-i18next";
import { listMoiCalls, getMoiCall } from "@/api/moi";
import { Card, CardBody, CardHeader, CardTitle } from "@/components/ui/Card";
import { Badge } from "@/components/ui/Badge";
import { CopyButton } from "@/components/ui/CopyButton";
import { formatDate, shortId } from "@/lib/format";
import type { MoiApiCallSummary } from "@/types/api";

/** Pretty-print JSON; pass strings through if they're not parseable. */
function prettyJson(raw: string | null | undefined): string {
  if (!raw) return "";
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
}

/** Small label/value row. */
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

/** Collapsible JSON viewer with a copy button. */
export function JsonBlock({
  title,
  body,
  emptyLabel,
}: {
  title: string;
  body: string | null | undefined;
  emptyLabel: string;
}) {
  const pretty = prettyJson(body);
  return (
    <Card>
      <CardHeader>
        <div className="flex items-center justify-between gap-2">
          <CardTitle>{title}</CardTitle>
          {pretty && <CopyButton value={pretty} />}
        </div>
      </CardHeader>
      <CardBody>
        {pretty ? (
          <pre className="text-xs leading-relaxed whitespace-pre-wrap break-all bg-surface-2 rounded-md p-3 max-h-96 overflow-auto font-mono text-text">
            {pretty}
          </pre>
        ) : (
          <div className="text-xs text-text-muted italic">{emptyLabel}</div>
        )}
      </CardBody>
    </Card>
  );
}

/**
 * One row in the MOI calls list. Click to expand and fetch the full audit
 * row (including headers + bodies). The summary endpoint already gives
 * status + latency, so the row is useful even before expansion.
 */
export function MoiCallRow({ call }: { call: MoiApiCallSummary }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);

  const detailQ = useQuery({
    queryKey: ["moi-call", call.id],
    queryFn: () => getMoiCall(call.id),
    enabled: open,
  });

  const ok = call.httpStatus != null && call.httpStatus >= 200 && call.httpStatus < 300;

  return (
    <div className="border border-border/10 rounded-md bg-surface">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="w-full flex items-center gap-3 px-3 py-2 text-left hover:bg-surface-2 transition-colors"
      >
        {open ? (
          <ChevronDown className="h-4 w-4 text-text-muted shrink-0" />
        ) : (
          <ChevronRight className="h-4 w-4 text-text-muted shrink-0 rtl-flip" />
        )}
        <Badge tone={call.kind === "AUTH" ? "cyan" : "violet"}>
          {call.kind}
        </Badge>
        <Badge tone={ok ? "emerald" : "rose"}>
          {call.httpStatus != null ? `HTTP ${call.httpStatus}` : t("moi.calls.failed")}
        </Badge>
        <span className="text-xs text-text-muted">
          {call.durationMs != null ? `${call.durationMs} ms` : "—"}
        </span>
        <span className="text-xs text-text-muted truncate flex-1">
          {call.url}
        </span>
        <span className="text-xs text-text-muted shrink-0">
          {formatDate(call.createdAt)}
        </span>
      </button>

      {call.errorMessage && (
        <div className="px-3 pb-2 -mt-1 text-xs text-accent-rose flex items-start gap-1.5">
          <AlertCircle className="h-3.5 w-3.5 mt-0.5 shrink-0" />
          <span className="break-words">{call.errorMessage}</span>
        </div>
      )}

      {open && (
        <div className="border-t border-border/10 p-3 space-y-3 bg-surface-2/30">
          {detailQ.isLoading && <div className="text-xs text-text-muted">{t("common.loading")}</div>}
          {detailQ.data && (
            <>
              <div className="grid grid-cols-2 gap-3 text-xs">
                <Field label={t("moi.calls.url")}>
                  <span className="font-mono break-all">{detailQ.data.url}</span>
                </Field>
                <Field label={t("moi.calls.method")}>
                  {detailQ.data.method ?? "POST"}
                </Field>
                {detailQ.data.tokenSnippet && (
                  <Field label={t("moi.calls.tokenSnippet")}>
                    <span className="font-mono">{detailQ.data.tokenSnippet}</span>
                  </Field>
                )}
                {detailQ.data.transactionId && (
                  <Field label={t("transactions.fields.transactionId")}>
                    <span className="font-mono">{shortId(detailQ.data.transactionId, 14)}</span>
                  </Field>
                )}
              </div>
              <JsonBlock
                title={t("moi.calls.requestHeaders")}
                body={detailQ.data.requestHeadersJson}
                emptyLabel={t("moi.calls.empty")}
              />
              <JsonBlock
                title={t("moi.calls.requestBody")}
                body={detailQ.data.requestBodyJson}
                emptyLabel={t("moi.calls.empty")}
              />
              <JsonBlock
                title={t("moi.calls.responseHeaders")}
                body={detailQ.data.responseHeadersJson}
                emptyLabel={t("moi.calls.empty")}
              />
              <JsonBlock
                title={t("moi.calls.responseBody")}
                body={detailQ.data.responseBodyJson}
                emptyLabel={t("moi.calls.empty")}
              />
            </>
          )}
        </div>
      )}
    </div>
  );
}

/**
 * Every MOI call (login + verify) logged under one request id, oldest first. Only Super Admin and
 * Operation may read the raw MOI audit; callers check the role.
 */
export function MoiCallsFor({ requestId }: { requestId: string }) {
  const { t } = useTranslation();
  const q = useQuery({
    queryKey: ["moi-calls", requestId],
    queryFn: () => listMoiCalls({ transactionId: requestId }),
  });
  if (q.isLoading) return <div className="text-xs text-text-muted">{t("common.loading")}</div>;
  if (!q.data?.length) return <div className="text-xs text-text-muted">{t("transactions.detail.noMoiCalls")}</div>;
  return (
    <div className="space-y-2">
      {q.data.map((call) => (
        <MoiCallRow key={call.id} call={call} />
      ))}
    </div>
  );
}
