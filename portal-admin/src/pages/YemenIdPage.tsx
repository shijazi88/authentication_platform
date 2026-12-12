import { useState, type ReactNode } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import { Search, Smartphone, Ban, PlayCircle, ShieldOff, XCircle } from "lucide-react";
import {
  CITIZEN_STATUSES,
  closeReview,
  getCidCounts,
  getCitizen,
  listCitizens,
  listCidAuthenticators,
  listCidChallenges,
  listCidConsents,
  listReviewQueue,
  setCitizenStatus,
  type CitizenStatus,
} from "@/api/cid";
import { PageHeader } from "@/components/ui/PageHeader";
import { CidRelationsPanel, type RelationFetchers } from "@/components/cid/CidRelationsPanel";
import { CitizenChecks, EnrollmentsTab, FingerprintChecksTab } from "@/components/cid/CidChecks";
import { Card } from "@/components/ui/Card";
import { Table, TBody, THead, Th, Td, Tr } from "@/components/ui/Table";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { Input } from "@/components/ui/Input";
import { Dialog } from "@/components/ui/Dialog";
import { EmptyState } from "@/components/ui/EmptyState";
import { PageLoader } from "@/components/ui/Spinner";
import { useAuth } from "@/lib/auth";
import { canWrite } from "@/lib/access";
import { cn } from "@/lib/cn";
import { formatDate, formatRelative } from "@/lib/format";

const CITIZEN_TONE = { ACTIVE: "emerald", PENDING: "amber", SUSPENDED: "amber", REVOKED: "rose" } as const;
const PAGE_SIZE = 25;
const PUSH_TONE = {
  PENDING: "amber", SENDING: "amber", SENT: "emerald", FAILED: "rose", SKIPPED: "neutral", EXPIRED: "neutral",
} as const;

type Tab = "citizens" | "enrollments" | "checks" | "providers" | "review";

/** Yemen ID for the support team: enrolled citizens and enrollments waiting for review. */
export function YemenIdPage() {
  const { t } = useTranslation();
  const [tab, setTab] = useState<Tab>("citizens");
  const countsQ = useQuery({ queryKey: ["cid-counts"], queryFn: getCidCounts, refetchInterval: 60_000 });
  const c = countsQ.data;

  return (
    <div>
      <PageHeader title={t("cid.title")} description={t("cid.subtitle")} />

      <div className="grid grid-cols-2 md:grid-cols-5 gap-3 mb-4">
        {[
          ["active", c?.active],
          ["pending", c?.pending],
          ["suspended", c?.suspended],
          ["revoked", c?.revoked],
          ["reviewQueue", c?.reviewQueue],
        ].map(([key, value]) => (
          <Card key={key as string} className="px-4 py-3">
            <div className="text-xs text-text-dim">{t(`cid.counts.${key}`)}</div>
            <div className="text-2xl font-bold mt-0.5">{value ?? "—"}</div>
          </Card>
        ))}
      </div>

      <div className="flex gap-1.5 mb-4">
        {(["citizens", "enrollments", "checks", "providers", "review"] as Tab[]).map((tb) => (
          <button
            key={tb}
            onClick={() => setTab(tb)}
            className={cn(
              "h-8 px-3 rounded-md text-xs font-medium border transition-all",
              tab === tb
                ? "bg-bg-hover/60 border-border/25 text-text"
                : "border-transparent text-text-muted hover:text-text hover:bg-bg-hover/40",
            )}
          >
            {t(`cid.tabs.${tb}`)}
            {tb === "review" && !!c?.reviewQueue && (
              <span className="ms-1.5 text-[10px] text-accent-amber">{c.reviewQueue}</span>
            )}
          </button>
        ))}
      </div>

      {tab === "citizens" ? (
        <CitizensTab />
      ) : tab === "enrollments" ? (
        <EnrollmentsTab />
      ) : tab === "checks" ? (
        <FingerprintChecksTab />
      ) : tab === "providers" ? (
        <ProvidersTab />
      ) : (
        <ReviewTab />
      )}
    </div>
  );
}

