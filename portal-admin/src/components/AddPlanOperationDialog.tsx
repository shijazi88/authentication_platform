import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import { addPlanEntitlement } from "@/api/plans";
import { listFields } from "@/api/catalog";
import { Dialog } from "@/components/ui/Dialog";
import { Button } from "@/components/ui/Button";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { Select } from "@/components/ui/Select";
import { formatMoneyMinor } from "@/lib/format";
import type { ServiceDefinition, ServiceOperation } from "@/types/api";

export type CatalogOperation = ServiceOperation & { service: ServiceDefinition };

/**
 * Adds one catalog operation to a plan: optional price for this plan, optional limits and the
 * response fields subscribers receive (all of them ticked by default).
 */
export function AddPlanOperationDialog({
  planId,
  open,
  onClose,
  operations,
  existingOperationIds,
}: {
  planId: string;
  open: boolean;
  onClose: () => void;
  operations: CatalogOperation[];
  existingOperationIds: Set<string>;
}) {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const available = useMemo(
    () => operations.filter((o) => o.active && !existingOperationIds.has(o.id)),
    [operations, existingOperationIds],
  );

  const [operationId, setOperationId] = useState<string | null>(null);
  const [price, setPrice] = useState("");
  const [rate, setRate] = useState("");
  const [quota, setQuota] = useState("");
  const [visible, setVisible] = useState<Set<string>>(new Set());

  useEffect(() => {
    if (open) {
      setOperationId(null);
      setPrice("");
      setRate("");
      setQuota("");
    }
  }, [open]);

  const op = available.find((o) => o.id === operationId) ?? null;
  const fieldsQ = useQuery({
    queryKey: ["fields", operationId],
    queryFn: () => listFields(operationId!),
    enabled: !!operationId,
  });
  useEffect(() => {
    setVisible(new Set(fieldsQ.data?.map((f) => f.path) ?? []));
  }, [fieldsQ.data]);

  const priceMinor = price.trim() === "" ? undefined : Math.round(Number(price) * 100);
  const invalid =
    !op ||
    (priceMinor !== undefined && (!Number.isFinite(priceMinor) || priceMinor < 0)) ||
    [rate, quota].some((v) => v.trim() !== "" && !(Number.isInteger(Number(v)) && Number(v) > 0));

  const addMut = useMutation({
    mutationFn: () =>
      addPlanEntitlement(planId, {
        serviceCode: op!.service.code,
        operationCode: op!.code,
        unitPriceOverrideMinor: priceMinor,
        rateLimitPerMinute: rate.trim() ? Number(rate) : undefined,
        monthlyQuota: quota.trim() ? Number(quota) : undefined,
        visibleFieldPaths: [...visible],
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["plan-entitlements", planId] });
      qc.invalidateQueries({ queryKey: ["plan-field-entitlements", planId] });
      toast.success(t("plans.addOperation.added", { operation: op!.name }));
      onClose();
    },
    onError: (e: any) => toast.error(e?.response?.data?.message ?? t("plans.addOperation.error")),
  });

  const toggle = (path: string) => {
    const next = new Set(visible);
    if (next.has(path)) next.delete(path);
    else next.add(path);
    setVisible(next);
  };

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={t("plans.addOperation.title")}
      description={t("plans.addOperation.description")}
      size="lg"
      footer={
        <>
          <Button variant="ghost" onClick={onClose}>
            {t("common.cancel")}
          </Button>
          <Button loading={addMut.isPending} disabled={invalid} onClick={() => addMut.mutate()}>
            {t("plans.addOperation.submit")}
          </Button>
        </>
      }
    >
      <div className="space-y-5">
        <div>
          <Label>{t("plans.addOperation.operation")}</Label>
          {available.length ? (
            <Select
              value={operationId}
              onChange={(v) => setOperationId(v)}
              placeholder={t("plans.addOperation.choose")}
              options={available.map((o) => ({
                value: o.id,
                label: `${o.service.name} · ${o.name}`,
                description: `${o.service.code} / ${o.code} · ${t("plans.addOperation.catalogPrice", {
                  price: formatMoneyMinor(o.defaultUnitPriceMinor, o.currency),
                })}`,
              }))}
            />
          ) : (
            <p className="text-xs text-text-muted">{t("plans.addOperation.allAdded")}</p>
          )}
          {op?.description && <p className="mt-1 text-xs text-text-muted">{op.description}</p>}
        </div>

        <div className="grid gap-4 sm:grid-cols-3">
          <div>
            <Label htmlFor="opPrice">
              {t("plans.addOperation.price", { currency: op?.currency ?? "YER" })}
            </Label>
            <Input
              id="opPrice"
              type="number"
              min={0}
              step="0.01"
              dir="ltr"
              placeholder={op ? String(op.defaultUnitPriceMinor / 100) : ""}
              value={price}
              onChange={(e) => setPrice(e.target.value)}
            />
            <p className="mt-1 text-[11px] text-text-muted">{t("plans.addOperation.priceHint")}</p>
          </div>
          <div>
            <Label htmlFor="opRate">{t("plans.detail.rateLabel")}</Label>
            <Input id="opRate" type="number" min={1} dir="ltr" placeholder={t("plans.detail.unlimited")}
              value={rate} onChange={(e) => setRate(e.target.value)} />
            <p className="mt-1 text-[11px] text-text-muted">{t("plans.addOperation.rateHint")}</p>
          </div>
          <div>
            <Label htmlFor="opQuota">{t("plans.detail.quotaLabel")}</Label>
            <Input id="opQuota" type="number" min={1} dir="ltr" placeholder={t("plans.detail.unlimited")}
              value={quota} onChange={(e) => setQuota(e.target.value)} />
            <p className="mt-1 text-[11px] text-text-muted">{t("plans.addOperation.quotaHint")}</p>
          </div>
        </div>

        {op && (
          <div>
            <Label>{t("plans.addOperation.fields")}</Label>
            <p className="mb-2 text-xs text-text-muted">{t("plans.addOperation.fieldsHint")}</p>
            {fieldsQ.data?.length ? (
              <div className="grid gap-1.5 sm:grid-cols-2">
                {fieldsQ.data.map((f) => (
                  <label
                    key={f.id}
                    className="flex items-start gap-2 rounded-lg border border-border/10 bg-bg-elevated/30 px-3 py-2 text-xs cursor-pointer"
                  >
                    <input type="checkbox" className="mt-0.5" checked={visible.has(f.path)} onChange={() => toggle(f.path)} />
                    <span>
                      <span className="font-mono text-text">{f.path}</span>
                      {f.description && <span className="block text-text-muted">{f.description}</span>}
                    </span>
                  </label>
                ))}
              </div>
            ) : (
              <p className="text-xs text-text-muted">{t("plans.addOperation.noFields")}</p>
            )}
          </div>
        )}
      </div>
    </Dialog>
  );
}
