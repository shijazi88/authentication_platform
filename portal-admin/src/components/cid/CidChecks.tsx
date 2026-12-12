import { useState, type ReactNode } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { Fingerprint, ClipboardList } from "lucide-react";
import {
  CHECK_FLOWS,
  CHECK_OUTCOMES,
  ENROLLMENT_STATUSES,
  listEnrollments,
  listFingerprintChecks,
  type CheckFlow,
  type CheckOutcome,
  type EnrollmentStatus,
  type EnrollmentSummary,
  type FingerprintCheck,
} from "@/api/cid";
import { MoiCallsFor } from "@/components/MoiCalls";
import { Card } from "@/components/ui/Card";
import { Table, TBody, THead, Th, Td, Tr } from "@/components/ui/Table";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { Dialog } from "@/components/ui/Dialog";
import { EmptyState } from "@/components/ui/EmptyState";
import { PageLoader } from "@/components/ui/Spinner";
import { CopyButton } from "@/components/ui/CopyButton";
import { useAuth } from "@/lib/auth";
import { canWrite } from "@/lib/access";
import { cn } from "@/lib/cn";
import { formatDate, formatRelative, shortId } from "@/lib/format";

const PAGE_SIZE = 25;
/** The platform minimum for NFIQ 2 (Settings → Fingerprint image); used only to colour the score. */
const NFIQ2_MIN = 40;

type Tone = "emerald" | "rose" | "amber" | "neutral" | "cyan" | "violet";

export function outcomeTone(outcome: string): Tone {
  switch (outcome) {
    case "MATCH":
    case "DEMO_MATCH":
      return "emerald";
    case "NO_MATCH":
    case "DEMO_NO_MATCH":
    case "QUALITY_REJECTED":
      return "amber";
    case "NOT_FOUND":
    case "MOI_ERROR":
      return "rose";
    default:
      return "neutral";
  }
}

const ENROLLMENT_TONE: Record<string, Tone> = {
  STARTED: "neutral",
  DOCUMENT_OK: "cyan",
  BIOMETRIC_OK: "cyan",
  COMPLETED: "emerald",
  REVIEW: "amber",
  FAILED: "rose",
};

function FilterChips<T extends string>({
  values,
  value,
  onChange,
  label,
}: {
  values: readonly T[];
  value: T | "";
  onChange: (v: T | "") => void;
  label: (v: T) => string;
}) {
  const { t } = useTranslation();
  return (
    <div className="flex flex-wrap items-center gap-1.5">
      {(["", ...values] as (T | "")[]).map((v) => (
        <button
          key={v || "all"}
          onClick={() => onChange(v)}
          className={cn(
            "h-8 px-3 rounded-md text-xs font-medium border transition-all",
            value === v
              ? "bg-bg-hover/60 border-border/25 text-text"
              : "border-transparent text-text-muted hover:text-text hover:bg-bg-hover/40",
          )}
        >
          {v ? label(v) : t("cid.all")}
        </button>
      ))}
    </div>
  );
}

function Pager({ page, total, onPage }: { page: number; total: number; onPage: (p: number) => void }) {
  const { t } = useTranslation();
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));
  if (pages <= 1) return null;
  return (
    <div className="flex items-center justify-end gap-2 mt-3 text-xs text-text-muted">
      <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => onPage(page - 1)}>
        {t("common.prev")}
      </Button>
      {page + 1} / {pages}
      <Button variant="ghost" size="sm" disabled={page + 1 >= pages} onClick={() => onPage(page + 1)}>
        {t("common.next")}
      </Button>
    </div>
  );
}

function Nfiq({ score }: { score: number | null }) {
  if (score == null) return <span className="text-text-dim">—</span>;
  return (
    <span className={cn("font-mono", score >= NFIQ2_MIN ? "text-accent-emerald" : "text-accent-rose")}>{score}</span>
  );
}

