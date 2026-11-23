import { http, useMock, mockResult } from "./client";
import { mockAlerts, mockDb, nextEligibleDate, requireMockRole } from "./mock";
import { profileSchema } from "./validation";
import { fromBackendDemande, type BackendDemande } from "./backend";
import { centreById, forgetMyDonor, myDonor } from "./identity";
import type { Donneur, Don, DemandeDon, Eligibility } from "./models";

/** Quels groupes peuvent donner à un receveur donné. */
const COMPATIBLE_DONORS: Record<string, string[]> = {
  "O-": ["O-"],
  "O+": ["O+", "O-"],
  "A-": ["A-", "O-"],
  "A+": ["A+", "A-", "O+", "O-"],
  "B-": ["B-", "O-"],
  "B+": ["B+", "B-", "O+", "O-"],
  "AB-": ["AB-", "A-", "B-", "O-"],
  "AB+": ["O-", "O+", "A-", "A+", "B-", "B+", "AB-", "AB+"],
};

export const donorApi = {
  me: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("DONNEUR");
          return mockDb.donor;
        })
      : myDonor(),
  update: async (input: unknown) => {
    const data = profileSchema.parse(input);
    if (useMock) {
      return mockResult(() => {
        requireMockRole("DONNEUR");
        return Object.assign(mockDb.donor, data);
      });
    }
    const updated = await http<Donneur>("/api/donors/me", "PUT", data);
    forgetMyDonor();
    return updated;
  },
  /** donor-service : { eligible, statut, dateEligibilite (peut être null), raisons }. */
  eligibility: async (): Promise<Eligibility> => {
    if (useMock) {
      return mockResult(() => {
        const date = nextEligibleDate(mockDb.donor);
        return {
          eligible: date.getTime() <= Date.now(),
          dateEligibilite: date.toISOString().slice(0, 10),
        };
      });
    }
    const r = await http<{ eligible: boolean; dateEligibilite: string | null }>(
      "/api/donors/me/eligibility",
    );
    return { eligible: r.eligible, dateEligibilite: r.dateEligibilite ?? "" };
  },
  /** donor-service (table don_historique), enrichi du nom de chaque centre. */
  donations: async (): Promise<Don[]> => {
    if (useMock) return mockResult(() => mockDb.donations.filter((d) => d.donneurId === 1));
    const list = await http<Don[]>("/api/donors/me/donations");
    return Promise.all(
      list.map(async (d) => {
        const centre = await centreById(d.centreId);
        return centre ? { ...d, centre } : d;
      }),
    );
  },
  /**
   * Alertes du donneur. Le backend n'a pas encore de route « mes alertes » : on prend les demandes
   * ouvertes du request-service, on garde celles compatibles avec son groupe, et on ajoute le centre
   * et sa réponse s'il a déjà répondu.
   */
  alerts: async (): Promise<DemandeDon[]> => {
    if (useMock) return mockResult(() => mockAlerts());
    const [me, ouvertes] = await Promise.all([
      myDonor(),
      http<BackendDemande[]>("/api/requests/ouvertes"),
    ]);
    const compatibles = ouvertes
      .map((d) => fromBackendDemande(d))
      .filter((d) => (COMPATIBLE_DONORS[d.groupeSanguinDemande] ?? []).includes(me.groupeSanguin));
    return Promise.all(
      compatibles.map(async (d) => {
        const [centre, reponses] = await Promise.all([
          centreById(d.centreId),
          http<{ donneurId: number; reponse: string }[]>(`/api/requests/${d.id}/responses`).catch(
            () => [],
          ),
        ]);
        const mine = reponses.find((r) => r.donneurId === me.id);
        return { ...d, ...(centre ? { centre } : {}), ...(mine ? { reponse: mine.reponse } : {}) };
      }),
    );
  },
};
