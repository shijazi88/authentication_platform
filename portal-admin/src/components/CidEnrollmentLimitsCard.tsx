import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { toast } from "sonner";
import { RotateCcw, Save, Smartphone, Undo2 } from "lucide-react";
import { getCidEnrollmentLimits, updateCidEnrollmentLimits, type CidEnrollmentLimits } from "@/api/settings";
import { Card, CardBody, CardHeader, CardTitle } from "@/components/ui/Card";
import { Button } from "@/components/ui/Button";
import { Input } from "@/components/ui/Input";
import { Label } from "@/components/ui/Label";
import { PageLoader } from "@/components/ui/Spinner";
import { formatDate } from "@/lib/format";

const FIELDS: { key: keyof CidEnrollmentLimits; max: number }[] = [
  { key: "maxFingerprintAttemptsPerDay", max: 100 },
  { key: "maxStartsPerNumberPerDay", max: 1000 },
  { key: "maxStartsPerIpPerHour", max: 10000 },
  { key: "maxDocumentAttempts", max: 20 },
];

/** Yemen ID app enrollment limits, applied within seconds (no redeploy). */
export function CidEnrollmentLimitsCard() {
  const { t } = useTranslation();
  const qc = useQueryClient();
  const q = useQuery({ queryKey: ["settings", "cid-enrollment-limits"], queryFn: getCidEnrollmentLimits });

  const [draft, setDraft] = useState<CidEnrollmentLimits | null>(null);
  useEffect(() => {
    if (q.data) setDraft(q.data.value);
  }, [q.data]);

  const saveMut = useMutation({
    mutationFn: (v: CidEnrollmentLimits) => updateCidEnrollmentLimits(v),
    onSuccess: (data) => {
      qc.setQueryData(["settings", "cid-enrollment-limits"], data);
      toast.success(t("settings.cidLimits.saved"));
    },
    onError: (e: any) => toast.error(e?.response?.data?.message ?? t("settings.cidLimits.error")),
  });

  if (q.isLoading || !draft || !q.data) return <PageLoader />;

  const defaults = q.data.defaults;
  const dirty = JSON.stringify(draft) !== JSON.stringify(q.data.value);
  const atDefaults = JSON.stringify(draft) === JSON.stringify(defaults);
  const invalid = FIELDS.some(({ key, max }) => !Number.isInteger(draft[key]) || draft[key] < 1 || draft[key] > max);

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <Smartphone className="h-4 w-4 text-accent-cyan" />
          <CardTitle>{t("settings.cidLimits.title")}</CardTitle>
        </div>
        <div className="flex items-center gap-1">
          <Button
            variant="ghost"
            size="sm"
            leftIcon={<Undo2 className="h-3.5 w-3.5" />}
            disabled={atDefaults}
            onClick={() => setDraft(defaults)}
          >
            {t("settings.cidLimits.useDefaults")}
          </Button>
          <Button
            variant="ghost"
            size="sm"
            leftIcon={<RotateCcw className="h-3.5 w-3.5" />}
            disabled={!dirty}
            onClick={() => setDraft(q.data.value)}
          >
            {t("common.cancel")}
          </Button>
          <Button
            size="sm"
            leftIcon={<Save className="h-3.5 w-3.5" />}
            loading={saveMut.isPending}
            disabled={!dirty || invalid}
            onClick={() => saveMut.mutate(draft)}
          >
            {t("settings.cidLimits.save")}
          </Button>
        </div>
      </CardHeader>
      <CardBody className="space-y-5">
        <p className="text-xs text-text-muted">{t("settings.cidLimits.intro")}</p>

        <div className="grid gap-4 sm:grid-cols-2">
          {FIELDS.map(({ key, max }) => (
            <div key={key} className="rounded-lg border border-border/10 bg-bg-elevated/30 p-4">
              <Label htmlFor={key}>{t(`settings.cidLimits.fields.${key}.label`)}</Label>
              <Input
                id={key}
                type="number"
                min={1}
                max={max}
                step={1}
                dir="ltr"
                value={Number.isNaN(draft[key]) ? "" : draft[key]}
                onChange={(e) => setDraft({ ...draft, [key]: e.target.valueAsNumber })}
              />
              <p className="mt-2 text-xs text-text-muted">{t(`settings.cidLimits.fields.${key}.hint`)}</p>
              <p className="mt-1 text-xs text-text-dim">
                {t("settings.cidLimits.default", { value: defaults[key] })}
              </p>
            </div>
          ))}
        </div>

        <p className="text-xs text-text-muted">{t("settings.cidLimits.note")}</p>

        {q.data.updatedAt && (
          <p className="text-xs text-text-dim">
            {t("settings.cidLimits.updatedBy", { who: q.data.updatedBy ?? "—", when: formatDate(q.data.updatedAt) })}
          </p>
        )}
      </CardBody>
    </Card>
  );
}