function CitizensTab() {
  const { t } = useTranslation();
  const [status, setStatus] = useState<CitizenStatus | "">("");
  const [q, setQ] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<string | null>(null);

  const listQ = useQuery({
    queryKey: ["cid-citizens", status, search, page],
    queryFn: () => listCitizens({ status: status || undefined, q: search, page, size: PAGE_SIZE }),
  });
  const total = listQ.data?.totalElements ?? 0;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));

  return (
    <>
      <div className="flex flex-wrap items-center gap-2 mb-3">
        {(["", ...CITIZEN_STATUSES] as (CitizenStatus | "")[]).map((s) => (
          <button
            key={s || "all"}
            onClick={() => {
              setStatus(s);
              setPage(0);
            }}
            className={cn(
              "h-8 px-3 rounded-md text-xs font-medium border transition-all",
              status === s
                ? "bg-bg-hover/60 border-border/25 text-text"
                : "border-transparent text-text-muted hover:text-text hover:bg-bg-hover/40",
            )}
          >
            {s ? t(`cid.status.${s}`) : t("cid.all")}
          </button>
        ))}
        <form
          className="flex items-center gap-2 ms-auto"
          onSubmit={(e) => {
            e.preventDefault();
            setSearch(q);
            setPage(0);
          }}
        >
          <Input
            dir="ltr"
            className="w-56"
            placeholder={t("cid.searchPlaceholder")}
            value={q}
            onChange={(e) => setQ(e.target.value)}
          />
          <Button type="submit" variant="ghost" size="sm" leftIcon={<Search className="h-3.5 w-3.5" />}>
            {t("common.search")}
          </Button>
        </form>
      </div>

      <Card>
        {listQ.isLoading ? (
          <PageLoader />
        ) : listQ.isError ? (
          <EmptyState title={t("cid.searchError")} />
        ) : listQ.data?.content.length ? (
          <Table>
            <THead>
              <Tr>
                <Th>{t("cid.nationalNumber")}</Th>
                <Th>{t("common.status")}</Th>
                <Th>{t("cid.device")}</Th>
                <Th>{t("cid.lastSeen")}</Th>
                <Th>{t("cid.enrolled")}</Th>
              </Tr>
            </THead>
            <TBody>
              {listQ.data.content.map((row) => (
                <Tr key={row.id} className="cursor-pointer" onClick={() => setOpenId(row.id)}>
                  <Td className="font-mono text-xs" dir="ltr">
                    {row.maskedNationalNumber}
                  </Td>
                  <Td>
                    <Badge tone={CITIZEN_TONE[row.status]}>{t(`cid.status.${row.status}`)}</Badge>
                  </Td>
                  <Td className="text-xs">{row.devicePlatform ?? "—"}</Td>
                  <Td className="text-xs text-text-muted">
                    {row.deviceLastSeenAt ? formatRelative(row.deviceLastSeenAt) : "—"}
                  </Td>
                  <Td className="text-xs text-text-muted">{row.enrolledAt ? formatDate(row.enrolledAt) : "—"}</Td>
                </Tr>
              ))}
            </TBody>
          </Table>
        ) : (
          <EmptyState icon={<Smartphone className="h-6 w-6" />} title={t("cid.noCitizens")} />
        )}
      </Card>

      {pages > 1 && (
        <div className="flex items-center justify-end gap-2 mt-3 text-xs text-text-muted">
          <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("common.prev")}
          </Button>
          {page + 1} / {pages}
          <Button variant="ghost" size="sm" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)}>
            {t("common.next")}
          </Button>
        </div>
      )}

      {openId && <CitizenDialog id={openId} onClose={() => setOpenId(null)} />}
    </>
  );
}

