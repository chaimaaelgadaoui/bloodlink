import { ApiError, http, mockResult, useMock } from "./client";
import { MOCK_OTP } from "./authApi";

/** Double authentification par application (Google / Microsoft Authenticator, TOTP RFC 6238). */
export type TwoFactorStatus = { active: boolean; codesSecoursRestants: number };
export type TwoFactorSetup = { secret: string; lienOtpauth: string };

const mockState: TwoFactorStatus = { active: false, codesSecoursRestants: 0 };
const MOCK_SECRET = "JBSWY3DPEHPK3PXP";

function mockCheck(code: string) {
  if (code !== MOCK_OTP) throw new ApiError(400, "Code incorrect");
}

export const twoFactorApi = {
  /** POST /api/auth/2fa/setup-connexion : 1re connexion, QR code à partir du défi (pas encore de JWT). */
  setupFromLogin: (defiId: string) =>
    useMock
      ? mockResult<TwoFactorSetup>(() => ({
          secret: MOCK_SECRET,
          lienOtpauth: `otpauth://totp/BloodLink:demo?secret=${MOCK_SECRET}&issuer=BloodLink`,
        }))
      : http<TwoFactorSetup>("/api/auth/2fa/setup-connexion", "POST", { defiId }),
  /** GET /api/auth/2fa/statut */
  status: () =>
    useMock ? mockResult(() => ({ ...mockState })) : http<TwoFactorStatus>("/api/auth/2fa/statut"),
  /** POST /api/auth/2fa/setup : secret + lien otpauth:// (affiché en QR code). */
  setup: () =>
    useMock
      ? mockResult<TwoFactorSetup>(() => ({
          secret: MOCK_SECRET,
          lienOtpauth: `otpauth://totp/BloodLink:demo?secret=${MOCK_SECRET}&issuer=BloodLink`,
        }))
      : http<TwoFactorSetup>("/api/auth/2fa/setup", "POST"),
  /** POST /api/auth/2fa/activer : 1er code de l'appli -> 10 codes de secours (affichés une seule fois). */
  activate: async (code: string) => {
    if (useMock) {
      mockCheck(code);
      return mockResult(() => {
        Object.assign(mockState, { active: true, codesSecoursRestants: 10 });
        return { codesSecours: Array.from({ length: 10 }, (_, i) => `DEMO${i}-CODE${i}`) };
      });
    }
    return http<{ codesSecours: string[] }>("/api/auth/2fa/activer", "POST", { code });
  },
  /** POST /api/auth/2fa/desactiver : retour au code par e-mail. */
  deactivate: async (code: string) => {
    if (useMock) {
      mockCheck(code);
      return mockResult(() => {
        Object.assign(mockState, { active: false, codesSecoursRestants: 0 });
        return { message: "ok" };
      });
    }
    return http<Record<string, string>>("/api/auth/2fa/desactiver", "POST", { code });
  },
};
