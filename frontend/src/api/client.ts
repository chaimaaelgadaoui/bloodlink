import { clearSession, isTokenExpired, readToken } from "./session";

export const useMock = import.meta.env["VITE_USE_MOCK"] !== "false";
const baseUrl = import.meta.env["VITE_API_URL"] || "http://localhost:8080";

/** Erreur renvoyée par le backend, au format { status, message, details } des GlobalExceptionHandler. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly details: Record<string, string> = {},
  ) {
    super(message);
  }
}

/**
 * Appel à la gateway. Ajoute le JWT, déconnecte sur 401 et transforme les erreurs en ApiError.
 * `token` sert à appeler l'API juste après la connexion, avant d'avoir enregistré le jeton.
 */
export async function http<T>(
  path: string,
  method = "GET",
  body?: unknown,
  options: { token?: string } = {},
): Promise<T> {
 * Envoie la requête à la gateway : ajoute le JWT, déconnecte sur 401 et transforme les erreurs en ApiError.
 * `token` sert à appeler l'API juste après la connexion, avant d'avoir enregistré le jeton.
 */
async function send(
  path: string,
  init: RequestInit,
  options: { token?: string } = {},
): Promise<Response> {
  const token = options.token ?? readToken();
  if (!options.token && token && isTokenExpired(token)) {
    clearSession();
    throw new Error("sessionExpired");
  }
  const response = await fetch(`${baseUrl}${path}`, {
    ...init,
    headers: {
      ...init.headers,
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
  });
  // Sur /api/auth, un 401 veut dire « identifiants incorrects », pas « session expirée ».
  if (response.status === 401 && !path.startsWith("/api/auth/")) {
    clearSession();
    throw new Error("sessionExpired");
  }
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as {
      message?: string;
      details?: Record<string, string>;
    } | null;
    throw new ApiError(response.status, payload?.message ?? "error", payload?.details ?? {});
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
  return response;
}

/** Appel JSON à la gateway. */
export async function http<T>(
  path: string,
  method = "GET",
  body?: unknown,
  options: { token?: string } = {},
): Promise<T> {
  const response = await send(
    path,
    {
      method,
      headers: { "Content-Type": "application/json" },
      ...(body === undefined ? {} : { body: JSON.stringify(body) }),
    },
    options,
  );
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/** Envoi d'un fichier (multipart/form-data) : le navigateur ajoute lui-même l'en-tête Content-Type. */
export async function httpUpload<T>(path: string, form: FormData): Promise<T> {
  const response = await send(path, { method: "POST", body: form });
  return (await response.json()) as T;
}

/** Téléchargement d'un fichier protégé par le JWT. */
export async function httpBlob(path: string): Promise<Blob> {
  const response = await send(path, { method: "GET" });
  return response.blob();
}

export async function mockResult<T>(fn: () => T): Promise<T> {
  await new Promise((r) => setTimeout(r, 220));
  return structuredClone(fn());
}
