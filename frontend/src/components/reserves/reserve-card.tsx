import { useTranslation } from "react-i18next";

import type { ReserveGroupe } from "@/api/models";
import { fillPercent } from "@/lib/reserves";
import { stockLevel } from "@/lib/stock";

const levelKey = { critical: "levelCritical", low: "levelLow", ok: "levelOk" } as const;

export function ReserveCard({
  reserve,
  focused,
  onFocusGroup,
}: {
  reserve: ReserveGroupe;
  focused?: boolean;
  onFocusGroup?: () => void;
}) {
  const { t } = useTranslation();
  const level = stockLevel(reserve);
  const fill = reserve.quantitePoches === 0 ? 0 : fillPercent(reserve);

  return (
    <article className="reserve-card" data-level={level} data-focused={focused}>
      <div className="reserve-card-head">
        <strong>
          {onFocusGroup ? (
            <button
              className="reserve-focus"
              type="button"
              aria-pressed={focused}
              onClick={onFocusGroup}
            >
              <bdi>{reserve.groupeSanguin}</bdi>
            </button>
          ) : (
            <bdi>{reserve.groupeSanguin}</bdi>
          )}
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
