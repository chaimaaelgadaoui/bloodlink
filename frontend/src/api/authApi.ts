import { ApiError, http, useMock, mockResult } from "./client";
import { loginSchema, registerSchema } from "./validation";
import { mockDb } from "./mock";
import type { Role } from "./models";

export function mockToken(role: Role, sub = "1") {
  return `${btoa(JSON.stringify({ alg: "none", typ: "JWT" }))}.${btoa(JSON.stringify({ sub, role, exp: Math.floor(Date.now() / 1000) + 3600 }))}.demo`;
}

/** Code accepté en mode mock (démo sans backend). */
export const MOCK_OTP = "123456";

/**
 * Réponse du login : le mot de passe est bon, il reste à saisir le code.
 * methode = EMAIL (code reçu par e-mail), TOTP (code de l'application) ou TOTP_SETUP (1re connexion :
 * l'application n'est pas encore configurée, le QR code est affiché avec le champ du code).
 */
export type OtpChallenge = {
  defiId: string;
  email: string | null;
  expiresIn: number;
  methode?: "EMAIL" | "TOTP" | "TOTP_SETUP";
};

/** Profil donneur à enregistrer après la vérification du code (inscription). */
type DonorProfile = Omit<ReturnType<typeof registerSchema.parse>, "password">;

/** Vérification en cours, gardée le temps de passer de /login (ou /register) à /verify-otp. */
export type PendingOtp = OtpChallenge & { profile?: DonorProfile };

const PENDING_KEY = "bloodlink_otp";

/** [SCRUM-249] Profil saisi a l'inscription, garde jusqu'a la 1re connexion (apres activation de l'e-mail). */
const PROFIL_KEY = "bloodlink_profil_inscription";
type PendingRegistration = { email: string; profile?: DonorProfile; depuisConnexion?: boolean };

export function savePendingProfile(email: string, profile: DonorProfile) {
  sessionStorage.setItem(PROFIL_KEY, JSON.stringify({ email, profile }));
}

export function readPendingRegistration(): PendingRegistration | null {
  try {
    return JSON.parse(sessionStorage.getItem(PROFIL_KEY) ?? "null") as PendingRegistration | null;
  } catch {
    return null;
  }
}

/** [SCRUM-249] Connexion refusee (compte pas encore active) : on garde l'e-mail pour revenir a /verify-email. */
export function markPendingActivation(email: string) {
  const existant = readPendingRegistration();
  const profile =
    existant && existant.email.toLowerCase() === email.toLowerCase() ? existant.profile : undefined;
  const p: PendingRegistration = profile
    ? { email, profile, depuisConnexion: true }
    : { email, depuisConnexion: true };
  sessionStorage.setItem(PROFIL_KEY, JSON.stringify(p));
}

function readPendingProfile(email: string): DonorProfile | undefined {
  const p = readPendingRegistration();
  return p && p.email.toLowerCase() === email.toLowerCase() ? p.profile : undefined;
}

export function clearPendingProfile() {
  sessionStorage.removeItem(PROFIL_KEY);
}

export function savePendingOtp(pending: PendingOtp) {
  sessionStorage.setItem(PENDING_KEY, JSON.stringify(pending));
}

export function readPendingOtp(): PendingOtp | null {
  try {
    return JSON.parse(sessionStorage.getItem(PENDING_KEY) ?? "null") as PendingOtp | null;
  } catch {
    return null;
  }
}

export function clearPendingOtp() {
  sessionStorage.removeItem(PENDING_KEY);
}

// Mock only: staff addresses open the center portal; the real role comes from the backend.
const mockRole = (email: string): Role =>
  email === "admin@example.ma"
    ? "ADMIN"
    : email === "centre@example.ma" || email.endsWith("@sante.gov.ma")
      ? "CENTRE"
      : "DONNEUR";

