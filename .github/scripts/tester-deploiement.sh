#!/usr/bin/env bash
# Test apres deploiement d'un environnement BloodLink [SCRUM-262 (N-10)].
# Usage : bash .github/scripts/tester-deploiement.sh <url>   (ex. http://staging.<IP>.nip.io)
# Controles, depuis Internet, comme un visiteur :
#   1. page d'accueil (frontend) : 200 ;
#   2. /api/public/reserves (route publique) : 200 ;
#   3. JWKS de l'auth-service : 200, cle RSA, alg RS256, kid present ;
#   4. route protegee sans jeton : 401 ;
#   5. faux jeton HS256 et jeton "alg none" : 401 (RS256 seulement, KK-2).
# Code 0 si les 6 controles passent, 1 sinon. N'envoie aucun vrai identifiant.
set -uo pipefail

URL="${1:?usage : tester-deploiement.sh <url>}"
URL="${URL%/}"
[[ "$URL" =~ ^https?://[A-Za-z0-9.-]+(:[0-9]+)?$ ]] || { echo "URL invalide : $URL"; exit 1; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
ECHECS=0

code_http() {
  local chemin="$1" jeton="${2:-}"
  local entetes=()
  [[ -z "$jeton" ]] || entetes=(-H "Authorization: Bearer ${jeton}")
  curl --proto '=http,https' -sS -o "$TMP/corps" -w '%{http_code}' --max-time 15 "${entetes[@]}" "${URL}${chemin}" 2>/dev/null || echo 000
}

attendre() {
  local nom="$1" attendu="$2" obtenu="$3"
  if [[ "$obtenu" == "$attendu" ]]; then
    echo "OK    ${nom} : ${obtenu}"
  else
    echo "ECHEC ${nom} : ${obtenu} (attendu ${attendu})"
    ECHECS=$((ECHECS + 1))
  fi
}

attendre "Accueil /" 200 "$(code_http /)"
attendre "Route publique /api/public/reserves" 200 "$(code_http /api/public/reserves)"

code="$(code_http /api/auth/.well-known/jwks.json)"
if [[ "$code" == 200 ]] && jq -e '.keys[0] | .kty == "RSA" and .alg == "RS256" and ((.kid // "") | length > 0)' "$TMP/corps" > /dev/null 2>&1; then
  echo "OK    JWKS : cle RSA, RS256, kid present"
else
  echo "ECHEC JWKS : code ${code} ou cle inattendue"
  ECHECS=$((ECHECS + 1))
fi

attendre "Route protegee sans jeton /api/requests" 401 "$(code_http /api/requests)"
# Jetons fabriques ici, sans aucune valeur secrete : en-tete et charge utile publics, signature bidon
FAUX_HS256="eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ4In0.abc"
FAUX_NONE="eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4In0."
attendre "Faux jeton HS256" 401 "$(code_http /api/requests "$FAUX_HS256")"
attendre "Jeton alg none" 401 "$(code_http /api/requests "$FAUX_NONE")"

if [[ "$ECHECS" -eq 0 ]]; then
  echo "Les 6 controles passent sur ${URL}"
  exit 0
fi
echo "${ECHECS} controle(s) en echec sur ${URL}"
exit 1
