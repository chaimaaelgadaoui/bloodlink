# Infrastructure Azure de BloodLink [SCRUM-258]

> Statut : le code Terraform est écrit, validé et analysé. **Il n'a jamais été appliqué sur Azure** :
> les commandes `plan`, `apply` et `destroy` ci-dessous restent à vérifier à la création du compte.

## 1. Architecture

| Élément | Détail |
| --- | --- |
| Groupe de ressources | `rg-bloodlink-<env>` |
| Réseau | `10.10.0.0/16` ; sous-réseau applicatif `10.10.1.0/24` ; sous-réseau Wazuh `10.10.2.0/24` |
| Pare-feu applicatif | Entrée Internet : 80 et 443 seulement. SSH : uniquement depuis `ip_ssh`, si renseignée |
| Pare-feu Wazuh | Aucune entrée depuis Internet (règles Azure par défaut) |
| VM BloodLink | Ubuntu 24.04, `E2as v5` (2 vCPU / 16 Go), K3s avec chiffrement des Secrets |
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
