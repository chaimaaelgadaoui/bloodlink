# Déploiement de BloodLink sur Kubernetes [SCRUM-107]

> Statut : chart développé et validé sur un cluster local **kind** (26/12/2026).
> Le déploiement sur **K3s Azure** (sections 6 et 7) reste à réaliser et à vérifier.

## 1. Vue d'ensemble

Un chart Helm unique, `deploy/helm/bloodlink/`, déploie toute l'application dans un namespace :

| Composant | Objet Kubernetes | Image |
| --- | --- | --- |
| 10 services Java (config-server, eureka-server, api-gateway, auth, donor, request, matching, center, notification, loyalty) | Deployment + Service + ServiceAccount (un modèle commun : `templates/java-services.yaml`) | `<prefix><service>:<tag>` |
| Frontend | Deployment + Service | `<prefix>frontend:<tag>` |
| PostgreSQL 16 | StatefulSet (volume 2 Gi) | `postgres:16` |
| Kafka 3.8 (KRaft, 1 nœud) | StatefulSet (volume 2 Gi) + Job de création des topics | `apache/kafka:3.8.0` |
| Redis 7.4 | Deployment (sans persistance) | `redis:7.4-alpine` |
| Mailpit (staging seulement) | Deployment | `axllent/mailpit:v1.21` |
| Entrée HTTP | Ingress Traefik : `/` → frontend, `/api` → gateway | — |

| Fichier de valeurs | Usage |
| --- | --- |
| `values.yaml` | Valeurs communes ; images locales `bloodlink/<service>:dev` (kind) |
| `values-staging.yaml` | Namespace `staging`, allumé en permanence ; images GHCR ; e-mails capturés par Mailpit |
| `values-demo.yaml` | Namespace `demo` (production de démonstration), allumé pour les démonstrations ; vrais e-mails par Gmail |

## 2. Sécurité : correspondance avec les critères d'acceptation

| # | Critère | Mise en œuvre | Preuve (kind, 26/12) |
| --- | --- | --- | --- |
| 1 | Un chart unique | 10 services, frontend, PostgreSQL, Kafka, Redis (et Mailpit en staging) | 15 pods `1/1 Running`, 0 redémarrage |
| 2 | staging et demo séparés | `values-staging.yaml`, `values-demo.yaml`, un namespace chacun | `helm lint` OK pour les deux ; namespaces sur Azure : à faire |
| 3 | Pod Security Standards `restricted` | Labels `enforce`, `warn` et `audit` = `restricted` sur le namespace | Aucun avertissement `PodSecurity` à l'installation |
| 4 | securityContext | Non-root (UID fixe), `readOnlyRootFilesystem`, `capabilities.drop: [ALL]`, `allowPrivilegeEscalation: false`, seccomp `RuntimeDefault`. Seuls `/tmp`, les données et le socket PostgreSQL sont inscriptibles (volumes `emptyDir` ou PVC) | `kubectl exec … -- id` : `uid=10001` |
| 5 | Limites CPU et mémoire | Chaque conteneur a `requests` et `limits` (section 4). Tas Java plafonné : `-XX:MaxRAMPercentage=60` | Total mesuré : 4,56 Go |
| 6 | Sondes | Services Java : `startupProbe` et `livenessProbe` sur `/actuator/health/liveness`, `readinessProbe` sur `/actuator/health/readiness` | Tous les pods passent à `1/1` |
| 7 | Secrets | Un seul Secret `bloodlink-secrets`, créé à partir de valeurs fournies **au déploiement** (jamais commitées). Chiffrement au repos : K3s lancé avec `--secrets-encryption` (`infra/terraform/cloud-init.yaml.tftpl`) | Local : fichier ignoré par Git (`git check-ignore`). Workflow GitHub et chiffrement K3s : à vérifier sur Azure |
| 8 | Aucun droit sur l'API | Un ServiceAccount par composant, sans Role ni RoleBinding, `automountServiceAccountToken: false` | `/var/run/secrets/kubernetes.io/serviceaccount` absent du conteneur |
| 9 | Décision Eureka et config-server | Section 3 | — |
| 10 | `trivy config` sans HIGH | — | 0 alerte HIGH/CRITICAL avec `values-staging.yaml` et `values-demo.yaml` |
| 11 | Documentation | Ce document | — |

Moindre privilège dans PostgreSQL : **un utilisateur et une base par service** (`auth` → `auth_db`, `donor` → `donor_db`…). L'accès `PUBLIC` aux bases est retiré : un service compromis ne peut pas lire la base d'un autre. Le script d'initialisation est rangé dans un Secret (il crée les comptes de connexion), ce qui supprime l'alerte Trivy KSV-0109.

Exposition réseau : PostgreSQL, Kafka, Redis, Eureka, Mailpit et les microservices n'ont que des Services `ClusterIP`. Seul l'Ingress est joignable, et il ne publie ni `/actuator`, ni Eureka, ni Mailpit.

