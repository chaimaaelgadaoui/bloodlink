# Étude de faisabilité Azure et gouvernance des coûts [SCRUM-257]

> Statut : choix validé par l'équipe le 16 décembre 2026. Les relevés faits dans le portail Azure
> (quota, régions, budget) seront ajoutés le jour de la création du compte (section 8).

## 1. Objectif

Choisir, avant d'écrire l'infrastructure avec Terraform (SCRUM-258), une architecture Azure qui
fait tourner BloodLink et le mini-SOC Wazuh **sans aucune dépense personnelle**.

## 2. Offre choisie : l'essai gratuit Azure

| Point | Valeur | Conséquence pour nous |
| --- | --- | --- |
| Crédit | 200 $ | Suffisant pour nos 2 VM (section 5) |
| Durée | 30 jours après la création du compte | On crée le compte seulement quand Terraform est prêt |
| Quota de calcul | 4 vCPU par abonnement, sans augmentation possible | Les 2 VM doivent tenir dans 4 vCPU au total |
| Carte bancaire | Débit ou crédit, non prépayée ; vérification d'identité seulement | Une seule membre peut fournir une carte : un seul compte |
| Limite de dépenses | Active par défaut : à 200 $, Azure arrête les ressources au lieu de facturer | Ne jamais passer au « paiement à l'utilisation » |

Azure for Students (100 $ pour 12 mois) avait été envisagé au départ ; l'équipe a retenu l'essai
gratuit (plus de crédit, quota équivalent).

## 3. Mémoire réelle de BloodLink

