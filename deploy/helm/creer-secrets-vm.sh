#!/usr/bin/env bash
# Cree le Secret "bloodlink-secrets" du chart Helm sur la VM K3s [SCRUM-107].
# - Toutes les valeurs sont generees ICI, sur la VM, et ne sont jamais affichees.
# - Secrets propres a l'environnement : aucun n'est copie depuis un PC de developpement.
# - Le chart est ensuite installe SANS fichier de secrets (secrets: {}) : il utilise ce Secret.
# Usage (sur la VM) :  sudo bash deploy/helm/creer-secrets-vm.sh staging   (ou : demo)
set -euo pipefail

NS="${1:?usage : sudo bash creer-secrets-vm.sh staging|demo}"
KUBECTL="k3s kubectl"

if $KUBECTL -n "$NS" get secret bloodlink-secrets >/dev/null 2>&1; then
  echo "Le Secret bloodlink-secrets existe deja dans $NS : rien n'est modifie."
  echo "(Le remplacer changerait les mots de passe des bases et la cle des donnees chiffrees.)"
  exit 1
fi

$KUBECTL get namespace "$NS" >/dev/null 2>&1 || $KUBECTL create namespace "$NS"
$KUBECTL label namespace "$NS" --overwrite \
  pod-security.kubernetes.io/enforce=restricted \
  pod-security.kubernetes.io/warn=restricted \
  pod-security.kubernetes.io/audit=restricted >/dev/null

umask 077
TMP="$(mktemp -d)"
trap 'shred -u "$TMP"/* 2>/dev/null || true; rm -rf "$TMP"' EXIT

mdp()  { openssl rand -hex 24; }       # mot de passe aleatoire (48 caracteres)
cle()  { openssl rand -base64 32; }    # cle de 32 octets en Base64 (TOTP et donnees)

# Cles RS256 des jetons : privee PKCS#8, publique X.509, DER en Base64 sur une ligne
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out "$TMP/jwt.pem" 2>/dev/null
JWT_PRIVEE="$(openssl pkcs8 -topk8 -nocrypt -in "$TMP/jwt.pem" -outform DER | base64 -w0)"
JWT_PUBLIQUE="$(openssl pkey -in "$TMP/jwt.pem" -pubout -outform DER | base64 -w0)"

# Premier compte administrateur (cree au demarrage de l'auth-service)
read -r  -p "E-mail du compte administrateur : " ADMIN_EMAIL
read -rs -p "Mot de passe administrateur (12 caracteres minimum, non affiche) : " ADMIN_MDP; echo
[ "${#ADMIN_MDP}" -ge 12 ] || { echo "Mot de passe trop court"; exit 1; }

{
  echo "postgres-admin-password=$(mdp)"
  for base in auth donor request center loyalty notification; do echo "db-password-$base=$(mdp)"; done
  echo "redis-gateway-password=$(mdp)"
  echo "jwt-cle-privee=$JWT_PRIVEE"
  echo "jwt-cle-publique=$JWT_PUBLIQUE"
  echo "totp-cle-chiffrement=$(cle)"
  echo "donnees-cle-chiffrement=$(cle)"
  echo "notification-mail-password=$(mdp)"
  echo "admin-email=$ADMIN_EMAIL"
  echo "admin-mot-de-passe=$ADMIN_MDP"
} > "$TMP/secrets.env"

# Demo seulement : Gmail (saisi au clavier, jamais affiche)
if [ "$NS" = "demo" ]; then
  read -r  -p "Adresse Gmail d'envoi : " GMAIL
  read -rs -p "Mot de passe d'application Gmail (non affiche) : " GMAIL_MDP; echo
  { echo "gmail-adresse=$GMAIL"; echo "gmail-mot-de-passe-app=$GMAIL_MDP"; } >> "$TMP/secrets.env"
fi

$KUBECTL -n "$NS" create secret generic bloodlink-secrets --from-env-file="$TMP/secrets.env" >/dev/null
unset JWT_PRIVEE JWT_PUBLIQUE ADMIN_MDP GMAIL_MDP

echo "Secret bloodlink-secrets cree dans $NS. Cles (sans valeurs) :"
$KUBECTL -n "$NS" get secret bloodlink-secrets -o go-template='{{range $k, $v := .data}}  {{$k}}{{"\n"}}{{end}}'
