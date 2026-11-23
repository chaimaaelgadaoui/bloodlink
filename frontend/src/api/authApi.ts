import { http, useMock, mockResult } from "./client";
import { loginSchema, registerSchema } from "./validation";
import { mockDb } from "./mock";
import type { Role } from "./models";

export function mockToken(role: Role, sub = "1") {
  return `${btoa(JSON.stringify({ alg: "none", typ: "JWT" }))}.${btoa(JSON.stringify({ sub, role, exp: Math.floor(Date.now() / 1000) + 3600 }))}.demo`;
}

export const authApi = {
  /** auth-service : POST /api/auth/login -> { token, type, userId, email, role, expiresIn }. */
  login: async (input: unknown) => {
    const data = loginSchema.parse(input);
    return useMock
      ? mockResult(() => ({
          token: mockToken(
            // Mock only: staff addresses open the center portal; the real role comes from the backend.
            data.email === "centre@example.ma" || data.email.endsWith("@sante.gov.ma")
              ? "CENTRE"
              : "DONNEUR",
          ),
        }))
      : http<{ token: string }>("/api/auth/login", "POST", data);
  },
  /**
   * Inscription d'un donneur, en trois appels comme le prévoit le backend :
   * 1. auth-service crée le compte (rôle DONNEUR) ;
   * 2. connexion pour obtenir le jeton ;
   * 3. donor-service crée le profil (PUT /api/donors/me) avec ce jeton.
   */
  register: async (input: unknown) => {
    const data = registerSchema.parse(input);
    const { password, ...profile } = data;
    if (useMock) {
      return mockResult(() => {
        Object.assign(mockDb.donor, profile);
        return { token: mockToken("DONNEUR") };
      });
    }
    await http("/api/auth/register", "POST", {
      nom: data.nom,
      email: data.email,
      password,
      role: "DONNEUR",
    });
    const { token } = await http<{ token: string }>("/api/auth/login", "POST", {
      email: data.email,
      password,
    });
    await http("/api/donors/me", "PUT", profile, { token });
    return { token };
  },
  demo: (role: Role) => mockResult(() => ({ token: mockToken(role) })),
};