/** A compact list of checks; a row opens the check. */
export function ChecksTable({
  rows,
  onOpen,
  showNumber = true,
  showFlow = true,
}: {
  rows: FingerprintCheck[];
  onOpen: (c: FingerprintCheck) => void;
  showNumber?: boolean;
  showFlow?: boolean;
}) {
  const { t } = useTranslation();
  return (
    <Table>
      <THead>
        <Tr>
          <Th>{t("cid.checks.time")}</Th>
          {showFlow && <Th>{t("cid.checks.flow")}</Th>}
          {showNumber && <Th>{t("cid.nationalNumber")}</Th>}
          {showFlow && <Th>{t("cid.checks.provider")}</Th>}
          <Th>{t("cid.checks.finger")}</Th>
          <Th>NFIQ 2</Th>
          <Th>{t("cid.checks.outcome")}</Th>
          <Th>{t("cid.checks.detail")}</Th>
        </Tr>
      </THead>
      <TBody>
        {rows.map((c) => (
          <Tr key={c.id} className="cursor-pointer" onClick={() => onOpen(c)}>
            <Td className="text-xs text-text-muted whitespace-nowrap">{formatDate(c.createdAt)}</Td>
            {showFlow && <Td className="text-xs">{t(`cid.checks.flows.${c.flow}`, { defaultValue: c.flow })}</Td>}
            {showNumber && (
              <Td className="font-mono text-xs" dir="ltr">
                {c.maskedNationalNumber || "—"}
              </Td>
            )}
            {showFlow && <Td className="text-xs">{c.providerName ?? "—"}</Td>}
            <Td className="text-xs">
              {c.fingerPosition ?? "—"}
              {c.demo && <Badge tone="amber" className="ms-1.5">{t("cid.checks.demo")}</Badge>}
            </Td>
            <Td className="text-xs">
              <Nfiq score={c.nfiq2} />
            </Td>
            <Td>
              <Badge tone={outcomeTone(c.outcome)}>
                {t(`cid.checks.outcomes.${c.outcome}`, { defaultValue: c.outcome })}
              </Badge>
            </Td>
            <Td className="text-xs text-text-muted max-w-[22rem] truncate" dir="auto">
              {c.errorMessage ?? c.qualityMessage ?? "—"}
            </Td>
          </Tr>
        ))}
      </TBody>
    </Table>
  );
}

function Info({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <div className="text-xs text-text-dim mb-0.5">{label}</div>
      <div className="text-sm">{children}</div>
    </div>
  );
}

