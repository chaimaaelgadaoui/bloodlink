import { z } from "zod";
import { bloodGroups } from "./models";

const phone = z
  .string()
  .trim()
  .regex(/^(?:\+212[\s-]?|0)[67](?:[\s-]?\d){8}$/, "invalidPhone");

// Âge du donneur : 18 à 65 ans (valeurs de référence, à confirmer avec le professeur).
function isValidDonorBirthDate(v: string) {
  if (!v) return false;
  const d = new Date(v);
  if (Number.isNaN(d.getTime()) || d >= new Date()) return false;
  const age = (Date.now() - d.getTime()) / (365.25 * 24 * 3600 * 1000);
  return age >= 18 && age <= 65;
}

export const loginSchema = z.object({
  email: z.string().trim().pipe(z.email("invalidEmail").max(255, "invalidEmail")),
  password: z.string().min(8, "invalidPassword").max(128, "invalidPassword"),
});

export const profileSchema = z.object({
  nom: z.string().trim().min(2, "required").max(100, "invalid"),
  email: z.string().trim().pipe(z.email("invalidEmail").max(255)),
  telephone: phone,
  groupeSanguin: z.enum(bloodGroups, { message: "invalid" }),
  dateNaissance: z.string().refine(isValidDonorBirthDate, "invalid"),
  poids: z.coerce.number().min(50, "invalid").max(500, "invalid"),
  latitude: z.coerce.number().min(-90).max(90),
  longitude: z.coerce.number().min(-180).max(180),
});

export const registerSchema = profileSchema.extend({
  password: loginSchema.shape.password,
});

export const requestSchema = z.object({
  groupeSanguinDemande: z.enum(bloodGroups),
  quantiteNecessaire: z.coerce.number().int().min(1, "invalid").max(10000, "invalid"),
  urgence: z.enum(["NORMALE", "URGENTE", "CRITIQUE"]),
  dateExpiration: z.string().refine((v) => new Date(v).getTime() > Date.now(), "invalid"),
});

export const stockSchema = z.object({
  seuilAlerte: z.coerce.number().int().min(0).max(10000),
});

/** Création d'un compte centre par l'administrateur (mêmes règles que CreationCentreRequest). */
export const creationCentreSchema = z.object({
  nom: z.string().trim().min(1, "required").max(150, "tooLong"),
  email: z.string().trim().pipe(z.email("invalidEmail").max(254, "invalidEmail")),
  adresse: z.string().trim().min(1, "required").max(255, "tooLong"),
  ville: z.string().trim().min(1, "required").max(100, "tooLong"),
  latitude: z.coerce
    .number({ message: "required" })
    .min(-90, "invalidLatitude")
    .max(90, "invalidLatitude"),
  longitude: z.coerce
    .number({ message: "required" })
    .min(-180, "invalidLongitude")
    .max(180, "invalidLongitude"),
  telephone: z
    .string()
    .trim()
    .regex(/^[0-9+ ()-]{6,20}$/, "invalidCentrePhone")
    .or(z.literal("")),
});
/** Valeurs du formulaire : les champs numériques sont saisis en texte. */
export type CreationCentreValues = Record<
  "nom" | "email" | "adresse" | "ville" | "latitude" | "longitude" | "telephone",
  string
>;

/** Choix du mot de passe d'un centre via le lien d'activation (mêmes règles que le backend). */
export const activationSchema = z
  .object({
    password: z
      .string()
      .min(8, "passwordRules")
      .max(72, "passwordRules")
      .regex(/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9\s])(?!.*\s).*$/, "passwordRules"),
    confirm: z.string(),
  })
  .refine((v) => v.password === v.confirm, { path: ["confirm"], message: "passwordMismatch" });
