// Traduction entre les objets JSON du vrai backend (Spring Boot) et les modèles du frontend.
// Le mode mock n'utilise pas ce fichier. Contrat relevé dans le code des services le 23/11/2026.
import type { Centre, DemandeDon, PointsDonneur, StockSang } from "./models";

const GROUPS: Record<string, string> = {
  "A+": "A_POSITIF",
  "A-": "A_NEGATIF",
  "B+": "B_POSITIF",
  "B-": "B_NEGATIF",
  "AB+": "AB_POSITIF",
  "AB-": "AB_NEGATIF",
  "O+": "O_POSITIF",
  "O-": "O_NEGATIF",
};

/** "A+" -> "A_POSITIF" (enum Java du request-service et du center-service). */
export function toBackendGroup(group: string): string {
  return GROUPS[group] ?? group;
}

/** "A_POSITIF" -> "A+". Une valeur déjà au format "A+" est renvoyée telle quelle. */
export function fromBackendGroup(value: string): string {
  return Object.keys(GROUPS).find((g) => GROUPS[g] === value) ?? value;
}

const URGENCES: Record<string, string> = {
  NORMALE: "NORMAL",
  URGENTE: "ELEVE",
  CRITIQUE: "CRITIQUE",
};

export function toBackendUrgence(urgence: string): string {
  return URGENCES[urgence] ?? urgence;
}

export function fromBackendUrgence(value: string): string {
  return Object.keys(URGENCES).find((u) => URGENCES[u] === value) ?? value;
}

/** Statuts du request-service : EN_ATTENTE et EN_COURS sont des demandes encore ouvertes. */
export function fromBackendStatutDemande(value: string): string {
  return value === "EN_ATTENTE" || value === "EN_COURS" ? "ACTIVE" : value;
}

/** Niveaux du loyalty-service (application.yaml : argent-seuil 500, or-seuil 1500). */
export const LOYALTY_LEVELS = [
  { niveau: "Bronze", min: 0 },
  { niveau: "Argent", min: 500 },
  { niveau: "Or", min: 1500 },
];

export function fromBackendNiveau(value: string): string {
  const niveau = value.charAt(0) + value.slice(1).toLowerCase();
  return LOYALTY_LEVELS.some((l) => l.niveau === niveau) ? niveau : value;
}

/** Points, niveau et progression vers le niveau suivant, calculés à partir des points cumulés. */
export function withProgression(
  base: Omit<PointsDonneur, "progression" | "prochainNiveau" | "pointsProchainNiveau">,
  pointsCumules: number,
): PointsDonneur {
  const index = LOYALTY_LEVELS.findIndex((l) => l.niveau === base.niveau);
  const current = LOYALTY_LEVELS[index];
  const next = LOYALTY_LEVELS[index + 1];
  if (!current || !next) return { ...base, progression: 100 };
  const progression = Math.round(((pointsCumules - current.min) / (next.min - current.min)) * 100);
  return {
    ...base,
    progression: Math.min(100, Math.max(0, progression)),
    prochainNiveau: next.niveau,
    pointsProchainNiveau: Math.max(0, next.min - pointsCumules),
  };
}

// ---------------------------------------------------------------- objets du backend

export interface BackendDemande {
  id: number;
  centreId: number;
  groupeSanguin: string;
  quantiteRequise: number;
  niveauUrgence: string;
  statut: string;
  dateCreation: string;
  dateExpiration: string | null;
}

export function fromBackendDemande(d: BackendDemande, centre?: Centre): DemandeDon {
  return {
    id: d.id,
    centreId: d.centreId,
    groupeSanguinDemande: fromBackendGroup(d.groupeSanguin),
    quantiteNecessaire: d.quantiteRequise,
    urgence: fromBackendUrgence(d.niveauUrgence),
    statut: fromBackendStatutDemande(d.statut),
    dateCreation: d.dateCreation,
    // Sans date limite, la demande reste ouverte : on la place loin dans le futur pour l'affichage.
    dateExpiration: d.dateExpiration ?? "2999-12-31T23:59:59",
    ...(centre ? { centre } : {}),
  };
}

export interface BackendStock {
  groupeSanguin: string;
  quantitePoches: number;
  seuilAlerte: number;
  enAlerte: boolean;
  dateMAJ: string;
}

export function fromBackendStock(s: BackendStock, index: number, centreId: number): StockSang {
  return {
    // Le center-service identifie une ligne par son groupe : on numérote les lignes pour l'affichage.
    id: index + 1,
    centreId,
    groupeSanguin: fromBackendGroup(s.groupeSanguin),
    quantitePoches: s.quantitePoches,
    seuilAlerte: s.seuilAlerte,
    dateMAJ: s.dateMAJ,
  };
}

/** Réponse d'un donneur côté centre (GET /api/requests/{id}/donors). */
export interface BackendSuiviDonneur {
  donneurId: number;
  distanceKm: number | null;
  dateNotification: string;
  etat: "EN_ATTENTE" | "CONFIRME" | "DECLINE";
  dateReponse: string | null;
}

/** Don côté request-service (GET /api/requests/{id}/dons). */
export interface BackendDon {
  id: number;
  demandeId: number;
  donneurId: number;
  quantite: number;
  statut: string;
  dateDon: string | null;
  validePar: string | null;
  dateValidation: string | null;
}
