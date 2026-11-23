import { http, useMock, mockResult } from "./client";
import { mockDb, mockPoints, exchangeMockReward } from "./mock";
import { fromBackendNiveau, withProgression } from "./backend";
import type { PointsDonneur, Recompense, EchangeRecompense } from "./models";

export const loyaltyApi = {
  /** loyalty-service : GET /api/loyalty/mes-points -> { pointsActuels, pointsCumules, niveau, nombreDonsTotal }. */
  me: async (): Promise<PointsDonneur> => {
    if (useMock) return mockResult(() => mockPoints());
    const r = await http<{
      pointsActuels: number;
      pointsCumules: number;
      niveau: string;
      nombreDonsTotal: number;
    }>("/api/loyalty/mes-points");
    return withProgression(
      {
        id: 0,
        donneurId: 0,
        pointsActuels: r.pointsActuels,
        niveau: fromBackendNiveau(r.niveau),
        nombreDonsTotal: r.nombreDonsTotal,
      },
      r.pointsCumules,
    );
  },
  /** loyalty-service : GET /api/loyalty/recompenses. */
  rewards: () =>
    useMock ? mockResult(() => mockDb.rewards) : http<Recompense[]>("/api/loyalty/recompenses"),
  /** loyalty-service : POST /api/loyalty/echanges -> { echange: { code, … }, pointsRestants }. */
  exchange: async (id: number): Promise<EchangeRecompense> => {
    if (useMock) return mockResult(() => exchangeMockReward(id));
    const r = await http<{
      echange: {
        id: number;
        recompenseId: number;
        code: string;
        statut: string;
        dateEchange: string;
      };
    }>("/api/loyalty/echanges", "POST", { recompenseId: id });
    return {
      id: r.echange.id,
      donneurId: 0,
      recompenseId: r.echange.recompenseId,
      dateEchange: r.echange.dateEchange,
      statut: r.echange.statut,
      codeUtilisation: r.echange.code,
    };
  },
};
