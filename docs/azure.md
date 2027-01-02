# Infrastructure Azure de BloodLink [SCRUM-258]

> Statut : le code Terraform a été **appliqué une fois sur Azure** (décembre 2026) : VM `Standard_E2s_v5`
> en **Sweden Central**, K3s actif, seuls les ports 80 et 443 ouverts depuis Internet.
> Le cycle `destroy` puis `apply` n'a pas encore été rejoué : voir la section 8.

## 1. Architecture

| Élément | Détail |
| --- | --- |
| Groupe de ressources | `rg-bloodlink-<env>` |
| Réseau | `10.10.0.0/16` ; sous-réseau applicatif `10.10.1.0/24` ; sous-réseau Wazuh `10.10.2.0/24` |
| Pare-feu applicatif | Entrée Internet : 80 et 443 seulement. SSH : uniquement depuis `ip_ssh`, si renseignée |
| Pare-feu Wazuh | Aucune entrée depuis Internet (règles Azure par défaut) |
| VM BloodLink | Ubuntu 24.04, `E2s v5` (2 vCPU / 16 Go, taille réellement obtenue), K3s avec chiffrement des Secrets |
| VM Wazuh | Ubuntu 24.04, `D2s_v5` (2 vCPU / 8 Go), créée seulement si `activer_wazuh = true`. `B2ms` prévue, mais refusée par Azure le 31/12 en Sweden Central (`SkuNotAvailable`) : `taille_vm_wazuh = "Standard_D2s_v5"` |
| Adresse publique | `<etiquette_dns>.<region>.cloudapp.azure.com` |

Hors périmètre de ce code : le déploiement de l'application (chart Helm, SCRUM-107), les
NetworkPolicy et HTTPS (SCRUM-261), l'installation de Wazuh (SCRUM-267).

## 2. Contrôles automatiques

Le workflow `.github/workflows/terraform.yml` lance à chaque PR : `terraform fmt -check`,
`terraform validate` et `trivy config` (échec sur HIGH et CRITICAL). Le `terraform plan` sur les PR
sera ajouté quand le compte Azure et l'état distant existeront.

Exception acceptée : `AZU-0047` sur la règle web, voir le registre dans
[gestion-vulnerabilites.md](gestion-vulnerabilites.md).

## 3. Avant le premier déploiement

- Terraform 1.14 ou plus, Azure CLI, une clé SSH (`ssh-keygen -t ed25519`).
- Compte Azure d'essai : 200 $ pendant 30 jours, 4 vCPU au maximum.
  **Ne jamais passer au paiement à l'utilisation** : la limite de dépenses arrête tout au lieu de facturer.
- Activer la double authentification sur le compte.

```bash
az login
export ARM_SUBSCRIPTION_ID=$(az account show --query id -o tsv)
# Verifier les tailles disponibles et le quota dans la region choisie
az vm list-skus --location <region> --resource-type virtualMachines -o table | grep -E "E2as_v5|B2ms"
az vm list-usage --location <region> -o table
```

Sous Git Bash (Windows), préfixer les commandes qui prennent un identifiant `/subscriptions/...`
par `export MSYS_NO_PATHCONV=1`, sinon Git Bash transforme le chemin et Azure répond « MissingSubscription ».

**Capacité des régions.** Avec le compte d'essai, la quota (4 vCPU) ne garantit pas la capacité :
en France Central, `E2as_v5`, `E2s_v5`, `E2s_v6`, `E2ads_v6`, `E2as_v6` et `E2s_v4` ont été refusées
(`SkuNotAvailable`), et West Europe renvoie `NotAvailableForSubscription`. **Sweden Central** a
accepté `E2s_v5`. Un refus ne coûte rien. Ne pas détruire une VM qui fonctionne pour la recréer :
la capacité n'est pas garantie au second essai.

## 4. État distant

L'état Terraform contient des données sensibles : il est stocké dans un compte de stockage Azure,
avec verrouillage, et n'est jamais commité. Ce compte doit exister **avant** `terraform init` :
c'est la seule ressource créée hors Terraform.

```bash
az group create -n rg-bloodlink-etat -l <region>
az storage account create -n <nom-unique> -g rg-bloodlink-etat -l <region> \
  --sku Standard_LRS --min-tls-version TLS1_2 --allow-blob-public-access false
az storage container create -n etat --account-name <nom-unique> --auth-mode login
# Donner a votre compte le droit de lire et ecrire l'etat
az role assignment create --role "Storage Blob Data Contributor" \
  --assignee <votre-identifiant> --scope $(az storage account show -n <nom-unique> --query id -o tsv)

cd infra/terraform
terraform init \
  -backend-config="resource_group_name=rg-bloodlink-etat" \
  -backend-config="storage_account_name=<nom-unique>" \
  -backend-config="container_name=etat" \
  -backend-config="key=bloodlink.tfstate" \
  -backend-config="use_azuread_auth=true"
```

