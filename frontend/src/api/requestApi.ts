import { z } from "zod";
import { http, useMock, mockResult } from "./client";
import { mockDb, requireMockRole, validateMockDonation } from "./mock";
import { requestSchema } from "./validation";
import {
  fromBackendDemande,
  toBackendGroup,
  toBackendUrgence,
  type BackendDemande,
  type BackendDon,
  type BackendSuiviDonneur,
} from "./backend";
import { myCentre, myDonor } from "./identity";
import { decodeToken, readToken } from "./session";
import type { DemandeDon, DonorResponse, Don } from "./models";
export const requestApi = {
  list: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return mockDb.requests.filter((r) => r.centreId === mockDb.center.id);
        })
      : myCentre().then(async (centre) => {
          const list = await http<BackendDemande[]>(`/api/requests?centreId=${centre.id}`);
          return list
            .map((d) => fromBackendDemande(d, centre))
            .sort((a, b) => b.dateCreation.localeCompare(a.dateCreation));
        }),
  create: (input: unknown) => {
    const data = requestSchema.parse(input);
    return useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          const request = {
            ...data,
            id: Date.now(),
            centreId: mockDb.center.id,
            statut: "ACTIVE",
            dateCreation: new Date().toISOString(),
            centre: mockDb.center,
          };
          mockDb.requests.unshift(request);
          return request;
        })
      : myCentre().then(async (centre) => {
          const created = await http<BackendDemande>("/api/requests", "POST", {
            centreId: centre.id,
            groupeSanguin: toBackendGroup(data.groupeSanguinDemande),
            quantiteRequise: data.quantiteNecessaire,
            niveauUrgence: toBackendUrgence(data.urgence),
            latitude: centre.latitude,
            longitude: centre.longitude,
            dateExpiration: data.dateExpiration,
          });
          return fromBackendDemande(created, centre);
        });
  },
  respond: (id: number, reponse: string): Promise<{ reponse?: string }> => {
    z.enum(["CONFIRME", "DECLINE"]).parse(reponse);
    return useMock
      ? mockResult(() => {
          requireMockRole("DONNEUR");
          const request = mockDb.requests.find((r) => r.id === id);
          if (
            !request ||
            request.statut === "EXPIREE" ||
            new Date(request.dateExpiration) < new Date()
          )
            throw new Error("error");
          request.reponse = reponse;
          let row = mockDb.responses.find((r) => r.don.demandeId === id && r.donneur.id === 1);
          if (!row) {
            row = {
              donneur: mockDb.donor,
              reponse,
              don: {
                id: Date.now(),
                donneurId: 1,
                centreId: request.centreId,
                demandeId: id,
                quantite: 1,
                datePrelevement: new Date().toISOString(),
                statut: "PLANIFIE",
              },
            };
            mockDb.responses.push(row);
          }
          row.reponse = reponse;
          return request;
        })
      : myDonor().then((me) =>
          http<{ reponse: string }>(`/api/requests/${id}/responses`, "POST", {
            donneurId: me.id,
            reponse,
          }),
        );
  },
  responses: (id: number) =>
    useMock
      ? mockResult(() => {
          requireMockRole("CENTRE");
          return mockDb.responses.filter((r) => r.don.demandeId === id);
        })
      : realResponses(id),
  /** request-service : POST /api/dons/{id}/validation { validePar } puis événement don-valide. */
  validate: (id: number) =>
    useMock
      ? mockResult(() => validateMockDonation(id))
      : http<Don>(`/api/dons/${id}/validation`, "POST", { validePar: whoValidates() }),
};

/**
 * Suivi d'une demande côté centre : les donneurs notifiés (GET /donors) et leurs dons (GET /dons).
 * Le centre ne reçoit pas le nom ni le téléphone des donneurs (minimisation des données) :
 * on affiche leur numéro de donneur.
 */
async function realResponses(id: number): Promise<DonorResponse[]> {
  const [suivi, dons] = await Promise.all([
    http<{ donneurs: BackendSuiviDonneur[] }>(`/api/requests/${id}/donors`),
    http<BackendDon[]>(`/api/requests/${id}/dons`),
  ]);
  return suivi.donneurs.map((s) => {
    const don = dons.find((d) => d.donneurId === s.donneurId);
    return {
      donneur: {
        id: s.donneurId,
        nom: `BL-${String(s.donneurId).padStart(6, "0")}`,
        email: "",
        telephone: "—",
        groupeSanguin: "—",
        dateNaissance: "",
        poids: 0,
        latitude: 0,
        longitude: 0,
        dateDernierDon: null,
        statutEligibilite: "",
      },
      reponse: s.etat === "EN_ATTENTE" ? "SANS_REPONSE" : s.etat,
      don: {
        id: don?.id ?? 0,
        donneurId: s.donneurId,
        centreId: 0,
        demandeId: id,
        quantite: don?.quantite ?? 1,
        datePrelevement: don?.dateDon ?? s.dateReponse ?? s.dateNotification,
        statut: don?.statut ?? "PLANIFIE",
      },
    };
  });
}

/** Nom enregistré dans validePar : l'e-mail du membre du personnel connecté si le jeton le contient. */
function whoValidates(): string {
  const token = readToken();
  const claims = token ? decodeToken(token) : null;
  return claims?.email ?? `centre-${claims?.sub ?? "inconnu"}`;
}
