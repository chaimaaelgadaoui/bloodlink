import { http, useMock, mockResult } from "./client";
import { mockAlerts, mockDb, nextEligibleDate, requireMockRole } from "./mock";
import { profileSchema } from "./validation";
import type { Donneur, Don, DemandeDon, Eligibility, Centre } from "./models";
export const donorApi = {
  me: () =>
    useMock
      ? mockResult(() => {
          requireMockRole("DONNEUR");
          return mockDb.donor;
        })
      : http<Donneur>("/api/donors/me"),
  update: async (input: unknown) => {
    const data = profileSchema.parse(input);
    return useMock
      ? mockResult(() => {
          requireMockRole("DONNEUR");
          return Object.assign(mockDb.donor, data);
        })
      : http<Donneur>("/api/donors/me", "PUT", data);
  },
  eligibility: () =>
    useMock
      ? mockResult(() => {
          const date = nextEligibleDate(mockDb.donor);
          return {
            eligible: date.getTime() <= Date.now(),
            dateEligibilite: date.toISOString().slice(0, 10),
          };
        })
      : http<Eligibility>("/api/donors/me/eligibility"),
  donations: () =>
    useMock
      ? mockResult(() => mockDb.donations.filter((d) => d.donneurId === 1))
      : http<Don[]>("/api/donors/me/donations"),
  alerts: () =>
    useMock
      ? mockResult(() => mockAlerts())
      : Promise.all([
          http<DemandeDon[]>("/api/requests"),
          // Nom et adresse des centres : center-service (si indisponible, on affiche seulement le numero)
          http<Centre[]>("/api/centers").catch(() => [] as Centre[]),
        ]).then(([demandes, centres]) =>
          demandes.map((d): DemandeDon => {
            // Centre absent de la liste : on garde la demande sans fiche centre
            const centre = d.centre ?? centres.find((c) => c.id === d.centreId);
            return centre ? { ...d, centre } : d;
          }),
        ),
};
