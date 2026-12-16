import { ApiError, http, useMock, mockResult } from "./client";
import { centers, requireMockRole } from "./mock";
import { creationCentreSchema } from "./validation";
import type { AuditPage, CompteCentre } from "./models";

export interface AuditFilters {
  donneurId?: string;
  acteurId?: string;
  /** Format datetime-local ("2026-12-01T08:30"). */
  depuis?: string;
  jusqua?: string;
  page: number;
  taille: number;
}

// Mode démo : comptes en mémoire, construits à partir des centres de démonstration.
const comptes: CompteCentre[] = centers.map((c, i) => ({
  id: 100 + i,
  nom: c.nom,
  email: `contact${i + 1}@centre-demo.ma`,
  ville: c.ville ?? null,
  adresse: c.adresse,
  actif: i !== 3,
  emailVerifie: i !== 2,
}));

const ACTIONS = [
  "CONSULTATION_PROFIL",
  "RECHERCHE_DONNEURS",
  "CONSULTATION_DOCUMENT",
  "DONNEURS_PROCHES",
];
const journal = Array.from({ length: 47 }, (_, i) => ({
  id: 500 - i,
  acteurId: 100 + (i % Math.max(centers.length, 1)),
  acteurRole: "CENTRE",
  action: ACTIONS[i % ACTIONS.length] ?? "CONSULTATION_PROFIL",
  donneurId: 1 + ((i * 7) % 12),
  dateAcces: new Date(Date.now() - i * 3_600_000 * 5).toISOString(),
}));

const sansHeure = (v?: string) => (v && v.length === 16 ? `${v}:00` : v);

export const adminApi = {
  centres: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("ADMIN");
          return [...comptes];
        })
      : http<CompteCentre[]>("/api/admin/centres"),

  creer: (input: unknown) => {
    const data = creationCentreSchema.parse(input);
    const body = { ...data, telephone: data.telephone || null };
    return useMock
      ? mockResult(() => {
          requireMockRole("ADMIN");
          if (comptes.some((c) => c.email.toLowerCase() === data.email.toLowerCase())) {
            throw new ApiError(409, "Un compte existe déjà avec cet e-mail");
          }
          const compte: CompteCentre = {
            id: Math.max(0, ...comptes.map((c) => c.id)) + 1,
            nom: data.nom,
            email: data.email,
            ville: data.ville,
            adresse: data.adresse,
            actif: true,
            emailVerifie: false,
          };
          comptes.push(compte);
          return compte;
        })
      : http<CompteCentre>("/api/admin/centres", "POST", body);
  },

  renvoyerActivation: (id: number) =>
    useMock
      ? mockResult(() => {
          requireMockRole("ADMIN");
          return { message: "ok" };
        })
      : http<{ message: string }>(`/api/admin/centres/${id}/renvoyer-activation`, "POST"),

  changerStatut: (id: number, actif: boolean) =>
    useMock
      ? mockResult(() => {
          requireMockRole("ADMIN");
          const compte = comptes.find((c) => c.id === id);
          if (!compte) throw new ApiError(404, "Centre introuvable");
          compte.actif = actif;
          return compte;
        })
      : http<CompteCentre>(
          `/api/admin/centres/${id}/${actif ? "reactiver" : "desactiver"}`,
          "PATCH",
        ),

  audit: (f: AuditFilters) => {
    if (useMock) {
      return mockResult<AuditPage>(() => {
        requireMockRole("ADMIN");
        const depuis = f.depuis ? new Date(f.depuis).getTime() : -Infinity;
        const jusqua = f.jusqua ? new Date(f.jusqua).getTime() : Infinity;
        const lignes = journal.filter(
          (l) =>
            (!f.donneurId || l.donneurId === Number(f.donneurId)) &&
            (!f.acteurId || l.acteurId === Number(f.acteurId)) &&
            new Date(l.dateAcces).getTime() >= depuis &&
            new Date(l.dateAcces).getTime() <= jusqua,
        );
        return {
          contenu: lignes.slice(f.page * f.taille, (f.page + 1) * f.taille),
          page: f.page,
          taille: f.taille,
          total: lignes.length,
        };
      });
    }
    const q = new URLSearchParams();
    if (f.donneurId) q.set("donneurId", f.donneurId);
    if (f.acteurId) q.set("acteurId", f.acteurId);
    if (f.depuis) q.set("depuis", sansHeure(f.depuis) ?? "");
    if (f.jusqua) q.set("jusqua", sansHeure(f.jusqua) ?? "");
    q.set("page", String(f.page));
    q.set("taille", String(f.taille));
    return http<AuditPage>(`/api/admin/audit/donneurs?${q.toString()}`);
  },
};
