#!/usr/bin/env bash
# Installe l'agent Wazuh sur la VM K3s et l'inscrit aupres du manager [SCRUM-267 (N-16)].
# A lancer UNE fois, sur la VM BloodLink :
#   sudo bash deploy/wazuh/installer-agent.sh <ip_privee_wazuh> <version_du_manager>
# Le mot de passe d'inscription est demande sans etre affiche (il se lit sur la VM Wazuh :
# sudo cat /var/ossec/etc/authd.pass). La liaison agent -> manager passe par le reseau prive Azure.
set -euo pipefail

MANAGER="${1:?usage : installer-agent.sh <ip_privee_wazuh> <version, ex. 4.14.12>}"
VERSION="${2:?version du manager manquante (affichee par installer-manager.sh)}"
CLE_EMPREINTE="0DCFCA5547B19D2A6099506096B3EE5F29111145"   # cle de signature officielle Wazuh
NOM_AGENT="$(hostname)"

[[ "$(id -u)" -eq 0 ]] || { echo "A lancer avec sudo"; exit 1; }
[[ "$MANAGER" =~ ^10\.10\.2\.[0-9]{1,3}$ ]] || { echo "Adresse privee du sous-reseau Wazuh attendue (10.10.2.x) : $MANAGER"; exit 1; }
[[ "$VERSION" =~ ^4\.14\.[0-9]+$ ]] || { echo "Version 4.14.x attendue : $VERSION"; exit 1; }
if [[ -d /var/ossec ]]; then echo "Un agent semble deja installe (/var/ossec existe) : rien n'a ete fait"; exit 1; fi

for PORT in 1514 1515; do
  timeout 5 bash -c "</dev/tcp/$MANAGER/$PORT" 2>/dev/null || { echo "Manager injoignable sur $MANAGER:$PORT (VM Wazuh allumee ?)"; exit 1; }
done

read -r -s -p "Mot de passe d'inscription (rien ne s'affiche) : " MOT_DE_PASSE; echo
[[ -n "$MOT_DE_PASSE" ]] || { echo "Mot de passe vide"; exit 1; }

echo "== Limites inotify (surveillance en temps reel)"
# K3s et ses pods utilisent deja les 128 instances inotify par defaut : sans cette hausse, le temps reel
# de Wazuh echoue (« Too many open files », 31/12) et les alertes d'integrite n'arrivent qu'a l'analyse suivante.
printf 'fs.inotify.max_user_instances = 512\nfs.inotify.max_user_watches = 524288\n' > /etc/sysctl.d/90-bloodlink-inotify.conf
sysctl --quiet --load /etc/sysctl.d/90-bloodlink-inotify.conf

echo "== Cle de signature Wazuh"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
curl --proto '=https' --tlsv1.2 -fsS https://packages.wazuh.com/key/GPG-KEY-WAZUH -o "$TMP/cle"
gpg --no-default-keyring --keyring "$TMP/trousseau.gpg" --import "$TMP/cle" 2>/dev/null
EMPREINTES="$(gpg --no-default-keyring --keyring "$TMP/trousseau.gpg" --with-colons --fingerprint)"
if ! grep -q "^fpr:::::::::${CLE_EMPREINTE}:" <<< "$EMPREINTES"; then
  echo "ECHEC : empreinte de la cle Wazuh inattendue. Recue :"; grep "^fpr" <<< "$EMPREINTES" | cut -d: -f10
  echo "Comparer avec la documentation officielle Wazuh avant de changer CLE_EMPREINTE."; exit 1
fi
install -m 644 "$TMP/trousseau.gpg" /usr/share/keyrings/wazuh.gpg
echo "deb [signed-by=/usr/share/keyrings/wazuh.gpg] https://packages.wazuh.com/4.x/apt/ stable main" > /etc/apt/sources.list.d/wazuh.list

echo "== Installation de l'agent $VERSION"
apt-get update -qq
WAZUH_MANAGER="$MANAGER" WAZUH_REGISTRATION_PASSWORD="$MOT_DE_PASSE" WAZUH_AGENT_NAME="$NOM_AGENT" \
  apt-get install -y -qq "wazuh-agent=${VERSION}-1" > /dev/null
unset MOT_DE_PASSE
apt-mark hold wazuh-agent > /dev/null
# Depot desactive apres l'installation : aucune mise a jour sans decision (comme le manager)
sed -i 's/^deb /# deb /' /etc/apt/sources.list.d/wazuh.list

# Journaux SSH : l'agent 4.14 lit journald par defaut (sshd y ecrit aussi), sinon /var/log/auth.log
grep -qE "<location>(journald|/var/log/auth.log)</location>" /var/ossec/etc/ossec.conf \
  || { echo "ATTENTION : ni journald ni /var/log/auth.log ne sont lus par l'agent (journaux SSH)"; }

systemctl daemon-reload
systemctl enable --now wazuh-agent > /dev/null 2>&1
# L'inscription puis la connexion prennent jusqu'a une minute
ETAT=""
for _ in $(seq 1 12); do
  sleep 5
  ETAT="$(grep -E "^status=" /var/ossec/var/run/wazuh-agentd.state 2>/dev/null | cut -d"'" -f2 || true)"
  [[ "$ETAT" == "connected" ]] && break
done
echo "Agent $NOM_AGENT : etat = ${ETAT:-inconnu} (attendu : connected)"
[[ "$ETAT" == "connected" ]] || { echo "Voir : sudo tail -30 /var/ossec/logs/ossec.log"; exit 1; }
echo "Termine : l'agent doit apparaitre 'Active' dans le tableau de bord (Agents)."