## 3. Décision : garder Eureka et le config-server

**Décision (26/12/2026, équipe) : on les garde.**

| | Garder (choisi) | Remplacer par les Services et ConfigMaps Kubernetes |
| --- | --- | --- |
| Code des services | Inchangé | À modifier dans les 10 services (`lb://…`, `spring.config.import`), puis tout retester |
| Risque avant la soutenance | Faible | Élevé |
| Mémoire | ≈ 0,6 Go par namespace (2 JVM de plus) | Économisée |
| Cohérence | Même architecture que Docker Compose | Deux architectures à maintenir |

Les noms des Services Kubernetes sont identiques aux noms Eureka (`EUREKA_INSTANCE_HOSTNAME` = nom du Service) : la découverte fonctionne avec le DNS du cluster. Le remplacement pourra être étudié après la soutenance.

## 4. Ressources

Mesures de départ : N-21 (`docker stats`, Docker Compose, au repos) : 245 à 470 Mo par service Java, 4,3 Go au total.

| Composant | requests | limits |
| --- | --- | --- |
| Service Java (par défaut) | 50m CPU, 384 Mi | 1 CPU, 640 Mi |
| config-server / eureka-server | 50m, 256 / 320 Mi | 1 CPU, 448 / 512 Mi |
| Kafka (tas 384 Mo) | 100m, 512 Mi | 1 CPU, 768 Mi |
| PostgreSQL | 50m, 128 Mi | 500m, 384 Mi |
| Redis, frontend, Mailpit | 10 à 20m, 16 à 32 Mi | 200m, 64 à 128 Mi |

Chaque conteneur borne aussi son **espace disque temporaire** (`ephemeral-storage` : 64 Mi demandés, 256 Mi au plus pour un service Java ; 512 Mi pour Kafka, à cause de ses journaux). Sans cette limite, un conteneur qui écrit sans fin dans `/tmp` pourrait remplir le disque du nœud et arrêter toute l'application (règle SonarCloud « Specify a storage limit for this container »).

Mesure sur kind (26/12, juste après le démarrage) : **4,56 Go** pour tout le cluster, Kubernetes compris. Estimation sur la VM de 16 Go : staging seul ≈ 4,6 Go ; staging + demo ≈ 8,4 Go.

## 5. Tester en local (kind)

Prérequis : Docker Desktop (≈ 8 Go pour Docker), `kind`, `kubectl`, `helm` (`winget install -e --id Kubernetes.kind` et `Helm.Helm`), images construites par Docker Compose (`bloodlink/<service>:dev`). Arrêter la pile Compose avant (`docker compose stop`) pour libérer la mémoire.

```powershell
# 1. Cluster et namespace restricted
kind create cluster --name bloodlink
kubectl create namespace staging
kubectl label namespace staging pod-security.kubernetes.io/enforce=restricted pod-security.kubernetes.io/warn=restricted pod-security.kubernetes.io/audit=restricted

# 2. Images : celles de BloodLink se chargent directement ; les images publiques multi-plateformes
#    passent par un fichier (sinon kind load echoue avec "content digest ... not found")
foreach ($s in "config-server","eureka-server","api-gateway","auth-service","donor-service","request-service","matching-service","center-service","notification-service","loyalty-service","frontend") { kind load docker-image "bloodlink/${s}:dev" --name bloodlink }
foreach ($i in "postgres:16","apache/kafka:3.8.0","redis:7.4-alpine","axllent/mailpit:v1.21") { docker save --platform linux/amd64 -o "$env:TEMP\image.tar" $i; kind load image-archive "$env:TEMP\image.tar" --name bloodlink }

# 3. Secrets locaux (mots de passe aleatoires + secrets de infra/.env ; fichier ignore par Git)
powershell -ExecutionPolicy Bypass -File deploy\helm\creer-secrets-local.ps1

# 4. Installation
helm upgrade --install bloodlink deploy\helm\bloodlink -n staging -f deploy\helm\values-secrets.local.yaml --timeout 10m
kubectl get pods -n staging -w

# 5. Acces (une fenetre par commande)
kubectl port-forward -n staging svc/api-gateway 8080:8080
kubectl port-forward -n staging svc/frontend 5173:8080
kubectl port-forward -n staging svc/mailpit 8025:8025
```

Application : http://localhost:5173 ; e-mails : http://localhost:8025.

## 6. Déployer sur K3s Azure (à vérifier)

La VM est créée par Terraform (`docs/azure.md`) ; K3s y est installé avec `--secrets-encryption`. L'API Kubernetes (6443) n'est pas ouverte sur Internet.

