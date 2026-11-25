import { ApiError, http, useMock, mockResult } from "./client";
import { loginSchema, registerSchema } from "./validation";
import { mockDb } from "./mock";
import type { Role } from "./models";

export function mockToken(role: Role, sub = "1") {
  return `${btoa(JSON.stringify({ alg: "none", typ: "JWT" }))}.${btoa(JSON.stringify({ sub, role, exp: Math.floor(Date.now() / 1000) + 3600 }))}.demo`;
}

/** Code accepté en mode mock (démo sans backend). */
export const MOCK_OTP = "123456";

/** Réponse du login : le mot de passe est bon, il reste à saisir le code reçu par e-mail. */
export type OtpChallenge = { defiId: string; email: string; expiresIn: number };

/** Profil donneur à enregistrer après la vérification du code (inscription). */
type DonorProfile = Omit<ReturnType<typeof registerSchema.parse>, "password">;

/** Vérification en cours, gardée le temps de passer de /login (ou /register) à /verify-otp. */
export type PendingOtp = OtpChallenge & { profile?: DonorProfile };

const PENDING_KEY = "bloodlink_otp";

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
  email === "centre@example.ma" || email.endsWith("@sante.gov.ma") ? "CENTRE" : "DONNEUR";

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
      : http<OtpChallenge>("/api/auth/login", "POST", data);
  },
  /** Étape 2 : POST /api/auth/verify-otp -> { token, ... }. */
  verifyOtp: async (defiId: string, code: string) => {
    if (useMock) {
      if (code !== MOCK_OTP) throw new ApiError(401, "Code incorrect");
      const role = defiId === "mock-CENTRE" ? "CENTRE" : "DONNEUR";
      return mockResult(() => ({ token: mockToken(role) }));
    }
    return http<{ token: string }>("/api/auth/verify-otp", "POST", { defiId, code });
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
  register: async (input: unknown): Promise<PendingOtp> => {
    const data = registerSchema.parse(input);
    const { password, ...profile } = data;
    if (useMock) {
      return mockResult(() => {
        Object.assign(mockDb.donor, profile);
        return { defiId: "mock-DONNEUR", email: data.email, expiresIn: 300 };
      });
    }
    await http("/api/auth/register", "POST", {
      nom: data.nom,
      email: data.email,
      password,
      role: "DONNEUR",
    });
    const challenge = await http<OtpChallenge>("/api/auth/login", "POST", {
      email: data.email,
      password,
    });
    return { ...challenge, profile };
  },
  /** Fin de l'inscription : crée le profil donneur avec le jeton obtenu après le code. */
  saveProfile: (profile: DonorProfile, token: string) =>
    useMock ? Promise.resolve() : http("/api/donors/me", "PUT", profile, { token }),
  demo: (role: Role) => mockResult(() => ({ token: mockToken(role) })),
};
