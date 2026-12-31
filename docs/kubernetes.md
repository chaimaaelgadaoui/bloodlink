# Déploiement de BloodLink sur Kubernetes [SCRUM-107]

> Statut : chart développé et validé sur un cluster local **kind** (26/12/2026), puis déployé sur
> **K3s Azure** le 29/12/2026 dans les namespaces `staging` et `demo` (release `v1.0.0`, images signées).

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

| # | Critère | Mise en œuvre | Preuve (kind 26/12, Azure 29/12) |
| --- | --- | --- | --- |
| 1 | Un chart unique | 10 services, frontend, PostgreSQL, Kafka, Redis (et Mailpit en staging) | Azure : 15 pods `1/1 Running` en staging (prêts en 7 min), 14 en demo, 0 redémarrage |
| 2 | staging et demo séparés | `values-staging.yaml`, `values-demo.yaml`, un namespace chacun | Azure : `staging` (http://staging.<IP>.nip.io) et `demo` (http://demo.<IP>.nip.io) déployés |
| 3 | Pod Security Standards `restricted` | Labels `enforce`, `warn` et `audit` = `restricted` sur le namespace | Azure : label `enforce=restricted` sur les 2 namespaces, aucun avertissement `PodSecurity` |
| 4 | securityContext | Non-root (UID fixe), `readOnlyRootFilesystem`, `capabilities.drop: [ALL]`, `allowPrivilegeEscalation: false`, seccomp `RuntimeDefault`. Seuls `/tmp`, les données et le socket PostgreSQL sont inscriptibles (volumes `emptyDir` ou PVC) | Azure (demo) : `kubectl exec deploy/auth-service -- id` → `uid=10001` |
| 5 | Limites CPU et mémoire | Chaque conteneur a `requests` et `limits` (section 4). Tas Java plafonné : `-XX:MaxRAMPercentage=60` | kind : 4,56 Go. Azure : 8,9 Go utilisés sur 15 Go avec staging + demo (6,7 Go libres) |
| 6 | Sondes | Services Java : `startupProbe` et `livenessProbe` sur `/actuator/health/liveness`, `readinessProbe` sur `/actuator/health/readiness` | Tous les pods passent à `1/1` |
| 7 | Secrets | Un seul Secret `bloodlink-secrets`, créé à partir de valeurs fournies **au déploiement** (jamais commitées). Chiffrement au repos : K3s lancé avec `--secrets-encryption` (`infra/terraform/cloud-init.yaml.tftpl`) | Azure : `k3s secrets-encrypt status` → `Encryption Status: Enabled`. Secrets générés sur la VM par `deploy/helm/creer-secrets-vm.sh`, jamais affichés ni commités. Le déploiement automatique (N-10, Flux, section 10) n'injecte **aucun** secret : il réutilise ce Secret |
| 8 | Aucun droit sur l'API | Un ServiceAccount par composant, sans Role ni RoleBinding, `automountServiceAccountToken: false` | Azure (demo) : `/var/run/secrets/kubernetes.io/serviceaccount` → `No such file or directory` |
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
| Service Java (par défaut) | 25m CPU, 384 Mi | 1 CPU, 640 Mi |
| config-server / eureka-server | 25m, 256 / 320 Mi | 1 CPU, 448 / 512 Mi |
| Kafka (tas 384 Mo) | 50m, 512 Mi | 1 CPU, 768 Mi |
| PostgreSQL | 50m, 128 Mi | 500m, 384 Mi |
| Redis, frontend, Mailpit | 10 à 20m, 16 à 32 Mi | 200m, 64 à 128 Mi |

Chaque conteneur borne aussi son **espace disque temporaire** (`ephemeral-storage` : 64 Mi demandés, 256 Mi au plus pour un service Java ; 512 Mi pour Kafka, à cause de ses journaux). Sans cette limite, un conteneur qui écrit sans fin dans `/tmp` pourrait remplir le disque du nœud et arrêter toute l'application (règle SonarCloud « Specify a storage limit for this container »).

**Processeur réservé (requests).** Le planificateur de Kubernetes place un pod seulement si la somme des
réservations reste sous les 2 vCPU de la VM, même si la consommation réelle est faible. Le 30/12, la première
mise à jour par Flux (v1.0.2) a laissé kafka-0 et donor-service en `Pending` (« Insufficient cpu », 98 %
réservé), et l'auth-service bloqué en attendant Kafka.

| Élément | Avant (30/12) | Après |
| --- | --- | --- |
| Un namespace BloodLink | ≈ 690m | ≈ 390m |
| staging + demo | ≈ 1 380m | ≈ 780m |
| Flux + système K3s | ≈ 450m | ≈ 450m |
| Total sur 2 000m | ≈ 92 % (plus de 98 % pendant une mise à jour) | ≈ 62 % |

Mesures prises : réservations réduites (services Java 50m → 25m, Kafka 100m → 50m), mise à jour sans pod en
plus (`maxSurge: 0`), **demo à 0 par défaut** (rallumée pour la vidéo et la soutenance, staging alors en
pause). Avant chaque nouvel outil (WAF, surveillance, Falco) :
`sudo k3s kubectl describe node | grep -A8 "Allocated resources"`.

Mesure sur kind (26/12, juste après le démarrage) : **4,56 Go** pour tout le cluster, Kubernetes compris. Mesure sur la VM Azure (29/12, `free -h`) : 31 % de la mémoire avec staging seul ; **8,9 Go** avec staging + demo, 6,7 Go encore disponibles.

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

## 6. Déployer sur K3s Azure

Déploiement réalisé le 29/12/2026 (procédure manuelle). Les mises à jour suivantes passent par Flux (section 10).

| Élément | Valeur |
| --- | --- |
| VM | `vm-bloodlink-staging`, Standard_E2s_v5 (2 vCPU, 16 Go), Ubuntu 24.04, Sweden Central, créée par Terraform (`docs/azure.md`) |
| Kubernetes | K3s v1.37, `--secrets-encryption` ; API (6443) non ouverte sur Internet |
| Réseau entrant | Ports 80 et 443 seulement ; SSH (22) ouvert **temporairement**, pour une seule IP et une clé, puis refermé (règle Terraform `autoriser-ssh-temporaire`) |
| Images | `ghcr.io/chaimaaelgadaoui/bloodlink-<service>:v1.0.0`, signées (Cosign) et publiques : aucun secret de téléchargement |
| Adresses | `staging.<IP>.nip.io` et `demo.<IP>.nip.io` (nip.io résout vers l'IP de la VM, sans nom de domaine payant) |

Étapes (sur la VM, par SSH ; les valeurs secrètes ne sont jamais affichées) :

```bash
# 1. Contrôles
sudo k3s kubectl get nodes                 # Ready
sudo k3s secrets-encrypt status            # Encryption Status: Enabled

# 2. Chart de la version déployée
git clone --depth 1 --branch v1.0.0 https://github.com/chaimaaelgadaoui/bloodlink.git ~/bloodlink

# 3. Namespace (label restricted) + Secret bloodlink-secrets, générés sur la VM
#    (mots de passe, clés RSA des jetons, clés de chiffrement ; e-mail et mot de passe admin
#    demandés au clavier ; adresse et mot de passe d'application Gmail en plus pour demo)
sudo bash ~/bloodlink/deploy/helm/creer-secrets-vm.sh staging

# 4. Installation (le chart utilise le Secret existant : aucun fichier de secrets)
sudo KUBECONFIG=/etc/rancher/k3s/k3s.yaml helm upgrade --install bloodlink ~/bloodlink/deploy/helm/bloodlink \
  -n staging -f ~/bloodlink/deploy/helm/bloodlink/values-staging.yaml \
  --set ingress.host=staging.<IP>.nip.io --wait --timeout 20m
```

Même procédure pour `demo` avec `values-demo.yaml` et `demo.<IP>.nip.io`. Chaque environnement a ses
propres secrets : aucun n'est copié d'un PC de développement ni d'un autre environnement.

Vérifications faites sur Azure (29/12) :

| Contrôle | Résultat |
| --- | --- |
| `curl http://staging.<IP>.nip.io/` et `/api/public/reserves` | 200 |
| `/api/actuator/health` (Actuator de la gateway) | 404 : non exposé |
| `/actuator/health` | 200, mais c'est la page HTML du frontend (Nginx renvoie l'application React pour toute adresse inconnue), pas l'Actuator |
| Parcours staging | Connexion admin + 2FA ; création et activation d'un centre (e-mail dans Mailpit) ; inscription d'un donneur O- ; demande → alerte avec le nom et l'adresse du centre ; réponse ; validation du don → stock O- = 1, 100 points de fidélité |

Lire les e-mails de staging sans rien ouvrir sur Internet : `ssh -L 8025:127.0.0.1:8025 …`, puis sur la VM
`sudo k3s kubectl port-forward -n staging svc/mailpit 8025:8025`, et http://localhost:8025 sur le PC.

Fin d'intervention : prévenir la responsable Terraform pour refermer le port 22, puis arrêter la VM
(portail → « Arrêter » : état « Arrêtée (libérée) », plus de coût de calcul ; les données restent sur le disque).

## 7. Mettre à jour, arrêter, supprimer

| Action | Commande |
| --- | --- |
| Mettre à jour (nouvelle version) | Une fois Flux branché : workflow **Promotion** et PR approuvée (section 10). Ne plus lancer `helm upgrade` à la main : Flux annulerait la modification |
| Revenir à la version précédente | Workflow **Promotion** avec la version précédente, ou `git revert` de la PR de promotion (section 10.5) |
| Voir l'historique | `helm history bloodlink -n <ns>` ; historique des PR de promotion sur GitHub |
| Arrêter demo sans rien effacer | Suspendre Flux **puis** arrêter (section 10.6) : un `kubectl scale` seul est annulé par Flux |
| Redémarrer demo | Reprendre Flux (section 10.6) : il remet les replicas du chart |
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
| Lien d'activation d'un centre vers `http://localhost:5173` | `bloodlink.frontend-url` gardait sa valeur de développement | Corrigé : `BLOODLINK_FRONTENDURL` = `http://<ingress.host>` quand l'Ingress est activé (`values.yaml`) |
| SSH : `Connection timed out` | Port 22 fermé, ou IP publique du PC changée (box redémarrée) | Vérifier son IP (`https://api.ipify.org`) et la faire mettre à jour dans la règle Terraform |
| Demo : e-mails non envoyés, journal `534-5.7.9 Application-specific password required` | Le Secret contient le mot de passe normal du compte Gmail, pas un mot de passe d'application (16 caractères) | Créer un mot de passe d'application, remplacer la clé `gmail-mot-de-passe-app`, puis `kubectl rollout restart deployment auth-service notification-service -n demo` |
| `helm history` : révision « failed: context canceled » | Commande `helm` interrompue (Ctrl + C) | Relancer la même commande : Helm reprend proprement |
| Mise à jour : pods `Pending` « Insufficient cpu », Kafka bloqué, la gateway répond 503 (« No servers available ») | Le processeur réservé dépassait 90 % : staging + demo + Flux + K3s, et Kubernetes créait un pod en plus par service pendant la mise à jour (incident du 30/12, 1ʳᵉ promotion Flux) | Corrigé en v1.0.3 : mise à jour sans pod en plus (`maxSurge: 0`, `maxUnavailable: 1`) et réservations revues. Sur le moment : mettre demo en pause (section 10.6), puis demander à Flux de réessayer (section 10.4). Avant toute nouvelle installation : `kubectl describe node` (« Allocated resources ») |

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

## 10. Déploiement continu avec Flux [SCRUM-262]

### 10.1 Principe

Flux (v2.10.2) tourne **dans** K3s et lit lui-même le dépôt public, sans identifiant. Aucune commande n'est
envoyée à la VM, GitHub n'a aucun accès à Azure, et rien n'est ouvert en plus des ports 80 et 443.

```text
Workflow Promotion (manuel) ──► cosign verify des 11 images ──► branche promotion/<env>-<vX.Y.Z>
        ──► PR ouverte par une personne ──► check GitOps verify ──► approbation d'une AUTRE personne
        ──► fusion sur main ──► Flux applique sur la VM ──► Test apres deploiement (200 / 401 / JWKS)
```

| Élément | Où | Rôle |
| --- | --- | --- |
| État voulu | `deploy/gitops/<env>/` | Chart **figé au tag** de la release et 11 images **par digest** (`digests.txt`) |
| Promotion | `.github/workflows/promote.yml` | Vérifie les images (signature, SBOM, provenance) et pousse une branche ; ne fusionne rien |
| Check obligatoire | `.github/workflows/gitops-verify.yml` | Sur toute PR : digests de la release, cosign avec la clé de `main`, contenu **exact** des dossiers, demo après staging |
| Test après déploiement | `.github/workflows/post-deploy.yml` | Après la fusion : attend Flux, puis accueil et `/api/public/reserves` en 200, JWKS RS256, route protégée et faux jetons en 401 |
| Installation | `deploy/gitops/installer-flux.sh <env>` | Une fois par environnement, pendant la session SSH temporaire (section 10.3) |

### 10.2 Droits de Flux

| Mesure | Effet |
| --- | --- |
| Compte `flux-deployer` par namespace, rôle `edit` (`deploy/gitops/acces/<env>.yaml`) | Flux ne gère que son namespace ; `edit` ne permet de créer ni Role, ni RoleBinding, ni ressource du cluster |
| `--default-service-account=default` | Un objet Flux sans compte n'a **aucun** droit |
| `--no-cross-namespace-refs=true` | Un objet n'utilise que les sources de son namespace |
| `--no-remote-bases=true` | Rien n'est téléchargé en dehors du dépôt |
| Profil `restricted` sur `flux-system` | Contrôleurs non-root, sans privilège, système de fichiers en lecture seule |
| `flux/` et `acces/` appliqués par un administrateur | Une PR ne peut pas élargir les droits de Flux : Flux ne lit que `deploy/gitops/<env>/` |
| CLI et manifestes Flux vérifiés par SHA-256 | Les manifestes officiels sont générés sur la VM, jamais commités (leurs ClusterRole sur les ressources Flux ne demandent aucune exception Trivy) |

### 10.3 Mise en service (une fois)

1. Sara ouvre la règle SSH temporaire (`autoriser-ssh-temporaire`, une seule IP).
2. Sur la VM, depuis un clone de `main` à jour : `sudo bash deploy/gitops/installer-flux.sh staging`.
3. Vérifier la reprise de la release : `sudo k3s kubectl -n staging get helmreleases` → `READY True`.
   La première synchronisation change une étiquette sur tous les objets : tout l'environnement redémarre (environ 7 min).
   Si Flux refuse de reprendre la release installée à la main : **ne rien désinstaller**, prévenir l'équipe.
4. Lancer le workflow **Test après déploiement** (`staging`).
5. Promouvoir la même version vers demo (section 10.4), fusionner, puis
   `sudo bash deploy/gitops/installer-flux.sh demo bloodlink-demo.<region>.cloudapp.azure.com`
   (nom d'hôte en 2ᵉ argument : sans lui, le script reprend celui de l'Ingress actuel, qui peut être ancien).
   Fait le 31/12 : v1.0.4 sur demo, 14 pods prêts, CPU réservé 74 % (1 485m), certificat `letsencrypt-prod`,
   test après déploiement vert (run n°9). Deux corrections pendant la mise en service : le Role
   `flux-deployer-traefik` (Middlewares Traefik du HTTPS, non couverts par `edit`) et le nom d'hôte
   (la ConfigMap avait repris l'adresse nip.io d'avant le HTTPS, d'où un 404).
6. Sara referme la règle SSH.

Variables du dépôt (Settings > Variables, pas des secrets) : `STAGING_URL` et `DEMO_URL`
(ex. `http://staging.<IP>.nip.io`). Le nom d'hôte de l'Ingress vient de la ConfigMap `bloodlink-hote`
créée sur la VM : l'IP n'est jamais commitée.

### 10.4 Déployer une version

1. Actions > **Promotion** > version `vX.Y.Z`, environnement `staging`.
2. Ouvrir la PR proposée dans le résumé du workflow ; attendre **GitOps verify** ; faire approuver par une autre personne ; fusionner.
3. **Test après déploiement** se lance tout seul (environ 10 à 15 min). Vert : staging est validé.
4. Même chose avec l'environnement `demo` (refusé tant que la version n'est pas en staging sur `main`).

Si une mise à jour échoue (pods non prêts), Flux revient **automatiquement** à la version précédente
(`upgrade.remediation.strategy: rollback`).
Exception : la **toute première** mise à jour après la mise en service. Flux n'a pas encore de version
« à lui » pour revenir en arrière (`Stalled`, `MissingRollbackTarget`). Une fois la cause corrigée,
demander à Flux de réessayer, sans `rollout restart` (la détection de dérive l'annulerait) :
`kubectl -n <env> annotate helmrelease bloodlink reconcile.fluxcd.io/requestedAt="$(date +%s)" reconcile.fluxcd.io/forceAt="$(date +%s)" --overwrite`

Depuis la v1.0.3, chaque Deployment se met à jour **sans pod en plus** : l'ancien pod s'arrête avant que
le nouveau démarre. Chaque service est donc **coupé quelques secondes** pendant une mise à jour
(accepté : la VM n'a pas de réserve de processeur). Les volumes `ReadWriteOnce` gardent `Recreate`.

### 10.5 Revenir à la version précédente

| Cas | Procédure |
| --- | --- |
| Recommandé | Workflow **Promotion** avec la version précédente (pour demo : une version qu'elle a déjà eue) ; PR, approbation, fusion |
| Rapide | `git revert` de la PR de promotion, dans une PR approuvée (le check accepte une version déjà déployée) |
| Automatique | Échec d'une mise à jour : Flux revient seul à la version précédente |

Limite : un retour arrière remet les **images et le chart** de la version précédente, **pas la base de
données**. Une migration de schéma déjà appliquée reste en place.

Versions compatibles avec Flux : **v1.0.2 et suivantes**. Jusqu'à v1.0.1, l'étiquette `helm.sh/chart`
contenait la version telle quelle ; Flux construit le chart depuis Git en version `0.1.0+<commit>`, et le `+`
est interdit dans une étiquette : Kubernetes refuse alors toute la mise à jour (sans rien modifier). Ne pas
revenir à v1.0.0 ou v1.0.1 avec Flux : le premier test de retour arrière se fait entre v1.0.3 et v1.0.2.

Preuve du test de retour arrière (30/12, staging, tout par Flux, aucune commande sur la VM) :

| Étape | PR | Promotion | Test après déploiement |
| --- | --- | --- | --- |
| v1.0.2 → v1.0.3 (mise à jour) | #222 | n°2 | run n°3 vert |
| v1.0.3 → v1.0.2 (**retour arrière**) | #227 | n°4 | run n°4 vert |
| v1.0.2 → v1.0.3 (retour à la version actuelle) | #228 | n°5 | run n°5 vert |

`helm history` : révision 15 en `deployed` (chart `0.1.0+e2a0ce9fa7ff` = tag v1.0.3). Le WAF a été testé
entre les deux (requête normale 200, injection SQL et XSS 403).

**Version intermédiaire** (risque KK-13) : à chaque promotion, Flux relit les digests (`bloodlink-etat`,
toutes les 2 min) avant le chart au nouveau tag (`bloodlink-chart`, toutes les 5 min). Il fait donc une
révision « images N + chart N−1 », puis la bonne (ici v14 puis v15). Sans effet quand le code ne change pas
avec le chart ; sinon, courte panne possible, réparée seule à la révision suivante.

**Branches de promotion** : le robot réutilise le nom `promotion/<env>-<version>`. Elles sont supprimées
automatiquement après la fusion (réglage du dépôt « Automatically delete head branches ») ; sinon, une
2ᵉ promotion de la même version (retour arrière) échoue : « la branche existe déjà ».

### 10.6 Mettre demo en pause

Flux remet le cluster dans l'état de `main` : un `kubectl scale --replicas=0` seul serait annulé.

```bash
# Pause (sur la VM)
sudo k3s kubectl -n demo patch kustomization bloodlink --type=merge -p '{"spec":{"suspend":true}}'
sudo k3s kubectl -n demo patch helmrelease bloodlink --type=merge -p '{"spec":{"suspend":true}}'
sudo k3s kubectl -n demo scale deployment,statefulset --all --replicas=0
# Reprise : Flux remet les replicas du chart
sudo k3s kubectl -n demo patch helmrelease bloodlink --type=merge -p '{"spec":{"suspend":false}}'
sudo k3s kubectl -n demo patch kustomization bloodlink --type=merge -p '{"spec":{"suspend":false}}'
```

### 10.7 Mettre à jour Flux

Changer ensemble, dans une PR relue, les 3 valeurs épinglées en tête de `deploy/gitops/installer-flux.sh`
(version, somme de la CLI, somme des manifestes générés), puis relancer le script sur la VM.

## 11. Pare-feu applicatif (WAF) devant l'API [N-24]

Chemin d'une requête : Internet → Traefik → **waf** (`/api`) → api-gateway. Le frontend, qui ne sert que des
fichiers statiques, reste joint directement par Traefik.

| Élément | Choix |
| --- | --- |
| Moteur | ModSecurity v3 + OWASP Core Rule Set (image officielle `owasp/modsecurity-crs`, variante nginx-alpine) |
| Épinglage | par **digest** (`waf.image.digest`) : le modèle refuse de s'installer sans |
| Mode | `On` (blocage), paranoïa 1, seuil d'anomalie 5 ; `DetectionOnly` pour régler un faux positif sans bloquer |
| Méthodes | GET, HEAD, POST, PUT, PATCH, DELETE, OPTIONS (l'API en a besoin ; la CRS n'autorise par défaut que GET, HEAD, POST, OPTIONS) |
| Sécurité du pod | non-root (UID 101), système de fichiers en lecture seule : un initContainer copie `/etc/nginx`, `/etc/modsecurity.d` et `/opt/owasp-crs` dans des volumes temporaires, car l'image écrit sa configuration au démarrage (vérifié avec Docker en lecture seule : 871 règles chargées, injection SQL et XSS en 403) |
| Réseau | Traefik n'atteint plus la gateway : seulement le WAF et le frontend. Seul le WAF atteint la gateway |
| Journaux | audit ModSecurity en JSON sur la sortie standard (`kubectl logs deploy/waf`), collecté par Loki (SCRUM-265) |

Activé en staging (`values-staging.yaml`). En demo : après validation en staging, par une release et une promotion.

Vérification (staging) :

```bash
H=http://staging.<IP>.nip.io
curl -s -o /dev/null -w '%{http_code}\n' "$H/api/public/reserves"                          # 200
curl -s -o /dev/null -w '%{http_code}\n' "$H/api/public/reserves?id=1%27%20OR%20%271%27=%271" # 403 (injection SQL)
curl -s -o /dev/null -w '%{http_code}\n' "$H/api/public/reserves?q=%3Cscript%3Ealert(1)%3C/script%3E" # 403 (XSS)
sudo k3s kubectl -n staging logs deploy/waf --tail=50 | grep -o '"ruleId":"[0-9]*"' | sort | uniq -c
```

Limites : le WAF protège l'API, pas les fichiers statiques du frontend ; les règles génériques de la CRS
ne remplacent pas les contrôles de l'application (jetons, droits, validation des entrées).

## 12. Hors périmètre

HTTPS : N-9.

## Monitoring : Prometheus et Grafana [SCRUM-264]

| Élément | Choix |
|---|---|
| Où | namespace `monitoring`, **hors du chart BloodLink et hors de Flux** (`deploy/monitoring/`) |
| Installation | `sudo bash deploy/monitoring/installer-monitoring.sh` (versions des charts épinglées dans le script) |
| Collecte | job `bloodlink` : `/actuator/prometheus` des pods étiquetés `part-of=bloodlink` dans `staging` et `demo` ; métriques du nœud par node-exporter ; état des pods par kube-state-metrics |
| NetworkPolicy | `monitoring.enabled=true` dans le chart ajoute `autoriser-prometheus` (lecture seule, ports des services Java lus dans `services.*` (dont 8888 et 8761), pods `component=backend`, depuis le seul pod Prometheus) |
| Alertes | `ServiceArrete` (`up == 0` pendant 2 min), `DeploymentSansReplique` (staging : aucune réplique disponible ; couvre le pod qui disparaît, que `up` ne voit pas), `CpuReserveEleve` (requêtes CPU > 85 % de la VM pendant 5 min : l'incident du 30/12 était à 98 %) et `MemoireVmElevee` (mémoire > 85 % pendant 5 min), visibles dans Grafana (pas d'Alertmanager : rien à héberger en plus) |
| Grafana | **non exposé** : pas d'Ingress ; accès par tunnel SSH puis `kubectl port-forward`. Mot de passe admin dans le Secret `grafana-admin`, généré sur la VM et jamais affiché |
| Ressources | requêtes CPU totales ≈ 170 m (Prometheus 100 m, Grafana 50 m, exporters 20 m) : la VM n'a que 2 vCPU, à vérifier avec `describe node` avant installation |
| Mesure demandée | le script affiche la mémoire de la VM avant et après l'installation |

Le namespace `monitoring` est en profil Pod Security `privileged` (et non `restricted`) : node-exporter lit le système de la VM. Les pods Prometheus et Grafana, eux, ont un contexte de sécurité restreint (non-root, sans privilèges, `seccomp`).
Le tableau de bord exporté (JSON) et les captures des 10 services viendront après le déploiement.

Sur **staging**, la NetworkPolicy `autoriser-prometheus` (`monitoring.enabled=true`) est dans le chart : elle passe par une release puis une promotion Flux, car Flux annule les changements manuels. Sur demo (hors Flux), `--set monitoring.enabled=true` suffit.

## Journaux : Loki et Grafana Alloy [SCRUM-265]

Installés dans le namespace `monitoring`, à côté de Prometheus et Grafana (SCRUM-264), hors du chart et hors de Flux.

| Composant | Rôle | Réservation |
| --- | --- | --- |
| Loki (un seul processus, disque de la VM) | stocke les journaux, **7 jours** puis suppression automatique | 25m CPU, 192 Mi |
| Alloy | lit les journaux des pods de staging, demo, Traefik (kube-system) et Falco **par l'API Kubernetes** (pods/log), sans volume de l'hôte ni privilège | 10m CPU, 64 Mi |
| Grafana | source de données « Loki » ajoutée dans `values-grafana.yaml` | — |

Installation (après `installer-monitoring.sh`) :

```bash
sudo bash deploy/monitoring/installer-journaux.sh                       # Loki 7.8.0, Alloy 1.17.0 (épinglées)
sudo bash deploy/monitoring/installer-monitoring.sh                     # Grafana reçoit la source Loki
```

**Données personnelles (loi 09-08, RGPD).** Avant stockage, Alloy masque les adresses e-mail (`***@domaine`), les jetons JWT et les codes à usage unique écrits en mode développement. Les journaux restent 7 jours, puis sont supprimés. Grafana n'est accessible que par tunnel SSH, avec le compte admin du Secret `grafana-admin`. Le code ne journalise ni mot de passe ni jeton : seuls l'identifiant de l'utilisateur et, à l'envoi d'un code, son e-mail (masqué).

Requêtes de sécurité (Grafana → Explore → Loki) :

| Question | Requête |
| --- | --- |
| Attaques bloquées par le WAF | `{namespace="staging", app="waf"} \|= "ruleId"` |
| Connexions refusées | `{namespace="staging", app="auth-service"} \|~ "(?i)echec\|failed\|refus"` |
| Alertes Falco | `{namespace="falco"} \|= "Priority"` |
| Accès aux données d'un donneur (audit) | `{namespace="staging", app="donor-service"} \|= "audit"` |

## Tableau de bord « BloodLink - santé et sécurité » [SCRUM-264, SCRUM-265]

Fichier `deploy/monitoring/tableau-bord-bloodlink.yaml` (ConfigMap `grafana_dashboard=1`, chargée seule par Grafana, appliquée par `installer-monitoring.sh`). Grafana → Dashboards → « BloodLink - santé et sécurité ».

| Panneau | Source | À quoi il sert |
| --- | --- | --- |
| Pods prêts par service | kube-state-metrics | un service à 0 = panne (alerte `DeploymentSansReplique`) |
| CPU réservé, mémoire de la VM | kube-state-metrics, node-exporter | prévenir une panne comme celle du 30/12 (CPU réservé 98 %) |
| Services Java joignables (`up`) | `/actuator/prometheus` | 1 = le service répond (alerte `ServiceArrete`) ; nécessite `monitoring.enabled=true` dans la release déployée |
| Redémarrages de conteneurs | kube-state-metrics | crash ou manque de mémoire en boucle |
| Attaques bloquées par le WAF (403) | Loki, journaux du WAF | injections SQL, XSS… bloquées par OWASP CRS |
| Requêtes refusées (401) | Loki, journaux du WAF | jetons absents, expirés ou falsifiés ; un pic = tentative d'accès |
| Dernières attaques bloquées | Loki | règle, URI et score de chaque blocage (e-mails et jetons masqués) |
