#!/usr/bin/env bash
# Installe le manager Wazuh (indexeur, serveur et tableau de bord) sur la VM Wazuh [SCRUM-267 (N-16)].
# A lancer UNE fois, sur la VM Wazuh (rebond SSH par la VM BloodLink), depuis un clone du depot :
#   sudo bash deploy/wazuh/installer-manager.sh
# Securite :
#   - branche 4.14 epinglee ; paquets signes (depot Wazuh) puis bloques (apt-mark hold) : aucune mise a jour surprise ;
#   - les mots de passe generes ne sont JAMAIS affiches : journal complet dans /root/wazuh-install.log (lisible par root seul) ;
#   - inscription des agents protegee par un mot de passe (authd.pass, genere ici, jamais affiche) ;
#   - regles locales (deploy/wazuh/local_rules.xml, SCRUM-270) verifiees par wazuh-analysisd -t avant le redemarrage ;
#   - aucun port ouvert sur Internet : le pare-feu Azure du sous-reseau Wazuh refuse toute entree depuis Internet.
set -euo pipefail

BRANCHE="4.14"   # branche 4.x maintenue ; Wazuh 5.0 (15/12/2026) change le format des regles : ecarte pour ce sprint
DOSSIER="$(cd "$(dirname "$0")" && pwd)"
JOURNAL=/root/wazuh-install.log

[[ "$(id -u)" -eq 0 ]] || { echo "A lancer avec sudo"; exit 1; }
grep -q 'VERSION_ID="24.04"' /etc/os-release || { echo "Ubuntu 24.04 attendu"; exit 1; }
[[ -s "$DOSSIER/agent.conf" ]] || { echo "agent.conf introuvable a cote du script"; exit 1; }
[[ -s "$DOSSIER/local_rules.xml" ]] || { echo "local_rules.xml introuvable a cote du script"; exit 1; }
if [[ -d /var/ossec ]]; then echo "Wazuh semble deja installe (/var/ossec existe) : rien n'a ete fait"; exit 1; fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
cd "$TMP"

echo "== Telechargement de l'assistant Wazuh $BRANCHE"
curl --proto '=https' --tlsv1.2 -fsSO "https://packages.wazuh.com/${BRANCHE}/wazuh-install.sh"
echo "Empreinte de l'assistant (a noter dans le ticket) : $(sha256sum wazuh-install.sh | cut -d' ' -f1)"

echo "== Installation tout-en-un (15 a 25 min sur B2ms). Journal complet : $JOURNAL"
umask 077
if ! bash wazuh-install.sh -a > "$JOURNAL" 2>&1; then
  echo "ECHEC : voir sudo tail -50 $JOURNAL (ne pas copier de mot de passe dans le chat)"; exit 1
fi
# Lignes utiles seulement, sans identifiants
grep -E "INFO: (Starting Wazuh|Wazuh web interface port|Installation finished)" "$JOURNAL" || true
install -m 600 wazuh-install-files.tar /root/wazuh-install-files.tar

echo "== Blocage des versions"
apt-mark hold wazuh-manager wazuh-indexer wazuh-dashboard > /dev/null

echo "== Inscription des agents protegee par mot de passe"
openssl rand -hex 24 > /var/ossec/etc/authd.pass
chown root:wazuh /var/ossec/etc/authd.pass
chmod 640 /var/ossec/etc/authd.pass
if ! grep -q "<use_password>yes</use_password>" /var/ossec/etc/ossec.conf; then
  sed -i 's#<use_password>no</use_password>#<use_password>yes</use_password>#' /var/ossec/etc/ossec.conf
fi
grep -q "<use_password>yes</use_password>" /var/ossec/etc/ossec.conf || { echo "ECHEC : use_password non active"; exit 1; }

echo "== Configuration centralisee des agents (groupe default)"
install -o wazuh -g wazuh -m 660 "$DOSSIER/agent.conf" /var/ossec/etc/shared/default/agent.conf
/var/ossec/bin/verify-agent-conf -f /var/ossec/etc/shared/default/agent.conf

echo "== Regles de detection reliees au registre des risques (SCRUM-270)"
install -o wazuh -g wazuh -m 660 "$DOSSIER/local_rules.xml" /var/ossec/etc/rules/local_rules.xml
/var/ossec/bin/wazuh-analysisd -t || { echo "ECHEC : local_rules.xml refuse par wazuh-analysisd"; exit 1; }

systemctl restart wazuh-manager
sleep 5
systemctl is-active --quiet wazuh-manager wazuh-indexer wazuh-dashboard || { echo "ECHEC : un service Wazuh ne tourne pas"; exit 1; }

VERSION="$(dpkg-query -W -f='${Version}' wazuh-manager | cut -d- -f1)"
IP_PRIVEE="$(hostname -I | awk '{print $1}')"
cat <<FIN

Termine. Manager Wazuh $VERSION actif sur $IP_PRIVEE (reseau prive).
- Agent de la VM K3s : sudo bash deploy/wazuh/installer-agent.sh $IP_PRIVEE $VERSION
  (il demande le mot de passe d'inscription : sudo cat /var/ossec/etc/authd.pass sur CETTE VM).
- Mot de passe du compte admin du tableau de bord, a lire ici et a ne jamais coller dans un chat :
  sudo tar -O -xf /root/wazuh-install-files.tar wazuh-install-files/wazuh-passwords.txt | grep -A1 "'admin'"
FIN
