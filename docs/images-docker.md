# Durcissement et scan des images Docker [SCRUM-274]

Les 12 images de BloodLink (10 services Java, le frontend et l'outil de sauvegarde) sont durcies dans leur Dockerfile et contrôlées par `.github/workflows/images.yml`, avec Trivy (même outil que le SCA).

## Règles des Dockerfiles

| Règle | Mise en œuvre |
|---|---|
| Utilisateur non-root | Services Java : utilisateur système créé dans l'image (`bloodlink` ou `app`) puis `USER`. Frontend : `nginx-unprivileged`, UID 101, port 8080. |
| Version exacte des images de base | `eclipse-temurin:21.0.13_9-jdk-noble` / `21.0.13_9-jre-noble`, `maven:3.9.16-eclipse-temurin-21-noble`, `node:22.24.0-alpine3.25`, `nginxinc/nginx-unprivileged:1.31.7-alpine3.24`. Dependabot (écosystème `docker`) propose les mises à jour chaque lundi. |
| Multi-étapes | Étape `build` (JDK + Maven, ou Node) ; image finale = JRE + jar, ou Nginx + `dist/`. Ni JDK, ni Maven, ni code source dans l'image livrée. |
| Correctifs du système | Frontend : `apk upgrade` au build (correctif de `brotli-libs`, voir plus bas). |

Le Compose (`infra/docker-compose*.yml`) n'utilise plus de tag `latest` : `postgres:16.16`, `provectuslabs/kafka-ui:v0.7.2`.

## Contrôles du workflow `images.yml`

| Job | Quand | Échoue si |
|---|---|---|
| Configuration des conteneurs (`trivy config`) | Chaque pull request, `main`, chaque lundi | Alerte HIGH ou CRITICAL dans un Dockerfile ou une infrastructure reconnue par Trivy (Helm, Kubernetes, Terraform) ; image du Compose sans version exacte ; conteneur `privileged` ; socket Docker monté |
| Image `<service>` (`trivy image`, 11 images) | `main`, chaque lundi, pull requests qui modifient un Dockerfile, un `pom.xml`, `package.json`/`package-lock.json`, la config Nginx ou `.trivyignore` | Image qui tourne en root ; JDK, Maven ou code source présent ; CVE CRITICAL (les HIGH sont listées dans le rapport) |
| `Sécurité des images` | Toujours | Un des jobs précédents a échoué. Vert si les images n'avaient pas à être scannées : il peut donc être obligatoire sans bloquer les autres PR. |

Les images sont construites sans être publiées. Les rapports Trivy sont conservés en artefacts du run (`rapport-trivy-config`, `rapport-trivy-image-<service>`).

Trivy ne lit pas les fichiers Docker Compose : les règles du Compose sont vérifiées par le job « Configuration des conteneurs ». Le dépôt ne contient pas encore de chart Helm ; il sera analysé automatiquement par `trivy config` dès qu'il sera ajouté.

## Résultats du 13/12/2026 (Trivy 0.77.0)

| Cible | CRITICAL | HIGH | Suite donnée |
|---|---|---|---|
| Configuration (11 Dockerfiles) | 0 | 0 | — |
| `eclipse-temurin:21.0.13_9-jre-noble` (base des 10 services) | 0 | 3 (`glibc`, CVE-2026-136270) | Listées ; correctif Ubuntu disponible, repris par la prochaine version de l'image de base |
| Jars des services (dépendances) | 0 | 4 (`guava`, `lz4-java`, `snappy-java`) | Listées ; suivies par Dependabot et `Analyse des dépendances` |
| `nginxinc/nginx-unprivileged:1.31.7-alpine3.24` (base du frontend) | 1 (`brotli-libs`, CVE-2026-111497) | 26 | Corrigée dans l'image BloodLink par `apk upgrade` (correctif `1.2.1-r0`) |

Aucune CVE critique n'est inscrite au registre d'exceptions.

## Analyse du cluster en fonctionnement (`trivy k8s`) [SCRUM-261]

La CI contrôle les 12 images BloodLink avant publication, mais pas les images tierces ni le cluster réel. Le script `deploy/helm/trivy-k8s.sh` (lecture seule, Trivy 0.77.0 comme la CI, empreinte SHA256 vérifiée, collecteur de nœud désactivé pour ne rien créer dans le cluster) analyse un namespace : `sudo bash deploy/helm/trivy-k8s.sh staging`.

Résultats du 01/01/2027 sur `staging` (v1.0.6) :

| Analyse | Résultat |
|---|---|
| Secrets en clair dans le cluster | Aucun |
| Configuration HIGH | Aucune dans `staging` et `demo` ; uniquement dans `kube-system` (composants K3s : svclb-traefik, coredns, local-path-provisioner, metrics-server) |
| RBAC CRITICAL/HIGH | Uniquement les rôles intégrés et ceux des outils (cluster-admin, flux, cert-manager, traefik, grafana, loki, alloy, kube-state-metrics) |
| Images BloodLink (10 services Java) | 0 CRITICAL, 5 à 20 HIGH par service |
| Images tierces | `apache/kafka:3.8.0` : 9 CRITICAL, 68 HIGH ; `postgres:16` : 2 CRITICAL, 115 HIGH ; `mailpit v1.21` (avant la mise à jour) : 3 CRITICAL, 87 HIGH ; `redis` : 13 HIGH ; frontend et WAF : aucune |

Les CRITICAL des images tierces sont **traitées** (01/01/2027) : Kafka 3.8.0 (6 CVE) et PostgreSQL 16.16 (2 CVE : `gosu` et `libxml2`, la dernière image 16.x a les mêmes) sont en **exception** au registre de `docs/gestion-vulnerabilites.md`, révision au 24/01/2027 ; Mailpit est mis à jour en `v1.35.1` (0 CRITICAL). Le tableau ci-dessus décrit l'état avant correction.

## Exceptions

Une CVE CRITICAL sans correctif ou non exploitable est ajoutée à `.trivyignore` avec sa justification et sa date de révision, et inscrite au registre de `docs/gestion-vulnerabilites.md`.

## Protection de `main`

Ajouter le check **`Sécurité des images`** aux checks obligatoires (Settings → Branches), voir `docs/security-gates.md`.