export function CitizenDialog({ id, onClose }: { id: string; onClose: () => void }) {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const writable = canWrite(useAuth((s) => s.role));
  const q = useQuery({ queryKey: ["cid-citizen", id], queryFn: () => getCitizen(id) });
  const mut = useMutation({
    mutationFn: (status: CitizenStatus) => setCitizenStatus(id, status),
    onSuccess: (detail) => {
      qc.setQueryData(["cid-citizen", id], detail);
      qc.invalidateQueries({ queryKey: ["cid-citizens"] });
      qc.invalidateQueries({ queryKey: ["cid-counts"] });
      toast.success(t("cid.statusChanged"));
    },
    onError: (e: any) => toast.error(e?.response?.data?.message ?? t("cid.error")),
  });
  const citizen = q.data?.citizen;
  const act = (status: CitizenStatus, confirmKey: string) => {
    if (confirm(t(confirmKey))) mut.mutate(status);
  };

  return (
    <Dialog
      open
      onClose={onClose}
      size="xl"
      title={citizen ? <span dir="ltr">{citizen.maskedNationalNumber}</span> : t("common.loading")}
      footer={
        <>
          {writable && citizen?.status === "ACTIVE" && (
            <Button variant="ghost" leftIcon={<Ban className="h-4 w-4" />} loading={mut.isPending}
                    onClick={() => act("SUSPENDED", "cid.confirm.suspend")}>
              {t("cid.actions.suspend")}
            </Button>
          )}
          {writable && citizen?.status === "SUSPENDED" && (
            <Button variant="ghost" leftIcon={<PlayCircle className="h-4 w-4" />} loading={mut.isPending}
                    onClick={() => act("ACTIVE", "cid.confirm.reactivate")}>
              {t("cid.actions.reactivate")}
            </Button>
          )}
          {writable && citizen && citizen.status !== "REVOKED" && (
            <Button variant="ghost" leftIcon={<ShieldOff className="h-4 w-4" />} loading={mut.isPending}
                    onClick={() => act("REVOKED", "cid.confirm.revoke")}>
              {t("cid.actions.revoke")}
            </Button>
          )}
          <Button onClick={onClose}>{t("common.done")}</Button>
        </>
      }
    >
      {q.isLoading || !q.data ? (
        <PageLoader />
      ) : (
        <div className="space-y-5">
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-sm">
            <Info label={t("common.status")}>
              <Badge tone={CITIZEN_TONE[q.data.citizen.status]}>{t(`cid.status.${q.data.citizen.status}`)}</Badge>
            </Info>
            <Info label={t("cid.level")}>{t(`cid.levels.${q.data.citizen.enrollmentLevel}`, { defaultValue: q.data.citizen.enrollmentLevel })}</Info>
            <Info label={t("cid.enrolled")}>{q.data.citizen.enrolledAt ? formatDate(q.data.citizen.enrolledAt) : "—"}</Info>
            <Info label={t("cid.firstSeen")}>{formatDate(q.data.citizen.createdAt)}</Info>
          </div>

          <div>
            <div className="text-sm font-semibold mb-2">{t("cid.devices")}</div>
            {q.data.devices.length ? (
              <Table>
                <THead>
                  <Tr>
                    <Th>{t("cid.device")}</Th>
                    <Th>{t("common.status")}</Th>
                    <Th>{t("cid.bound")}</Th>
                    <Th>{t("cid.lastSeen")}</Th>
                  </Tr>
                </THead>
                <TBody>
                  {q.data.devices.map((d) => (
                    <Tr key={d.id}>
                      <Td className="text-xs">
                        {d.platform}{d.pushProvider ? ` · ${d.pushProvider}` : ""}
                        {d.status === "ACTIVE" && !d.hasPushToken && (
                          <Badge tone="amber" className="ms-2">{t("cid.noPushToken")}</Badge>
                        )}
                      </Td>
                      <Td><Badge tone={d.status === "ACTIVE" ? "emerald" : "neutral"}>{t(`cid.deviceStatus.${d.status}`)}</Badge></Td>
                      <Td className="text-xs text-text-muted">{formatDate(d.boundAt)}</Td>
                      <Td className="text-xs text-text-muted">{d.lastSeenAt ? formatRelative(d.lastSeenAt) : "—"}</Td>
                    </Tr>
                  ))}
                </TBody>
              </Table>
            ) : (
              <p className="text-xs text-text-muted">{t("cid.noDevices")}</p>
            )}
          </div>

          <div>
            <div className="text-sm font-semibold mb-2">{t("cid.enrollments")}</div>
            <Table>
              <THead>
                <Tr>
                  <Th>{t("cid.started")}</Th>
                  <Th>{t("cid.kindCol")}</Th>
                  <Th>{t("common.status")}</Th>
                  <Th>{t("cid.reason")}</Th>
                  <Th>{t("cid.fingerprintAttempts")}</Th>
                </Tr>
              </THead>
              <TBody>
                {q.data.enrollments.map((e) => (
                  <Tr key={e.id}>
                    <Td className="text-xs text-text-muted">{formatDate(e.createdAt)}</Td>
                    <Td className="text-xs">{t(`cid.kind.${e.kind}`)}</Td>
                    <Td className="text-xs">{t(`cid.enrollmentStatus.${e.status}`, { defaultValue: e.status })}</Td>
                    <Td className="text-xs">{e.failureReason ? t(`cid.reasons.${e.failureReason}`, { defaultValue: e.failureReason }) : "—"}</Td>
                    <Td className="text-xs">{e.fingerprintAttempts}</Td>
                  </Tr>
                ))}
              </TBody>
            </Table>
          </div>

          <CitizenChecks citizenId={id} />

          <div>
            <div className="text-sm font-semibold mb-2">{t("cid.notifications")}</div>
            {q.data.notifications.length ? (
              <Table>
                <THead>
                  <Tr>
                    <Th>{t("cid.sentAt")}</Th>
                    <Th>{t("cid.notificationType")}</Th>
                    <Th>{t("common.status")}</Th>
                    <Th>{t("cid.note")}</Th>
                  </Tr>
                </THead>
                <TBody>
                  {q.data.notifications.map((n, i) => (
                    <Tr key={i}>
                      <Td className="text-xs text-text-muted">{formatDate(n.createdAt)}</Td>
                      <Td className="text-xs">
                        {t(`cid.pushType.${n.type}`, { defaultValue: n.type })}
                        {n.provider ? <span className="text-text-dim"> · {n.provider}</span> : null}
                      </Td>
                      <Td>
                        <Badge tone={PUSH_TONE[n.status]}>{t(`cid.pushStatus.${n.status}`)}</Badge>
                      </Td>
                      <Td className="text-xs text-text-muted">
                        {n.lastError ? (
                          <span dir="ltr">{n.lastError}</span>
                        ) : n.attempts > 1 ? t("cid.attemptsCount", { count: n.attempts }) : "—"}
                      </Td>
                    </Tr>
                  ))}
                </TBody>
              </Table>
            ) : (
              <p className="text-xs text-text-muted">{t("cid.noNotifications")}</p>
            )}
          </div>

          <div>
            <div className="text-sm font-semibold mb-1">{t("cidRel.serviceProviders")}</div>
            <div className="-mx-4 border-y border-border/10">
              <CidRelationsPanel
                queryKey={["cid-citizen-relations", id]}
                fetchers={relationFetchers({ citizenId: id })}
                showCitizen={false}
                pageSize={5}
              />
            </div>
          </div>
        </div>
      )}
    </Dialog>
  );
}

