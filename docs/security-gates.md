# Barrières de sécurité (Security Gates) [SCRUM-254]

Une barrière de sécurité n'a de valeur que si elle est **obligatoire** et **impossible à contourner**. Ce document décrit chaque barrière avant la fusion dans `main`.

Les délais et les exceptions suivent la [politique de gestion des vulnérabilités](gestion-vulnerabilites.md) [SCRUM-253].

## 1. Les barrières

| Barrière (nom du check) | Outil / workflow | Ce qu'elle bloque | Seuil | Exception |
| --- | --- | --- | --- | --- |
| `backend` | Maven, `ci.yml` | Un service modifié qui ne compile pas ou dont un test échoue | 1 échec | Aucune : on corrige |
| `frontend` | TypeScript et Vite, `ci.yml` | Erreur de type ou de build du frontend | 1 erreur | Aucune : on corrige |
| `Détection de secrets` | Gitleaks, `gitleaks.yml` | Un secret dans le code ou dans l'historique Git | 1 secret | `.gitleaksignore`, uniquement pour une valeur qui n'est pas un secret |
| `SAST SonarQube` | SonarQube Cloud, `sast.yml` | Nouvelle vulnérabilité ou Security Hotspot non revu | Condition de sécurité en échec | Statut dans Sonar avec justification, voir [sast-sonarqube.md](sast-sonarqube.md) |
| `DAST staging` | OWASP ZAP, `dast.yml` (appelé par `deploy.yml`) | Promotion vers la demo si une alerte HIGH est trouvée sur le staging | 1 alerte HIGH | `.zap/rules.tsv` + registre, voir [dast-zap.md](dast-zap.md) |
| `Analyse des dépendances` | Trivy, `sca.yml` | Dépendance Maven ou npm avec une faille connue | CRITICAL (variable `SCA_SEUIL_BLOQUANT`) | `.trivyignore` avec justification et date de révision |
| `Tests de sécurité des API` | Playwright (mode API), `securite-api.yml` [SCRUM-255], voir [tests-securite-api.md](tests-securite-api.md) | IDOR, jetons, rôles, limitation de débit | 1 test en échec | Aucune : on corrige |
| Relecture | GitHub, `CODEOWNERS` | Fusion sans approbation d'un propriétaire du code | 1 approbation | Aucune |
| `Sécurité des images` | Trivy, `images.yml` [SCRUM-274], voir [images-docker.md](images-docker.md) | Dockerfile ou infrastructure mal configurés (HIGH/CRITICAL), image en root ou avec JDK/Maven/code source, CVE CRITICAL dans une image | 1 alerte | `.trivyignore` avec justification et date de révision |

Toute exception est aussi inscrite au registre de la politique. Désactiver un check pour faire passer une PR n'est jamais une exception acceptable.

### Contrôles qui informent sans bloquer

| Contrôle | Quand | Pourquoi il n'est pas obligatoire |
| --- | --- | --- |
| OWASP Dependency-Check | Chaque lundi ou à la demande | Second avis |
| Dependabot | Chaque lundi et dès qu'une faille est publiée | Propose des PR, ne bloque pas |

### Limites connues

- `Analyse des dépendances` n'examine pas les dépendances **de développement** du frontend. Elles sont signalées par les alertes Dependabot.

## 2. Règles de protection de `main` (à appliquer par l'administratrice)

Dans GitHub : **Settings → Branches** (ou **Rules → Rulesets**).

- [ ] Vérifier que le plan GitHub du compte permet de protéger un dépôt privé (GitHub Pro, gratuit avec le Student Developer Pack).
- [ ] Pull Request obligatoire avant la fusion, aucun push direct.
- [ ] Au moins **1 approbation**.
- [ ] **Annuler les approbations** après un nouveau push (*Dismiss stale pull request approvals*).
- [ ] **Relecture des propriétaires du code** exigée (*Require review from Code Owners*).
- [ ] Branche **à jour** avec `main` avant la fusion (*Require branches to be up to date*).
- [ ] Checks obligatoires : `backend`, `frontend`, `Détection de secrets`, `SAST SonarQube`, `Analyse des dépendances`.
- [ ] Ajouter `Tests de sécurité des API` aux checks obligatoires (SCRUM-255 fusionné).
- [ ] **Aucun contournement**, administratrices comprises (*Do not allow bypassing the above settings*).
- [ ] Force push et suppression de `main` interdits.
- [ ] Ajouter `Sécurité des images` aux checks obligatoires (SCRUM-274 fusionné).

Un job ignoré par une condition (par exemple `frontend` quand le frontend n'a pas changé) compte comme réussi.

## 3. Vérification

- [ ] Une PR de test **sans approbation** est refusée à la fusion.
- [ ] Une capture des règles de protection de `main` est jointe au ticket SCRUM-254.
