import { useTranslation } from "react-i18next";

import type { ReserveGroupe } from "@/api/models";
import { fillPercent } from "@/lib/reserves";
import { stockLevel } from "@/lib/stock";

const levelKey = { critical: "levelCritical", low: "levelLow", ok: "levelOk" } as const;

export function ReserveCard({ reserve }: { reserve: ReserveGroupe }) {
  const { t } = useTranslation();
  const level = stockLevel(reserve);
  const fill = reserve.quantitePoches === 0 ? 0 : fillPercent(reserve);

  return (
    <article className="reserve-card" data-level={level}>
      <div className="reserve-card-head">
        <strong>
          <bdi>{reserve.groupeSanguin}</bdi>
        </strong>
        <span>{t(levelKey[level])}</span>
      </div>
      <progress
        aria-label={`${t("stockLevels")} · ${reserve.groupeSanguin}`}
        value={fill}
        max={100}
      >
        {fill}%
      </progress>
      <small>{t("bags", { count: reserve.quantitePoches })}</small>
    </article>
  );
}