Mesure faite le 16 décembre 2026 avec `docker stats --no-stream`, sur la pile Docker complète
(`main` + correction de l'audit + refonte du frontend et correctifs backend en cours de relecture),
quelques minutes après le démarrage, **au repos** (sans utilisateurs).

| Groupe | Mémoire |
| --- | --- |
| 10 services Java (gateway, auth, donor, request, matching, center, loyalty, notification, config, eureka) | 3,6 Go (245 à 470 Mo chacun) |
| Kafka | 0,42 Go |
| 4 bases PostgreSQL | 0,21 Go |
| Frontend (Nginx) | 0,01 Go |
| **Total déployé sur Azure** | **≈ 4,3 Go** |
| Outils de développement non déployés (Kafka UI, Mailpit) | 0,31 Go |

Constat : les services Java représentent 85 % de la mémoire. Le frontend est négligeable.

## 4. Besoin estimé sur la VM

| Élément | Estimation |
| --- | --- |
| BloodLink (mesuré, section 3) | 4,3 Go |
| Pics de charge des services Java (+40 %) | +1,5 Go |
| K3s, Traefik, cert-manager | +1 Go |
| Surveillance (Prometheus, Loki, Falco) | +1,5 Go |
| Système Linux | +0,5 Go |
| **Total** | **≈ 9 Go** |

Conclusion : une VM de 8 Go serait trop juste (risque d'arrêt des services par manque de mémoire).
Il faut **16 Go** pour BloodLink. La mémoire compte plus que le nombre de processeurs : au repos, la
pile utilisait environ 1,5 cœur sur le PC de test.

## 5. Choix des machines virtuelles

Un seul compte, donc 4 vCPU au total pour les 2 VM :

| VM | Taille | vCPU | Mémoire | Rôle |
| --- | --- | --- | --- | --- |
| BloodLink (staging) | Standard_E2as_v5 | 2 | 16 Go | K3s + tous les services |
| Mini-SOC | Standard_B2ms | 2 | 8 Go | Wazuh (Sprint 7) |
| **Total** | | **4** | 24 Go | Tient dans le quota de l'essai |

Limites acceptées :

- BloodLink sur 2 vCPU démarre plus lentement (10 services Java) ; le fonctionnement au repos et
  pendant la démo reste correct.
- Wazuh sur 2 vCPU convient à un petit laboratoire (quelques machines surveillées), avec un
  démarrage lent.

Alternative écartée : 2 comptes d'essai (BloodLink en 4 vCPU / 16 Go et Wazuh en 2 vCPU / 8 Go),
plus confortable, mais qui demande 2 cartes bancaires.

## 6. Région et coût

Prix à la demande, Linux, relevés en décembre 2026 (sources en fin de document) :

| Taille | East US | West Europe |
| --- | --- | --- |
| E2as v5 | 0,113 $/h | à relever le jour de la création |
| B2ms | 0,0832 $/h | 0,096 $/h |

Estimation sur 30 jours (région East US ; prévoir environ +15 % en Europe) :

| Scénario | BloodLink | Wazuh | Disques et adresses IP (estimation) | Total |
| --- | --- | --- | --- | --- |
| Allumées 24 h/24 | 81 $ | 60 $ | ≈ 12 $ | **≈ 153 $** |
| Arrêt automatique le soir (12 h/jour) | 41 $ | 30 $ | ≈ 12 $ | **≈ 83 $** |

Les deux scénarios tiennent dans les 200 $.

Choix de la région : de préférence **France Central** ou **West Europe** (plus proches du Maroc,
démo plus fluide), si l'essai autorise la taille E2as v5 dans cette région ; sinon East US. À noter
pour la conformité : héberger des données personnelles hors du Maroc est un transfert soumis à la
loi 09-08 (voir `docs/exigences-securite.md`) ; BloodLink n'utilise que des données fictives.

## 7. VM + K3s ou AKS

| Critère | VM + K3s (choisi) | AKS (service Kubernetes géré) |
| --- | --- | --- |
| Quota de 4 vCPU | Une VM de 2 vCPU suffit, Wazuh garde les 2 autres | Le pool de nœuds consomme les vCPU : difficile de garder de la place pour Wazuh |
| Coût | Seulement la VM, le disque et l'IP | Nœuds + répartiteur de charge + IP : plus cher pour le même crédit |
| Mémoire disponible pour l'application | K3s est léger (≈ 0,5 à 1 Go) | Composants système d'AKS sur chaque nœud |
| Valeur pédagogique DevSecOps | On sécurise nous-mêmes le cluster (droits du runner, NetworkPolicy) | Une partie de la sécurité est gérée par Azure |
| Inconvénient | Un seul nœud : pas de haute disponibilité | — |

Choix : **VM + K3s**, la seule option qui tient dans le quota avec Wazuh, pour un coût plus faible.
L'absence de haute disponibilité est acceptable pour un environnement de démonstration.

## 8. Calendrier et responsabilités

| Étape | Responsable | Quand |
| --- | --- | --- |
| Création du compte d'essai | Sara | Le jour où Terraform (SCRUM-258) est prêt à être lancé |
| Relevés du jour J : quota de vCPU, régions disponibles pour E2as v5, capture du budget | Sara | Juste après la création |
| Déploiement, vidéo de démonstration et documentation | Toute l'équipe | Le même jour |
| Destruction de l'infrastructure (`terraform destroy`) | Sara | Après la vidéo, ou après la soutenance si elle a lieu dans les 30 jours |

La vidéo sert de preuve si le compte a expiré le jour de la soutenance (plan B de SCRUM-112).

Relevés du jour J (à compléter) :

- [ ] Quota de vCPU de l'abonnement : …
- [ ] Région retenue et disponibilité de E2as v5 et B2ms : …
- [ ] Capture du budget et de ses alertes jointe au ticket

## 9. Règles de maîtrise des coûts

1. **Limite de dépenses de l'essai conservée** : personne ne passe au paiement à l'utilisation.
2. **Budget Azure** de 200 $, avec alertes par e-mail à 30 %, 60 % et 90 % (créé le jour J).
3. **Arrêt automatique** des 2 VM chaque soir (prévu dans Terraform).
4. **Revue des coûts** chaque semaine dans Cost Management, tant que le compte existe.
5. **Destruction de l'infrastructure** après la vidéo ou la soutenance, avec `terraform destroy`,
   puis vérification qu'il ne reste aucune ressource.
6. Tout le travail qui n'a pas besoin d'Azure (construction, tests) reste sur les PC de l'équipe
   et dans la CI.

## Sources

- Limites de l'essai gratuit (200 $, 30 jours, carte, limite de dépenses) :
  https://azure.microsoft.com/en-us/pricing/purchase-options/azure-account
- Pas d'augmentation de quota pour l'essai gratuit :
  https://learn.microsoft.com/en-us/azure/azure-resource-manager/management/azure-subscription-service-limits
- Prix E2as v5 : https://www.azurespeed.com/AzureVmPricing/Standard_E2as_v5
- Prix B2ms : https://www.azurespeed.com/AzureVmPricing/Standard_B2ms