## 5. Déployer

```bash
cp terraform.tfvars.example terraform.tfvars   # puis remplir (ignore par Git)
terraform plan -out=bloodlink.tfplan            # relire le plan
terraform apply bloodlink.tfplan                # toujours manuel
```

**Erreur « Provider produced inconsistent result after apply … Root object was present, but now
absent ».** Le fournisseur `azurerm` relit une ressource avant qu'Azure l'expose : la ressource
existe bien dans Azure mais manque dans l'état. Ne rien supprimer : la rattacher puis recommencer.

```bash
export MSYS_NO_PATHCONV=1
terraform import azurerm_network_interface.application \
  /subscriptions/$ARM_SUBSCRIPTION_ID/resourceGroups/rg-bloodlink-<env>/providers/Microsoft.Network/networkInterfaces/nic-bloodlink-<env>
terraform plan -out=bloodlink.tfplan   # vérifier : 0 to destroy
terraform apply bloodlink.tfplan
```

Constaté sur le réseau virtuel et la carte réseau ; même méthode pour toute autre ressource.

Vérifier K3s sans ouvrir SSH (commande de lecture passant par Azure) :

```bash
az vm run-command invoke -g rg-bloodlink-<env> -n vm-bloodlink-<env> \
  --command-id RunShellScript --scripts "k3s kubectl get nodes" --query "value[0].message" -o tsv
```

Accès SSH : renseigner `ip_ssh`, appliquer, intervenir, puis retirer la ligne et appliquer à nouveau.

```bash
ssh bloodlink@<etiquette_dns>.<region>.cloudapp.azure.com
# VM Wazuh : rebond par la VM BloodLink
ssh -J bloodlink@<etiquette_dns>.<region>.cloudapp.azure.com bloodlink@<ip_privee_wazuh>
```

## 6. Coûts

Estimation de l'étude de faisabilité (SCRUM-257), pour les 2 VM sur 30 jours :

| Usage | Coût estimé |
| --- | --- |
| Allumées 24 h/24 | environ 153 $ |
| Avec arrêt automatique le soir | environ 83 $ |

- Arrêt automatique chaque soir à `heure_arret` (20 h, heure du Maroc). Redémarrage manuel :
  `az vm start -g rg-bloodlink-<env> -n vm-bloodlink-<env>`. **À décaler le jour de la démo.**
- Budget Terraform : 200 $ par mois sur le groupe de ressources, alertes à 30, 60 et 90 %.
  Il est mensuel et ne bloque rien : la protection réelle est la limite de dépenses de l'essai.
- Revue des coûts chaque semaine.

## 7. Supprimer

```bash
terraform destroy
az group delete -n rg-bloodlink-etat   # en dernier : supprime aussi l'etat Terraform
```

Après la soutenance, vérifier dans le portail qu'il ne reste aucune ressource.

## 8. État réel du déploiement

| Élément | Valeur |
| --- | --- |
| Région / taille | Sweden Central / `Standard_E2s_v5` |
| Coût constaté | environ 0,12 à 0,13 $ par heure allumée, soit environ 50 $ sur 30 jours avec l'arrêt de 20 h |
| Vérifié | VM allumée, K3s actif (nœud `Ready`, Traefik en marche), mot de passe SSH désactivé |
| Ports depuis Internet | 80 et 443 autorisés ; 22, 6443, 5432, 9092 et 8080 injoignables |
| État Terraform | compte `rg-bloodlink-etat`, conteneur `etat`, clé `bloodlink.tfstate` |
| Reste à faire | test `destroy` puis `apply`, en fin de projet seulement (capacité non garantie) |

## 9. Wazuh : détection d'intrusion sur la VM (SCRUM-267)

But : repérer une attaque contre **l'hôte** (connexion SSH forcée, fichier système modifié, élévation de
privilèges, rootkit) que les outils de l'application (WAF, Falco, Prometheus) ne voient pas.