/** Everything about one check, and the raw MOI calls behind it (Super Admin / Operation only). */
export function CheckDialog({ check, onClose }: { check: FingerprintCheck; onClose: () => void }) {
  const { t } = useTranslation();
  const showMoi = canWrite(useAuth((s) => s.role));
  const c = check;
  const image =
    c.imageFormat == null
      ? "—"
      : `${c.imageFormat} ${c.imageWidth ?? "?"}×${c.imageHeight ?? "?"}` +
        (c.wsqRatio != null ? ` · ${c.wsqRatio.toFixed(1)}:1` : "") +
        (c.imageBytes != null ? ` · ${(c.imageBytes / 1024).toFixed(1)} KB` : "") +
        (c.ppi != null ? ` · ${c.ppi} ppi` : "");

  return (
    <Dialog
      open
      onClose={onClose}
      size="xl"
      title={
        <span className="flex items-center gap-2">
          <Fingerprint className="h-4 w-4" />
          {t(`cid.checks.flows.${c.flow}`, { defaultValue: c.flow })}
          <span className="font-mono text-sm text-text-muted" dir="ltr">
            {c.maskedNationalNumber}
          </span>
        </span>
      }
      footer={<Button onClick={onClose}>{t("common.done")}</Button>}
    >
      <div className="space-y-5">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <Info label={t("cid.checks.outcome")}>
            <Badge tone={outcomeTone(c.outcome)}>
              {t(`cid.checks.outcomes.${c.outcome}`, { defaultValue: c.outcome })}
            </Badge>
          </Info>
          <Info label="NFIQ 2">
            <Nfiq score={c.nfiq2} />
            {c.qualityStatus && <span className="text-xs text-text-dim ms-1.5">({c.qualityStatus})</span>}
          </Info>
          <Info label={t("cid.checks.finger")}>
            {c.fingerPosition ?? "—"}
            {c.demo && <Badge tone="amber" className="ms-1.5">{t("cid.checks.demo")}</Badge>}
          </Info>
          <Info label={t("cid.checks.time")}>{formatDate(c.createdAt)}</Info>
          <Info label={t("cid.checks.image")}>
            <span dir="ltr">{image}</span>
          </Info>
          <Info label={t("cid.checks.provider")}>{c.providerName ?? "—"}</Info>
          <Info label={t("cid.checks.moiTime")}>{c.moiDurationMs != null ? `${c.moiDurationMs} ms` : "—"}</Info>
          <Info label={t("cid.checks.errorCode")}>{c.errorCode ?? "—"}</Info>
        </div>

        {(c.errorMessage || c.qualityMessage) && (
          <div className="rounded-md border border-border/15 bg-surface-2/40 p-3 text-sm space-y-1" dir="auto">
            {c.errorMessage && <div>{c.errorMessage}</div>}
            {c.qualityMessage && <div className="text-text-muted text-xs">{c.qualityMessage}</div>}
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
          {c.flowId && (
            <Info label={t(`cid.checks.flowId.${c.flow}`, { defaultValue: t("cid.checks.flowIdGeneric") })}>
              <span className="font-mono inline-flex items-center gap-1" dir="ltr">
                {shortId(c.flowId, 14)} <CopyButton value={c.flowId} />
              </span>
            </Info>
          )}
          {c.moiRequestId && (
            <Info label={t("cid.checks.moiRequestId")}>
              <span className="font-mono inline-flex items-center gap-1" dir="ltr">
                {shortId(c.moiRequestId, 14)} <CopyButton value={c.moiRequestId} />
              </span>
            </Info>
          )}
        </div>

        <div>
          <div className="text-sm font-semibold mb-2">{t("cid.checks.moiCalls")}</div>
          {!c.moiRequestId ? (
            <p className="text-xs text-text-muted">{t("cid.checks.noMoiCall")}</p>
          ) : showMoi ? (
            <MoiCallsFor requestId={c.moiRequestId} />
          ) : (
            <p className="text-xs text-text-muted">{t("cid.checks.moiRestricted")}</p>
          )}
        </div>
      </div>
    </Dialog>
  );
}

/** Every fingerprint the app sent, newest first, filterable by flow and outcome. */
export function FingerprintChecksTab() {
  const { t } = useTranslation();
  const [flow, setFlow] = useState<CheckFlow | "">("");
  const [outcome, setOutcome] = useState<CheckOutcome | "">("");
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<FingerprintCheck | null>(null);
  const q = useQuery({
    queryKey: ["cid-checks", flow, outcome, page],
    queryFn: () =>
      listFingerprintChecks({ flow: flow || undefined, outcome: outcome || undefined, page, size: PAGE_SIZE }),
    refetchInterval: 15_000,
  });

  return (
    <>
      <p className="text-sm text-text-muted mb-3">{t("cid.checks.intro")}</p>
      <div className="space-y-2 mb-3">
        <FilterChips
          values={CHECK_FLOWS}
          value={flow}
          onChange={(v) => {
            setFlow(v);
            setPage(0);
          }}
          label={(v) => t(`cid.checks.flows.${v}`)}
        />
        <FilterChips
          values={CHECK_OUTCOMES}
          value={outcome}
          onChange={(v) => {
            setOutcome(v);
            setPage(0);
          }}
          label={(v) => t(`cid.checks.outcomes.${v}`)}
        />
      </div>
      <Card>
        {q.isLoading ? (
          <PageLoader />
        ) : q.data?.content.length ? (
          <ChecksTable rows={q.data.content} onOpen={setOpen} />
        ) : (
          <EmptyState icon={<Fingerprint className="h-6 w-6" />} title={t("cid.checks.empty")} />
        )}
      </Card>
      <Pager page={page} total={q.data?.totalElements ?? 0} onPage={setPage} />
      {open && <CheckDialog check={open} onClose={() => setOpen(null)} />}
    </>
  );
}

/** Every enrollment (or one status); a row opens its fingerprint checks. */
export function EnrollmentsTab() {
  const { t } = useTranslation();
  const [status, setStatus] = useState<EnrollmentStatus | "">("");
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<EnrollmentSummary | null>(null);
  const q = useQuery({
    queryKey: ["cid-enrollments", status, page],
    queryFn: () => listEnrollments({ status: status || undefined, page, size: PAGE_SIZE }),
    refetchInterval: 15_000,
  });

  return (
    <>
      <p className="text-sm text-text-muted mb-3">{t("cid.enrollmentsTab.intro")}</p>
      <div className="mb-3">
        <FilterChips
          values={ENROLLMENT_STATUSES}
          value={status}
          onChange={(v) => {
            setStatus(v);
            setPage(0);
          }}
          label={(v) => t(`cid.enrollmentStatus.${v}`, { defaultValue: v })}
        />
      </div>
      <Card>
        {q.isLoading ? (
          <PageLoader />
        ) : q.data?.content.length ? (
          <Table>
            <THead>
              <Tr>
                <Th>{t("cid.started")}</Th>
                <Th>{t("cid.nationalNumber")}</Th>
                <Th>{t("cid.kindCol")}</Th>
                <Th>{t("common.status")}</Th>
                <Th>{t("cid.reason")}</Th>
                <Th>{t("cid.documentAttempts")}</Th>
                <Th>{t("cid.fingerprintAttempts")}</Th>
              </Tr>
            </THead>
            <TBody>
              {q.data.content.map((e) => (
                <Tr key={e.id} className="cursor-pointer" onClick={() => setOpen(e)}>
                  <Td className="text-xs text-text-muted whitespace-nowrap">{formatDate(e.createdAt)}</Td>
                  <Td className="font-mono text-xs" dir="ltr">
                    {e.maskedNationalNumber}
                  </Td>
                  <Td className="text-xs">{t(`cid.kind.${e.kind}`)}</Td>
                  <Td>
                    <Badge tone={ENROLLMENT_TONE[e.status] ?? "neutral"}>
                      {t(`cid.enrollmentStatus.${e.status}`, { defaultValue: e.status })}
                    </Badge>
                  </Td>
                  <Td className="text-xs">
                    {e.failureReason ? t(`cid.reasons.${e.failureReason}`, { defaultValue: e.failureReason }) : "—"}
                  </Td>
                  <Td className="text-xs">{e.documentAttempts}</Td>
                  <Td className="text-xs">{e.fingerprintAttempts}</Td>
                </Tr>
              ))}
            </TBody>
          </Table>
        ) : (
          <EmptyState icon={<ClipboardList className="h-6 w-6" />} title={t("cid.enrollmentsTab.empty")} />
        )}
      </Card>
      <Pager page={page} total={q.data?.totalElements ?? 0} onPage={setPage} />
      {open && <EnrollmentDialog enrollment={open} onClose={() => setOpen(null)} />}
    </>
  );
}

function EnrollmentDialog({ enrollment, onClose }: { enrollment: EnrollmentSummary; onClose: () => void }) {
  const { t } = useTranslation();
  const e = enrollment;
  const [open, setOpen] = useState<FingerprintCheck | null>(null);
  const q = useQuery({
    queryKey: ["cid-checks-enrollment", e.id],
    queryFn: () => listFingerprintChecks({ flowId: e.id, size: 100 }),
    refetchInterval: 10_000,
  });

  return (
    <Dialog
      open
      onClose={onClose}
      size="xl"
      title={
        <span className="flex items-center gap-2">
          {t(`cid.kind.${e.kind}`)}
          <span className="font-mono text-sm text-text-muted" dir="ltr">
            {e.maskedNationalNumber}
          </span>
        </span>
      }
      footer={<Button onClick={onClose}>{t("common.done")}</Button>}
    >
      <div className="space-y-5">
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
          <Info label={t("common.status")}>
            <Badge tone={ENROLLMENT_TONE[e.status] ?? "neutral"}>
              {t(`cid.enrollmentStatus.${e.status}`, { defaultValue: e.status })}
            </Badge>
          </Info>
          <Info label={t("cid.reason")}>
            {e.failureReason ? t(`cid.reasons.${e.failureReason}`, { defaultValue: e.failureReason }) : "—"}
          </Info>
          <Info label={t("cid.started")}>{formatRelative(e.createdAt)}</Info>
          <Info label={t("cid.checks.completed")}>{e.completedAt ? formatDate(e.completedAt) : "—"}</Info>
          <Info label={t("cid.documentAttempts")}>{e.documentAttempts}</Info>
          <Info label={t("cid.fingerprintAttempts")}>{e.fingerprintAttempts}</Info>
        </div>
        <div>
          <div className="text-sm font-semibold mb-2">{t("cid.checks.title")}</div>
          {q.isLoading ? (
            <PageLoader />
          ) : q.data?.content.length ? (
            <ChecksTable rows={q.data.content} onOpen={setOpen} showNumber={false} showFlow={false} />
          ) : (
            <p className="text-xs text-text-muted">{t("cid.checks.noneForEnrollment")}</p>
          )}
        </div>
      </div>
      {open && <CheckDialog check={open} onClose={() => setOpen(null)} />}
    </Dialog>
  );
}

/** The citizen's latest fingerprint checks, for the citizen dialog. */
export function CitizenChecks({ citizenId }: { citizenId: string }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState<FingerprintCheck | null>(null);
  const q = useQuery({
    queryKey: ["cid-checks-citizen", citizenId],
    queryFn: () => listFingerprintChecks({ citizenId, size: 10 }),
  });
  return (
    <div>
      <div className="text-sm font-semibold mb-2">{t("cid.checks.title")}</div>
      {q.isLoading ? (
        <PageLoader />
      ) : q.data?.content.length ? (
        <ChecksTable rows={q.data.content} onOpen={setOpen} showNumber={false} />
      ) : (
        <p className="text-xs text-text-muted">{t("cid.checks.empty")}</p>
      )}
      {open && <CheckDialog check={open} onClose={() => setOpen(null)} />}
    </div>
  );
}
