/**
 * Assainissement des valeurs injectées dans la balise <style> des graphiques [SCRUM-111].
 * Une couleur ne doit contenir que des caractères de couleur CSS (hex, rgb(), hsl(), nom, var()) :
 * ni accolade, ni point-virgule, ni guillemet, ni chevron, donc aucun moyen de sortir de la déclaration
 * ou de fermer la balise <style>.
 */
const COULEUR_SURE = /^[#a-zA-Z0-9(),.%\s/_-]+$/;
const IDENTIFIANT_SUR = /^[a-zA-Z0-9_-]+$/;

/** Renvoie la couleur telle quelle si elle est sûre, sinon null. */
export function couleurSure(valeur: string | undefined): string | null {
  if (!valeur) return null;
  const v = valeur.trim();
  return v.length <= 64 && COULEUR_SURE.test(v) && !/url\s*\(|expression\s*\(|@import/i.test(v)
    ? v
    : null;
}

/** Renvoie l'identifiant (clé de série, id de graphique) s'il est sûr, sinon null. */
export function identifiantSur(valeur: string): string | null {
  return IDENTIFIANT_SUR.test(valeur) ? valeur : null;
}