| Élément | Choix |
| --- | --- |
| Version | Wazuh **4.14.12** (branche 4.x maintenue), paquets signés puis bloqués (`apt-mark hold`). Wazuh 5.0 (15/12/2026) change le format des règles : écarté pour ce sprint. Empreinte SHA-256 de l'assistant téléchargé le 31/12 : `4534ec91c5ec008ea3a3084f263509c747b1212a7e4d516a6b8d55d2cddf59fc` |
| Manager | Tout-en-un (indexeur, serveur, tableau de bord) sur `vm-wazuh-<env>` (`D2s_v5`, 2 vCPU / 8 Go) : installé en 15 min |
| Agent | Sur la VM K3s, relié au manager par le **réseau privé** (`10.10.2.x`, ports 1514 et 1515) |
| Inscription | Protégée par mot de passe (`authd.pass`, généré sur le manager, jamais affiché ni commité) |
| Configuration des agents | Centralisée et versionnée : `deploy/wazuh/agent.conf` (groupe `default`) |
| Règles locales | `deploy/wazuh/local_rules.xml` (SCRUM-270, une règle par risque du registre), copiées par `installer-manager.sh` et vérifiées par `wazuh-analysisd -t` |
| Surveillé | Journaux SSH et système (journald, lu par défaut par l'agent 4.14) ; intégrité de `/etc` (temps réel : `/etc/ssh`, comptes, `sudoers`, `/etc/rancher/k3s`) et des binaires ; rootkits (toutes les 12 h) |
| Accès au tableau de bord | **Tunnel SSH uniquement** : aucun port Wazuh ouvert sur Internet |

### 9.1 Mise en service (une fois, avec Sara)

1. Sara : `activer_wazuh = true` dans `terraform.tfvars`, `plan`, `apply` (sortie `ip_privee_wazuh`),
   et la règle SSH temporaire pour une seule IP.
2. Sur la VM Wazuh (rebond par la VM BloodLink), depuis un clone du dépôt :
   ```bash
   ssh -J bloodlink@<etiquette_dns>.<region>.cloudapp.azure.com bloodlink@<ip_privee_wazuh>
   sudo bash deploy/wazuh/installer-manager.sh
   ```
   Le script affiche la version installée et la commande de l'agent. Il n'affiche aucun mot de passe.
   Avant : `sudo reboot` si la VM affiche « System restart required » (mises à jour du 1er démarrage),
   `cloud-init status --wait`, puis `tmux new -s wazuh` (l'installation continue si SSH coupe).
   Accès d'un autre membre : sa clé **publique** ajoutée à la fin de `~/.ssh/authorized_keys` de `bloodlink`.
3. Sur la VM BloodLink : `sudo bash deploy/wazuh/installer-agent.sh <ip_privee_wazuh> <version>`.
   Il vérifie l'empreinte de la clé de signature Wazuh, demande le mot de passe d'inscription sans
   l'afficher, puis attend l'état `connected` (jusqu'à 1 min). Il relève aussi les limites inotify
   (`/etc/sysctl.d/90-bloodlink-inotify.conf`) : avec K3s, les 128 instances par défaut sont déjà prises
   (« Too many open files ») et le temps réel de Wazuh ne marcherait pas.
4. Tableau de bord, depuis le PC (la règle SSH temporaire doit être active) :
   ```bash
   ssh -N -L 8443:<ip_privee_wazuh>:443 bloodlink@<etiquette_dns>.<region>.cloudapp.azure.com
   ```
   puis `https://localhost:8443` (certificat auto-signé de Wazuh). Compte `admin` : mot de passe lu sur
   la VM Wazuh (commande affichée à la fin de l'installation), **jamais** collé dans un chat ni commité.
5. Capture : *Agents* → l'agent de la VM K3s en **Active** (critère d'acceptation).

### 9.2 Preuves

Réalisées le 31/12 sur Azure (tableau de bord par tunnel SSH, captures dans le ticket SCRUM-267) :

| Scénario | Action de test | Alerte obtenue |
| --- | --- | --- |
| Agent actif | Installation de l'agent | Agent `001 vm-bloodlink-staging` (10.10.1.4, groupe `default`, v4.14.12) : **Active** |
| Tentatives SSH répétées | Depuis l'IP autorisée, 10 connexions avec l'utilisateur inexistant `pirate-test` | 20 alertes **5710** (utilisateur inexistant), puis 2 alertes **100100** « SE-7 : force brute SSH », niveau 12 (12:41:03 et 12:41:07) |
| Fichier surveillé ajouté puis supprimé | Sur la VM K3s : `sudo touch /etc/ssh/sshd_config.d/99-test-wazuh.conf`, 15 s, puis `sudo rm` (fichier vide : SSH inchangé) | 2 alertes **100102** « SE-7 : configuration SSH modifiée », niveau 12, à 15 s d'écart (12:28:46 et 12:29:01) : temps réel |

À rejouer pendant l'exercice commun (SCRUM-271), avec en plus l'élévation de privilèges : `sudo` avec un
mauvais mot de passe (règles du groupe `sudo`, par exemple 5401).

Aucune réponse active (blocage automatique d'IP) : elle pourrait couper l'accès SSH de l'équipe.

### 9.3 Coûts et arrêt

- `D2s_v5` : environ 0,10 $ par heure allumée en Europe (les 2 VM : environ 0,22 $/h), soit environ 30 $ sur 30 jours avec l'arrêt de
  20 h (déjà compté dans les 83 $ de la section 6). L'arrêt automatique de 20 h s'applique aussi à cette VM.
- **VM Wazuh désallouée en dehors des séances** : `az vm deallocate -g rg-bloodlink-<env> -n vm-wazuh-<env>`.
  Redémarrage : `az vm start …`. Les alertes sont conservées sur son disque.
- Quand la VM Wazuh est arrêtée, l'agent garde les événements en file d'attente puis se reconnecte seul.

## Plan automatique sur les PR (OIDC) [SCRUM-258, critère 7]

Le workflow `.github/workflows/terraform-plan.yml` lance `terraform plan` sur chaque PR qui modifie `infra/`. Il se connecte à Azure par **OIDC** : aucun mot de passe ni secret n'est stocké dans GitHub. Le plan est en **lecture seule** (`-lock=false`, jamais d'`apply`), et le journal, public, n'affiche que l'action et l'adresse de chaque ressource.

**Mise en place (une fois, par l'administratrice, avec `az` connecté) :**

```bash
# 1. Application Entra ID et identité fédérée limitée aux pull requests de CE dépôt
APP_ID=$(az ad app create --display-name bloodlink-github-plan --query appId -o tsv)
az ad sp create --id "$APP_ID"
az ad app federated-credential create --id "$APP_ID" --parameters '{
  "name": "pull-request",
  "issuer": "https://token.actions.githubusercontent.com",
  "subject": "repo:chaimaaelgadaoui/bloodlink:pull_request",
  "audiences": ["api://AzureADTokenExchange"] }'

# 2. Droits en LECTURE seulement : le groupe de ressources (Reader, PAS l'abonnement) et l'état Terraform (Storage Blob Data Reader)
SUB=$(az account show --query id -o tsv)
az role assignment create --assignee "$APP_ID" --role Reader --scope "/subscriptions/$SUB/resourceGroups/rg-bloodlink-staging"
az role assignment create --assignee "$APP_ID" --role "Storage Blob Data Reader" \
  --scope "$(az storage account show -n stbloodlinketat3273 -g rg-bloodlink-etat --query id -o tsv)"
```

Puis, dans GitHub (Settings, Secrets and variables, Actions, onglet **Variables**, pas Secrets) : `AZURE_CLIENT_ID` (= `$APP_ID`), `AZURE_TENANT_ID`, `AZURE_SUBSCRIPTION_ID`, et `TF_VARS` (le contenu de `terraform.tfvars` : région, taille, étiquette DNS, balises, clé SSH **publique** ; rien de secret).

Limites connues : le rôle Reader ne permet ni d'enregistrer des fournisseurs ni de lister les clés de stockage ; le workflow lit donc le stockage avec l'identité OIDC (`ARM_STORAGE_USE_AZUREAD`). Si le premier plan échoue sur un droit manquant, le message le dit ; ajouter alors le droit minimal, jamais un rôle d'écriture.

Risque connu (faible) : l'état Terraform peut contenir des valeurs sensibles, et le dépôt est public. Une PR qui modifierait le workflow pourrait les afficher dans un journal public. Aujourd'hui seules les 4 personnes de l'équipe créent des branches dans ce dépôt (les forks n'ont pas accès à l'identité OIDC) ; relire tout changement de `terraform-plan.yml` avec soin, et ne jamais ajouter d'étape qui affiche le plan ou l'état.

Le workflow ne se lance que sur les pull requests : l'identité fédérée n'accepte que `repo:chaimaaelgadaoui/bloodlink:pull_request`. Un lancement manuel ou sur `main` demanderait une seconde identité (`ref:refs/heads/main`), qui n'est pas créée.

Un plan sans changement affiche « Aucun changement » : le code correspond à l'infrastructure. La règle SSH temporaire n'est pas dans le plan (`ip_ssh` absent), donc elle doit être fermée pour que le plan soit vide.
