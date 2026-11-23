// Identité de l'utilisateur connecté côté backend, mise en cache le temps de la session.
// Le request-service attend des identifiants (centreId, donneurId) dans le corps ou l'URL.
import { http } from "./client";
import type { Centre, Donneur } from "./models";

let myCentrePromise: Promise<Centre> | null = null;
let myDonorPromise: Promise<Donneur> | null = null;
const centres = new Map<number, Promise<Centre | undefined>>();

if (typeof window !== "undefined") {
  // Connexion, déconnexion ou expiration : on oublie l'identité précédente.
  window.addEventListener("bloodlink-session", () => {
    myCentrePromise = null;
    myDonorPromise = null;
  });
}

/** Fiche du centre connecté (center-service). */
export function myCentre(): Promise<Centre> {
  myCentrePromise ??= http<Centre>("/api/centers/me").catch((e) => {
    myCentrePromise = null;
    throw e;
  });
  return myCentrePromise;
}

/** Profil du donneur connecté (donor-service). */
export function myDonor(): Promise<Donneur> {
  myDonorPromise ??= http<Donneur>("/api/donors/me").catch((e) => {
    myDonorPromise = null;
    throw e;
  });
  return myDonorPromise;
}

export function forgetMyDonor() {
  myDonorPromise = null;
}

/** Fiche d'un centre par son id, pour afficher son nom et sa position. Undefined si introuvable. */
export function centreById(id: number): Promise<Centre | undefined> {
  if (!centres.has(id)) {
    centres.set(
      id,
      http<Centre>(`/api/centers/${id}`).catch(() => undefined),
    );
  }
  return centres.get(id) as Promise<Centre | undefined>;
}