```bash
# Sur la VM (administration par SSH temporaire)
sudo k3s secrets-encrypt status          # attendu : Encryption Status: Enabled
for ns in staging demo; do
  kubectl create namespace "$ns"
  kubectl label namespace "$ns" pod-security.kubernetes.io/enforce=restricted \
    pod-security.kubernetes.io/warn=restricted pod-security.kubernetes.io/audit=restricted
done
```

Déploiement : workflow GitHub **manuel** (`workflow_dispatch`), qui lit les secrets de l'environnement GitHub `staging` ou `demo` et lance :

```bash
helm upgrade --install bloodlink deploy/helm/bloodlink -n staging \
  -f deploy/helm/bloodlink/values-staging.yaml -f <secrets temporaires> \
  --set ingress.host=<nom d'hote staging> --timeout 10m
```

À définir avec l'équipe avant Azure : la façon dont le workflow atteint le cluster sans ouvrir l'API (par exemple `az vm run-command` avec une connexion OIDC à Azure), et les noms d'hôte de staging et de demo.

Prérequis côté images : la release `v1.0.0` publiée, avec le frontend construit pour appeler l'API sur sa propre origine (`VITE_API_URL` vide, PR séparée). Sinon le navigateur des visiteurs appellerait `http://localhost:8080`.

## 7. Mettre à jour, arrêter, supprimer

| Action | Commande |
| --- | --- |
| Mettre à jour (nouvelle version ou nouvelles valeurs) | même commande `helm upgrade --install …` avec le nouveau `image.tag` |
| Revenir à la version précédente | `helm rollback bloodlink -n <ns>` |
| Voir l'historique | `helm history bloodlink -n <ns>` |
| Arrêter demo sans rien effacer | `kubectl scale deployment,statefulset --all --replicas=0 -n demo` |
| Redémarrer demo | `kubectl scale deployment,statefulset --all --replicas=1 -n demo` |
| Supprimer l'application | `helm uninstall bloodlink -n <ns>` |
| Supprimer aussi les données | `kubectl delete pvc --all -n <ns>`, puis `kubectl delete namespace <ns>` |

`helm uninstall` ne supprime ni les volumes de PostgreSQL et de Kafka (créés par les StatefulSet), ni celui des documents des donneurs (annotation `helm.sh/resource-policy: keep`) : les données survivent à une réinstallation.

## 8. Dépannage

| Problème | Cause | Solution |
| --- | --- | --- |
| `kind load docker-image` : `content digest … not found` | Image publique multi-plateforme : Docker Desktop n'en a qu'une partie | `docker save --platform linux/amd64` puis `kind load image-archive` (section 5) |
| `helm` non reconnu juste après l'installation | La fenêtre PowerShell ne connaît pas le nouveau chemin | Rouvrir la fenêtre, ou recharger `$env:Path` |
| 1ʳᵉ demande après un déploiement : « 0 candidat », journal `TimeoutException` du matching | Le donor-service démarre « à froid » : la 1ʳᵉ requête dépasse 3 s | Délai de lecture du matching porté à 10 s par configuration (`values.yaml`) |
| Pod en `Init:0/1` | Il attend ses dépendances (`waitFor`) | `kubectl logs <pod> -c attendre-dependances` |
| Pod refusé : `violates PodSecurity "restricted"` | Un réglage de sécurité manque | Corriger le securityContext ; ne jamais assouplir le label du namespace |

## 9. Isolation réseau (NetworkPolicy) [SCRUM-261]

Le modèle `templates/networkpolicies.yaml` refuse tout (entrée et sortie) puis autorise un à un les flux
de la matrice `docs/flux-reseau.md`. Il est **désactivé par défaut** (`networkPolicy.enabled: false`) et
**activé en staging** : K3s applique les NetworkPolicy, pas `kind` par défaut.

- Les flux Eureka, Kafka, config-server, PostgreSQL, Redis et Mailpit sont **déduits** de `values.yaml` ;
  les routes de la gateway et les appels de service à service sont listés dans `networkPolicy`.
- Seul Traefik (namespace `kube-system`) atteint la gateway et le frontend.
- En demo (sans Mailpit), `auth-service` et `notification-service` peuvent sortir vers Internet sur le port 587 (Gmail), hors réseaux privés.
- Une NetworkPolicy filtre par pod et par port, pas par route : le donor-service reste joignable sur tout son port par les 5 services autorisés, dont les routes `/contact`. Limite à garder en tête pour SE-2 (appel direct avec un faux en-tête).
- Après un déploiement, lancer `deploy/helm/tester-isolation.sh <namespace>` : le test réussit quand un pod intrus n'atteint aucun composant.
- Nouveau service ou nouvel appel : l'ajouter à `values.yaml` (`services` ou `networkPolicy.appels`), sinon il est bloqué.

## 10. Hors périmètre

HTTPS : N-9. Déploiement automatique à chaque fusion : N-10.
