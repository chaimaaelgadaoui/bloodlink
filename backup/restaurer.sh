#!/bin/sh
# Restaure UNE base depuis une sauvegarde chiffree [SCRUM-266].
# Usage : restaurer.sh <chemin-du-blob> <base-cible> <utilisateur>
#   ex. : restaurer.sh 2026-12-30/auth_db-020001.dump.age restauration_auth auth
# Par securite, la restauration se fait dans une base DE TEST qui n'existe pas encore, jamais par-dessus
# une base en service (sauf RESTAURATION_SUR_BASE_EXISTANTE=oui, a ne faire qu'en cas de sinistre).
#
# Variables attendues (aucune n'est affichee) :
#   PGHOST, PGPORT, PGPASSWORD_ADMIN   serveur et mot de passe de l'administrateur PostgreSQL (role postgres)
#   SAS_LECTURE_URL                    URL du conteneur avec jeton SAS en LECTURE (cree pour l'occasion, courte duree)
#   AGE_CLE_PRIVEE_FICHIER             chemin du fichier de cle privee age (monte pour l'occasion)
set -eu
set -o pipefail

[ "$#" -eq 3 ] || { echo "usage : $0 <chemin-du-blob> <base-cible> <utilisateur>" >&2; exit 2; }
blob="$1"; cible="$2"; utilisateur="$3"
# Les noms sont inseres dans du SQL et dans une URL : on n'accepte que des caracteres surs
case "$cible$utilisateur" in *[!a-z0-9_]*) echo "ERREUR : base-cible et utilisateur : minuscules, chiffres et _ seulement" >&2; exit 2 ;; esac
case "$blob" in *[!A-Za-z0-9_./-]*|*..*|/*) echo "ERREUR : chemin du blob invalide" >&2; exit 2 ;; esac
: "${PGHOST:?PGHOST manquant}" "${PGPASSWORD_ADMIN:?PGPASSWORD_ADMIN manquant}" "${SAS_LECTURE_URL:?SAS_LECTURE_URL manquant}" "${AGE_CLE_PRIVEE_FICHIER:?AGE_CLE_PRIVEE_FICHIER manquant}"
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

case "$SAS_LECTURE_URL" in https://*\?*) ;; *) echo "ERREUR : SAS_LECTURE_URL doit etre une URL https avec jeton" >&2; exit 2 ;; esac
[ -r "$AGE_CLE_PRIVEE_FICHIER" ] || { echo "ERREUR : cle privee illisible" >&2; exit 2; }

existe="$(PGPASSWORD="$PGPASSWORD_ADMIN" psql --username postgres --dbname postgres --tuples-only --no-align \
  --command "SELECT 1 FROM pg_database WHERE datname = '$cible'")"
if [ -n "$existe" ] && [ "${RESTAURATION_SUR_BASE_EXISTANTE:-non}" != "oui" ]; then
  echo "REFUS : la base $cible existe deja (RESTAURATION_SUR_BASE_EXISTANTE=oui pour la remplacer)" >&2; exit 3
fi

url_base="${SAS_LECTURE_URL%%\?*}"; jeton="${SAS_LECTURE_URL#*\?}"
debut="$(date +%s)"

if [ -z "$existe" ]; then
  PGPASSWORD="$PGPASSWORD_ADMIN" psql --username postgres --dbname postgres --set ON_ERROR_STOP=1 \
    --command "CREATE DATABASE \"$cible\" OWNER \"$utilisateur\""
fi

# Telechargement -> dechiffrement -> restauration, sans fichier en clair sur disque
curl --proto '=https' --tlsv1.2 --silent --show-error --fail --retry 3 "${url_base}/${blob}?${jeton}" \
  | age --decrypt --identity "$AGE_CLE_PRIVEE_FICHIER" \
  | PGPASSWORD="$PGPASSWORD_ADMIN" pg_restore --username postgres --dbname "$cible" --no-owner --role "$utilisateur" --exit-on-error

echo "Restauration terminee en $(( $(date +%s) - debut )) s dans la base $cible."
echo "Comparer avec la source : SELECT relname, n_live_tup FROM pg_stat_user_tables ORDER BY relname;"
