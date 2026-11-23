import { ApiError } from "@/api/client";

/**
 * Message à afficher pour une erreur. Les erreurs du backend sous 500 (validation, doublon,
 * accès refusé) ont un message clair en français : on l'affiche, avec le détail des champs.
 */
export function errorMessage(e: unknown, t: (key: string) => string): string {
  const message = e instanceof Error ? e.message : "";
  if (message === "sessionExpired") return t("sessionExpired");
  if (e instanceof ApiError && e.status < 500 && e.message !== "error") {
    const details = Object.values(e.details);
    return details.length ? `${e.message} : ${details.join(" · ")}` : e.message;
  }
  return t("error");
}
