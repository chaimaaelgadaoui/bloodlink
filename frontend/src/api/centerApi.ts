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
  bloodGroups,
  type Centre,
  type StockSang,
  type Donneur,
  type ReserveCentre,
} from "./models";

export interface CenterStats {
  monthly: { month: number; dons: number }[];
  stock: StockSang[];
}

/** Noms des groupes cote center-service, dans le meme ordre que bloodGroups ("A+" ... "O-"). */
const GROUPES_API = [
  "A_POSITIF",
  "A_NEGATIF",
  "B_POSITIF",
  "B_NEGATIF",
  "AB_POSITIF",
  "AB_NEGATIF",
  "O_POSITIF",
  "O_NEGATIF",
] as const;

/** Format renvoye par le center-service (StockResponse). */
interface StockApi {
  groupeSanguin: string;
  quantitePoches: number;
  seuilAlerte: number;
  enAlerte: boolean;
  dateMAJ: string | null;
}

/** Adapte un stock du center-service au format du frontend (id = position du groupe, de 1 a 8). */
function versStock(index: number, s?: StockApi): StockSang {
  return {
    id: index + 1,
    centreId: 0,
    groupeSanguin: bloodGroups[index] ?? "",
    quantitePoches: s?.quantitePoches ?? 0,
    seuilAlerte: s?.seuilAlerte ?? 0,
    dateMAJ: s?.dateMAJ ?? "",
  };
}

/** Les 8 groupes du centre connecte ; un groupe jamais saisi vaut 0 poche. */
async function stockReel(): Promise<StockSang[]> {
  const res = await http<{ nombreGroupesEnAlerte: number; stocks: StockApi[] }>("/api/stocks/me");
  return bloodGroups.map((_, i) =>
    versStock(
      i,
      res.stocks.find((s) => s.groupeSanguin === GROUPES_API[i]),
    ),
  );
}

/** Format renvoye par GET /api/public/reserves (center-service). */
interface ReserveCentreApi {
  centre: Centre;
  stock: { groupeSanguin: string; quantitePoches: number; seuilAlerte: number }[];
}

/** Adapte les reserves du center-service : groupes "A_POSITIF" -> "A+", dans l'ordre de bloodGroups. */
function versReserves(liste: ReserveCentreApi[]): ReserveCentre[] {
  return liste.map((r) => ({
    centre: r.centre,
    stock: bloodGroups.map((groupe, i) => {
      const s = r.stock.find((x) => x.groupeSanguin === GROUPES_API[i]);
      return {
        groupeSanguin: groupe,
        quantitePoches: s?.quantitePoches ?? 0,
        seuilAlerte: s?.seuilAlerte ?? 0,
      };
    }),
  }));
}

export const centerApi = {
  me: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return mockDb.center;
        })
      : http<Centre>("/api/centers/me"),
  update: (input: Centre) =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return Object.assign(mockDb.center, input);
        })
      : http<Centre>("/api/centers/me", "PUT", input),
  stock: () => (useMock ? mockResult(() => mockDb.stock) : stockReel()),
  updateStock: (id: number, input: unknown) => {
    const data = stockSchema.parse(input);
    return useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          const stock = mockDb.stock.find((s) => s.id === id);
          if (!stock) throw new Error("error");
          return Object.assign(stock, data);
        })
      : http<StockApi>(`/api/stocks/me/${GROUPES_API[id - 1]}`, "PUT", data).then((s) =>
          versStock(id - 1, s),
        );
  },
  nearby: () =>
    useMock
      ? mockResult(() => mockNearbyDonors())
      : http<Donneur[]>("/api/centers/me/nearby-donors"),
  stats: () =>
    useMock
      ? mockResult(() => ({
          monthly: mockMonthlyDonations(),
          stock: mockDb.stock,
        }))
      : Promise.all([
          stockReel(),
          http<{ month: number; dons: number }[]>("/api/centers/me/stats/dons-mensuels"),
        ]).then(([stock, monthly]) => ({ monthly, stock })),
  /** Public, sans connexion : reserves par centre et par groupe, sans donnee personnelle. */
  reserves: () =>
    useMock
      ? mockResult(() => mockReserves())
      : http<ReserveCentreApi[]>("/api/public/reserves").then(versReserves),
};
