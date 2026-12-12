#!/usr/bin/env bash
# Scans DAST OWASP ZAP de BloodLink [SCRUM-263].
# Utilisation (depuis la racine du depot) :
#   .zap/run-dast.sh baseline <nom> <url> [--exiger-https]
#   .zap/run-dast.sh api      <nom> <url-openapi>
#   .zap/run-dast.sh barriere            (echoue si une alerte HIGH est dans rapport-dast/*.json)
# Variables :
#   ZAP_IMAGE              image ZAP (defaut : ghcr.io/zaproxy/zaproxy:stable)
#   DAST_RESEAU_DOCKER     reseau Docker a rejoindre (defaut : host)
#   DAST_HOTES_AUTORISES   liste d'hotes autorises separes par des virgules
# Regle de securite : seuls les hotes de l'equipe (staging, demo) sont scannes, jamais un systeme tiers.
set -euo pipefail

ZAP_IMAGE="${ZAP_IMAGE:-ghcr.io/zaproxy/zaproxy:stable}"
RESEAU="${DAST_RESEAU_DOCKER:-host}"
HOTES_AUTORISES="${DAST_HOTES_AUTORISES:-}"
SORTIE="${DAST_SORTIE:-rapport-dast}"
REGLES=".zap/rules.tsv"

erreur() { echo "::error::$*" >&2; exit 1; }

hote_de() {
  # http(s)://hote[:port]/chemin -> hote
  printf '%s' "$1" | sed -E 's#^[a-zA-Z]+://([^/:?#]+).*#\1#'
}

verifier_cible() {
  local url="$1" hote autorise ok=0
  case "$url" in http://*|https://*) ;; *) erreur "URL invalide : $url" ;; esac
  hote=$(hote_de "$url")
  [ -n "$HOTES_AUTORISES" ] || erreur "DAST_HOTES_AUTORISES est vide : aucune cible autorisee"
  IFS=',' read -ra liste <<< "$HOTES_AUTORISES"
  for autorise in "${liste[@]}"; do
    [ "$hote" = "$(echo "$autorise" | xargs)" ] && ok=1
  done
  [ "$ok" -eq 1 ] || erreur "Hote '$hote' refuse : seuls les hotes de l'equipe sont scannes (DAST_HOTES_AUTORISES)"
}

lancer_zap() {
  # $1 = script ZAP ; le reste = arguments
  local script="$1"; shift
  mkdir -p "$SORTIE"
  cp "$REGLES" "$SORTIE/rules.tsv"
  chmod 777 "$SORTIE"
  chmod 644 "$SORTIE/rules.tsv"
  local code=0
  docker run --rm --network "$RESEAU" \
    -v "$PWD/$SORTIE:/zap/wrk:rw" \
    "$ZAP_IMAGE" "$script" "$@" -c rules.tsv || code=$?
  # Codes ZAP : 0 = rien, 1 = echec (regle FAIL), 2 = avertissements, 3 = erreur du scan.
  # Les avertissements ne bloquent pas ici : seule la barriere HIGH decide.
  if [ "$code" -ge 3 ]; then erreur "Le scan ZAP a echoue (code $code)"; fi
  return 0
}

mode="${1:-}"
case "$mode" in
  baseline)
    nom="${2:?nom}"; url="${3:?url}"
    verifier_cible "$url"
    if [ "${4:-}" = "--exiger-https" ]; then
      case "$url" in https://*) ;; *) erreur "La demo doit etre servie en HTTPS : $url" ;; esac
    fi
    lancer_zap zap-baseline.py -t "$url" -r "$nom.html" -J "$nom.json" -m 3
    ;;
  api)
    nom="${2:?nom}"; url="${3:?url openapi}"
    verifier_cible "$url"
    lancer_zap zap-api-scan.py -t "$url" -f openapi -r "$nom.html" -J "$nom.json"
    ;;
  barriere)
    shopt -s nullglob
    fichiers=("$SORTIE"/*.json)
    [ "${#fichiers[@]}" -gt 0 ] || erreur "Aucun rapport ZAP dans $SORTIE : le scan n'a rien produit"
    total=0
    {
      echo "## Analyse DAST OWASP ZAP"
      echo ""
      echo "| Rapport | HIGH | MEDIUM | LOW | INFO |"
      echo "|---|---|---|---|---|"
    } | tee "$SORTIE/resume.md"
    for f in "${fichiers[@]}"; do
      read -r h m l i < <(jq -r '[.site[]?.alerts[]?.riskcode] | "\(map(select(.=="3"))|length) \(map(select(.=="2"))|length) \(map(select(.=="1"))|length) \(map(select(.=="0"))|length)"' "$f")
      echo "| $(basename "$f" .json) | $h | $m | $l | $i |" | tee -a "$SORTIE/resume.md"
      total=$((total + h))
    done
    if [ "$total" -gt 0 ]; then
      erreur "$total alerte(s) HIGH : correction ou exception justifiee (.zap/rules.tsv) necessaire avant la promotion"
    fi
    echo "Aucune alerte HIGH."
    ;;
  *)
    echo "Usage : $0 baseline|api|barriere ..." >&2; exit 2 ;;
esac
