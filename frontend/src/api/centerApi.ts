import { http, useMock, mockResult } from "./client";
import {
  mockDb,
  mockMonthlyDonations,
  mockNearbyDonors,
  mockReserves,
  requireMockRole,
} from "./mock";
import { stockSchema } from "./validation";
import {
  fromBackendStock,
  toBackendGroup,
  type BackendDemande,
  type BackendDon,
  type BackendStock,
} from "./backend";
import { myCentre } from "./identity";
import type { Centre, StockSang, Donneur, ReserveCentre } from "./models";

export interface CenterStats {
  monthly: { month: number; dons: number }[];
  stock: StockSang[];
}

/** center-service : GET /api/stocks/me -> { nombreGroupesEnAlerte, stocks: [...] }. */
async function realStock(): Promise<StockSang[]> {
  const [centre, r] = await Promise.all([
    myCentre(),
    http<{ stocks: BackendStock[] }>("/api/stocks/me"),
  ]);
  return r.stocks.map((s, i) => fromBackendStock(s, i, centre.id));
}

/**
 * Dons validés par mois sur les 6 derniers mois, mois en cours inclus. Le backend n'a pas encore de route de
 * statistiques : on additionne les dons validés de chaque demande du centre (request-service).
 */
async function realMonthly(): Promise<CenterStats["monthly"]> {
  const centre = await myCentre();
  const demandes = await http<BackendDemande[]>(`/api/requests?centreId=${centre.id}`);
  const dons = (
    await Promise.all(demandes.map((d) => http<BackendDon[]>(`/api/requests/${d.id}/dons`)))
  ).flat();
  const today = new Date();
  const months: CenterStats["monthly"] = [];
  for (let k = 5; k >= 0; k--) {
    const first = new Date(today.getFullYear(), today.getMonth() - k, 1);
    const last = new Date(today.getFullYear(), today.getMonth() - k + 1, 1);
    const count = dons.filter((d) => {
      const t = new Date(d.dateValidation ?? d.dateDon ?? "").getTime();
      return d.statut === "VALIDE" && t >= first.getTime() && t < last.getTime();
    }).length;
    months.push({ month: first.getMonth() + 1, dons: count });
  }
  return months;
}

export const centerApi = {
  me: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return mockDb.center;
        })
      : myCentre(),
  update: (input: Centre) =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return Object.assign(mockDb.center, input);
        })
      : http<Centre>("/api/centers/me", "PUT", input),
  stock: () => (useMock ? mockResult(() => mockDb.stock) : realStock()),
  /**
   * Seuil d'alerte d'un groupe. Le center-service identifie la ligne par son groupe
   * (PUT /api/stocks/me/{groupe}) et attend aussi la quantité : on renvoie la quantité actuelle.
   */
  updateStock: async (row: StockSang, input: unknown): Promise<StockSang> => {
    const data = stockSchema.parse(input);
    if (useMock) {
      return mockResult(() => {
        requireMockRole("CENTRE");
        const stock = mockDb.stock.find((s) => s.id === row.id);
        if (!stock) throw new Error("error");
        return Object.assign(stock, data);
      });
    }
    const updated = await http<BackendStock>(
      `/api/stocks/me/${toBackendGroup(row.groupeSanguin)}`,
      "PUT",
      { quantitePoches: row.quantitePoches, seuilAlerte: data.seuilAlerte },
    );
    return fromBackendStock(updated, row.id - 1, row.centreId);
  },
  /** Pas encore de route dans le backend (à demander au donor-service) : liste vide en mode réel. */
  nearby: () => (useMock ? mockResult(() => mockNearbyDonors()) : Promise.resolve([] as Donneur[])),
  stats: async (): Promise<CenterStats> => {
    if (useMock)
      return mockResult(() => ({ monthly: mockMonthlyDonations(), stock: mockDb.stock }));
    const [monthly, stock] = await Promise.all([realMonthly(), realStock()]);
    return { monthly, stock };
  },
  /**
   * Public, sans connexion : réserves par centre et par groupe, sans donnée personnelle.
   * Pas encore de route publique dans le center-service : liste vide en mode réel.
   */
  reserves: () =>
    useMock ? mockResult(() => mockReserves()) : Promise.resolve([] as ReserveCentre[]),
};
