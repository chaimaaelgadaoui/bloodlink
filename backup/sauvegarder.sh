#!/bin/sh
# Sauvegarde chiffree des bases PostgreSQL vers le stockage Blob Azure [SCRUM-266].
# Pour chaque base : pg_dump -> chiffrement age -> fichier .age -> envoi. Le dump en clair n'est JAMAIS ecrit
# sur disque (tube direct vers age). Un seul echec fait echouer tout le Job (le Job est alors visible en erreur).
#
# Variables attendues (aucune n'est affichee) :
#   PGHOST, PGPORT                    serveur PostgreSQL
#   BASES                             "base:utilisateur base:utilisateur ..." (ex. : "auth_db:auth donor_db:donor")
#   DB_PASSWORD_<UTILISATEUR>         mot de passe de chaque utilisateur (ex. : DB_PASSWORD_AUTH)
#   AGE_CLE_PUBLIQUE                  cle publique age (age1...) : la cle privee n'est JAMAIS sur le cluster
#   SAS_CONTENEUR_URL                 URL du conteneur avec jeton SAS en ecriture seule (https://...?sv=...)
set -eu
set -o pipefail

: "${PGHOST:?PGHOST manquant}" "${BASES:?BASES manquant}" "${AGE_CLE_PUBLIQUE:?AGE_CLE_PUBLIQUE manquant}" "${SAS_CONTENEUR_URL:?SAS_CONTENEUR_URL manquant}"
PGPORT="${PGPORT:-5432}"
export PGHOST PGPORT
# Le pare-feu des pods (NetworkPolicy) n'autorise un pod neuf qu'apres quelques secondes : le tout premier
# essai de connexion est refuse. On attend donc que PostgreSQL reponde (60 s au plus) avant de commencer [SCRUM-266].
attente=0
until pg_isready --host "$PGHOST" --port "$PGPORT" --timeout 2 >/dev/null 2>&1; do
  attente=$((attente + 2))
  if [ "$attente" -ge 60 ]; then echo "ERREUR : PostgreSQL ne repond pas sur $PGHOST:$PGPORT apres 60 s" >&2; exit 3; fi
  sleep 2
done

case "$SAS_CONTENEUR_URL" in https://*\?*) ;; *) echo "ERREUR : SAS_CONTENEUR_URL doit etre une URL https avec jeton" >&2; exit 2 ;; esac
url_base="${SAS_CONTENEUR_URL%%\?*}"
jeton="${SAS_CONTENEUR_URL#*\?}"

jour="$(date -u +%Y-%m-%d)"
heure="$(date -u +%H%M%S)"
sortie="/tmp/sauvegarde"
mkdir -p "$sortie"
echec=0

for paire in $BASES; do
  base="${paire%%:*}"
  utilisateur="${paire#*:}"
  nom_var="DB_PASSWORD_$(printf '%s' "$utilisateur" | tr 'a-z' 'A-Z')"
  mdp="$(printenv "$nom_var" || true)"
  if [ -z "$mdp" ]; then echo "ECHEC $base : mot de passe $nom_var absent" >&2; echec=1; continue; fi

  fichier="$sortie/${base}-${heure}.dump.age"
  debut="$(date +%s)"
  if ! PGPASSWORD="$mdp" pg_dump --format=custom --no-owner --no-privileges --dbname "$base" --username "$utilisateur" \
        | age --recipient "$AGE_CLE_PUBLIQUE" --output "$fichier"; then
    echo "ECHEC $base : dump ou chiffrement impossible" >&2; echec=1; rm -f "$fichier"; continue
  fi
  taille="$(wc -c < "$fichier")"

  # Envoi : --fail fait echouer curl sur un code HTTP >= 400 ; l'URL (avec le jeton) n'est jamais affichee
  if ! curl --proto '=https' --tlsv1.2 --silent --show-error --fail --retry 3 --retry-delay 5 \
        --request PUT --header "x-ms-blob-type: BlockBlob" --header "x-ms-version: 2022-11-02" \
        --upload-file "$fichier" "${url_base}/${jour}/${base}-${heure}.dump.age?${jeton}" >/dev/null; then
    echo "ECHEC $base : envoi impossible" >&2; echec=1; rm -f "$fichier"; continue
  fi
  rm -f "$fichier"
  echo "OK $base : ${taille} octets chiffres, envoyes en $(( $(date +%s) - debut )) s (${jour}/${base}-${heure}.dump.age)"
done

if [ "$echec" -ne 0 ]; then echo "Sauvegarde INCOMPLETE" >&2; exit 1; fi
echo "Sauvegarde complete : ${jour} ${heure} UTC"