/** Every provider ↔ citizen relationship; a masked number opens the citizen. */
function ProvidersTab() {
  const { t } = useTranslation();
  const [openId, setOpenId] = useState<string | null>(null);
  return (
    <Card>
      <p className="px-4 pt-4 text-sm text-text-muted">{t("cidRel.intro")}</p>
      <CidRelationsPanel queryKey={["cid-relations"]} fetchers={relationFetchers({})} onCitizen={setOpenId} />
      {openId && <CitizenDialog id={openId} onClose={() => setOpenId(null)} />}
    </Card>
  );
}

/** Admin fetchers for the relations panel, optionally for one provider or one citizen. */
export function relationFetchers(f: { providerId?: string; citizenId?: string }): RelationFetchers {
  return {
    consents: (page, size) => listCidConsents({ ...f, page, size }),
    authenticators: (page, size) => listCidAuthenticators({ ...f, page, size }),
    challenges: (page, size) => listCidChallenges({ ...f, page, size }),
  };
}

function ReviewTab() {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const writable = canWrite(useAuth((s) => s.role));
  const [page, setPage] = useState(0);
  const q = useQuery({ queryKey: ["cid-review", page], queryFn: () => listReviewQueue(page, PAGE_SIZE) });
  const mut = useMutation({
    mutationFn: (id: string) => closeReview(id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["cid-review"] });
      qc.invalidateQueries({ queryKey: ["cid-counts"] });
      toast.success(t("cid.reviewClosed"));
    },
    onError: (e: any) => toast.error(e?.response?.data?.message ?? t("cid.error")),
  });
  const total = q.data?.totalElements ?? 0;
  const pages = Math.max(1, Math.ceil(total / PAGE_SIZE));

  return (
    <>
      <p className="text-sm text-text-muted mb-3">{t("cid.reviewIntro")}</p>
      <Card>
        {q.isLoading ? (
          <PageLoader />
        ) : q.data?.content.length ? (
          <Table>
            <THead>
              <Tr>
                <Th>{t("cid.nationalNumber")}</Th>
                <Th>{t("cid.kindCol")}</Th>
                <Th>{t("cid.reason")}</Th>
                <Th>{t("cid.documentAttempts")}</Th>
                <Th>{t("cid.fingerprintAttempts")}</Th>
                <Th>{t("cid.started")}</Th>
                {writable && <Th>{t("common.actions")}</Th>}
              </Tr>
            </THead>
            <TBody>
              {q.data.content.map((e) => (
                <Tr key={e.id}>
                  <Td className="font-mono text-xs" dir="ltr">{e.maskedNationalNumber}</Td>
                  <Td>
                    <Badge tone={e.kind === "DEVICE_CHANGE" ? "amber" : "neutral"}>{t(`cid.kind.${e.kind}`)}</Badge>
                  </Td>
                  <Td className="text-sm">{e.failureReason ? t(`cid.reasons.${e.failureReason}`, { defaultValue: e.failureReason }) : "—"}</Td>
                  <Td className="text-xs">{e.documentAttempts}</Td>
                  <Td className="text-xs">{e.fingerprintAttempts}</Td>
                  <Td className="text-xs text-text-muted">{formatRelative(e.createdAt)}</Td>
                  {writable && (
                    <Td>
                      <Button
                        variant="ghost"
                        size="sm"
                        leftIcon={<XCircle className="h-3.5 w-3.5" />}
                        loading={mut.isPending && mut.variables === e.id}
                        onClick={() => {
                          if (confirm(t("cid.confirm.closeReview"))) mut.mutate(e.id);
                        }}
                      >
                        {t("cid.actions.closeReview")}
                      </Button>
                    </Td>
                  )}
                </Tr>
              ))}
            </TBody>
          </Table>
        ) : (
          <EmptyState title={t("cid.reviewEmpty")} />
        )}
      </Card>
      {pages > 1 && (
        <div className="flex items-center justify-end gap-2 mt-3 text-xs text-text-muted">
          <Button variant="ghost" size="sm" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
            {t("common.prev")}
          </Button>
          {page + 1} / {pages}
          <Button variant="ghost" size="sm" disabled={page + 1 >= pages} onClick={() => setPage((p) => p + 1)}>
            {t("common.next")}
          </Button>
        </div>
      )}
    </>
  );
}

function Info({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <div className="text-xs text-text-dim mb-0.5">{label}</div>
      <div>{children}</div>
    </div>
  );
}
