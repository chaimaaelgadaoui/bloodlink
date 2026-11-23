import { describe, expect, it } from "vitest";

import {
  fromBackendDemande,
  fromBackendGroup,
  fromBackendNiveau,
  fromBackendStatutDemande,
  fromBackendStock,
  toBackendGroup,
  toBackendUrgence,
  withProgression,
} from "@/api/backend";
import { registerSchema } from "@/api/validation";

describe("traduction des formats du backend", () => {
  it("convertit les groupes sanguins dans les deux sens", () => {
    expect(toBackendGroup("AB-")).toBe("AB_NEGATIF");
    expect(fromBackendGroup("O_POSITIF")).toBe("O+");
    expect(fromBackendGroup("A+")).toBe("A+");
  });

  it("convertit l'urgence, le statut et le niveau", () => {
    expect(toBackendUrgence("URGENTE")).toBe("ELEVE");
    expect(fromBackendStatutDemande("EN_COURS")).toBe("ACTIVE");
    expect(fromBackendStatutDemande("EXPIREE")).toBe("EXPIREE");
    expect(fromBackendNiveau("ARGENT")).toBe("Argent");
  });

  it("transforme une demande du request-service en demande du frontend", () => {
    const d = fromBackendDemande({
      id: 7,
      centreId: 3,
      groupeSanguin: "B_NEGATIF",
      quantiteRequise: 4,
      niveauUrgence: "CRITIQUE",
      statut: "EN_ATTENTE",
      dateCreation: "2026-11-20T10:00:00",
      dateExpiration: null,
    });
    expect(d).toMatchObject({
      groupeSanguinDemande: "B-",
      quantiteNecessaire: 4,
      urgence: "CRITIQUE",
      statut: "ACTIVE",
    });
  });

  it("numérote les lignes de stock du center-service", () => {
    const s = fromBackendStock(
      {
        groupeSanguin: "O_NEGATIF",
        quantitePoches: 5,
        seuilAlerte: 10,
        enAlerte: true,
        dateMAJ: "x",
      },
      2,
      9,
    );
    expect(s).toMatchObject({ id: 3, centreId: 9, groupeSanguin: "O-" });
  });

  it("calcule la progression vers le niveau suivant (seuils du loyalty-service)", () => {
    const p = withProgression(
      { id: 0, donneurId: 0, pointsActuels: 350, niveau: "Argent", nombreDonsTotal: 5 },
      500,
    );
    expect(p).toMatchObject({ prochainNiveau: "Or", pointsProchainNiveau: 1000, progression: 0 });
  });

  it("applique les mêmes règles de mot de passe que l'auth-service", () => {
    const base = {
      nom: "Salma Bennani",
      email: "salma@exemple.ma",
      telephone: "+212 661 23 45 67",
      groupeSanguin: "A-",
      dateNaissance: "1998-03-21",
      poids: 58,
      latitude: 33.57,
      longitude: -7.58,
    };
    expect(registerSchema.safeParse({ ...base, password: "Idammen2026" }).success).toBe(false);
    expect(registerSchema.safeParse({ ...base, password: "Idammen2026!" }).success).toBe(true);
  });
});
