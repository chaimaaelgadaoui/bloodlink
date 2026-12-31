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
| VM Wazuh | Ubuntu 24.04, `B2ms` (2 vCPU / 8 Go), créée seulement si `activer_wazuh = true` |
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