export const authApi = {
  /** Étape 1 : POST /api/auth/login -> { otpRequis, defiId, email, expiresIn }. Le code part par e-mail. */
  login: async (input: unknown) => {
    const data = loginSchema.parse(input);
    return useMock
      ? mockResult<OtpChallenge>(() => ({
          defiId: `mock-${mockRole(data.email)}`,
          email: data.email,
          expiresIn: 300,
        }))
      : http<OtpChallenge>("/api/auth/login", "POST", data).then((ch): PendingOtp => {
          // [SCRUM-249] Profil saisi a l'inscription : rattache a la 1re connexion pour etre enregistre apres le code.
          const profile = readPendingProfile(data.email);
          return profile ? { ...ch, profile } : ch;
        });
  },
  /** Étape 2 : POST /api/auth/verify-otp -> { token, ... }. */
  verifyOtp: async (defiId: string, code: string) => {
    if (useMock) {
      if (code !== MOCK_OTP) throw new ApiError(401, "Code incorrect");
      const role: Role =
        defiId === "mock-ADMIN" ? "ADMIN" : defiId === "mock-CENTRE" ? "CENTRE" : "DONNEUR";
      return mockResult(() => ({
        token: mockToken(role),
        codesSecours: undefined as string[] | undefined,
      }));
    }
    return http<{ token: string; codesSecours?: string[] }>("/api/auth/verify-otp", "POST", {
      defiId,
      code,
    });
  },
  /** Nouveau code pour la même vérification (au plus toutes les 30 secondes). */
  resendOtp: async (defiId: string) =>
    useMock
      ? mockResult(() => ({ defiId, expiresIn: 300 }))
      : http<{ defiId: string; expiresIn: number }>("/api/auth/resend-otp", "POST", { defiId }),
  /**
   * Inscription d'un donneur :
   * 1. auth-service crée le compte (rôle DONNEUR) ;
   * 2. connexion : un code OTP est envoyé par e-mail ;
   * 3. après le code, saveProfile crée le profil (PUT /api/donors/me).
   */
  register: async (input: unknown): Promise<{ email: string }> => {
    const data = registerSchema.parse(input);
    const { password, ...profile } = data;
    if (useMock) {
      return mockResult(() => {
        Object.assign(mockDb.donor, profile);
        savePendingProfile(data.email, profile);
        return { email: data.email };
      });
    }
    await http("/api/auth/register", "POST", {
      nom: data.nom,
      email: data.email,
      password,
      role: "DONNEUR",
    });
    // [SCRUM-249] Le compte doit d'abord etre active avec le code recu par e-mail (SCRUM-60) :
    // le profil est garde et sera enregistre apres la premiere connexion.
    savePendingProfile(data.email, profile);
    return { email: data.email };
  },
  /** [SCRUM-251] POST /api/auth/activer-compte : le centre choisit son mot de passe avec le lien reçu. */
  activerCompte: async (token: string, password: string) => {
    if (useMock) {
      if (token === "expire")
        throw new ApiError(
          400,
          "Lien d'activation expiré : demandez un nouveau lien à l'administrateur",
        );
      return mockResult(() => ({ message: "ok" }));
    }
    return http<{ message: string }>("/api/auth/activer-compte", "POST", { token, password });
  },
  /** [SCRUM-249] POST /api/auth/verify-email : active le compte avec le code a 6 chiffres. */
  verifyEmail: async (email: string, code: string) => {
    if (useMock) {
      if (code !== MOCK_OTP) throw new ApiError(400, "Code incorrect");
      return mockResult(() => ({ message: "ok" }));
    }
    return http<Record<string, string>>("/api/auth/verify-email", "POST", { email, code });
  },
  /** [SCRUM-249] POST /api/auth/resend-verification : nouveau code d'activation. */
  resendVerification: async (email: string) =>
    useMock
      ? mockResult(() => ({ message: "ok" }))
      : http<Record<string, string>>("/api/auth/resend-verification", "POST", { email }),
  /** Fin de l'inscription : crée le profil donneur avec le jeton obtenu après le code. */
  saveProfile: (profile: DonorProfile, token: string) =>
    (useMock ? Promise.resolve() : http("/api/donors/me", "PUT", profile, { token })).then(() =>
      clearPendingProfile(),
    ),
  demo: (role: Role) => mockResult(() => ({ token: mockToken(role) })),
};
