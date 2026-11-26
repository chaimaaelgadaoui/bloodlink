import { http, useMock, mockResult } from "./client";
import { mockDb, mockPoints, exchangeMockReward } from "./mock";
import type { PointsDonneur, Recompense, EchangeRecompense } from "./models";

/** Formats renvoyes par le loyalty-service [SCRUM-81, SCRUM-82]. */
interface MesPointsApi {
  pointsActuels: number;
  pointsCumules: number;
  niveau: string;
  nombreDonsTotal: number;
}
interface RecompenseApi {
  id: number;
  nom: string;
  description: string;
  type: string;
  coutPoints: number;
  stockDisponible: number;
  disponible: boolean;
}
interface EchangeApi {
  id: number;
  recompenseId: number;
  code: string;
  statut: string;
  dateEchange: string;
}
interface EchangeEffectueApi {
  echange: EchangeApi;
  pointsRestants: number;
}

/** Seuils des niveaux : memes valeurs par defaut que le loyalty-service (loyalty.niveaux). */
const SEUIL_ARGENT = 500;
const SEUIL_OR = 1500;

/** Ajoute la progression vers le niveau suivant, calculee sur les points cumules. */
function versPoints(p: MesPointsApi): PointsDonneur {
  const base: PointsDonneur = {
    id: 0,
    donneurId: 0,
    pointsActuels: p.pointsActuels,
    niveau: p.niveau,
    nombreDonsTotal: p.nombreDonsTotal,
  };
  if (p.niveau === "OR") return base;
  const debut = p.niveau === "ARGENT" ? SEUIL_ARGENT : 0;
  const cible = p.niveau === "ARGENT" ? SEUIL_OR : SEUIL_ARGENT;
  const progression = Math.round(((p.pointsCumules - debut) / (cible - debut)) * 100);
  return {
    ...base,
    progression: Math.min(100, Math.max(0, progression)),
    prochainNiveau: p.niveau === "ARGENT" ? "OR" : "ARGENT",
    pointsProchainNiveau: Math.max(0, cible - p.pointsCumules),
  };
}

function versRecompense(r: RecompenseApi): Recompense {
  return {
    id: r.id,
    nom: r.nom,
    description: r.description,
    coutPoints: r.coutPoints,
    type: r.type,
    stockDisponible: r.stockDisponible,
  };
}

function versEchange(e: EchangeApi): EchangeRecompense {
  return {
    id: e.id,
    donneurId: 0,
    recompenseId: e.recompenseId,
    dateEchange: e.dateEchange,
    statut: e.statut,
    codeUtilisation: e.code,
  };
}

export const loyaltyApi = {
  me: () =>
    useMock
      ? mockResult(() => mockPoints())
      : http<MesPointsApi>("/api/loyalty/mes-points").then(versPoints),
  rewards: () =>
    useMock
      ? mockResult(() => mockDb.rewards)
      : http<RecompenseApi[]>("/api/loyalty/recompenses").then((l) => l.map(versRecompense)),
  exchange: (id: number) =>
    useMock
      ? mockResult(() => exchangeMockReward(id))
      : http<EchangeEffectueApi>("/api/loyalty/echanges", "POST", { recompenseId: id }).then((r) =>
          versEchange(r.echange),
        ),
  /** Historique des echanges du donneur connecte. */
  exchanges: () =>
    useMock
      ? mockResult(() => [] as EchangeRecompense[])
      : http<EchangeApi[]>("/api/loyalty/mes-echanges").then((l) => l.map(versEchange)),
};