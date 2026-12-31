# Analyse dynamique de sécurité (DAST) avec OWASP ZAP [SCRUM-263]

Le DAST attaque BloodLink **en fonctionnement**, sans voir le code (boîte noire). Il complète le SAST ([sast-sonarqube.md](sast-sonarqube.md)). Outil : OWASP ZAP, workflow [`dast.yml`](../.github/workflows/dast.yml), règles [`.zap/rules.tsv`](../.zap/rules.tsv), script [`.zap/run-dast.sh`](../.zap/run-dast.sh).

**Règle de sécurité :** seuls le staging et la demo de l'équipe sont scannés. Le script refuse tout hôte absent de `DAST_HOTES_AUTORISES`.

## 1. Ce qui est scanné

| Quand | Cible | Scan | Effet |
| --- | --- | --- | --- |
| Après chaque déploiement en **staging** | frontend et gateway | ZAP baseline | Rapport HTML |
| Idem | `donor`, `request`, `center`, `loyalty` (`/v3/api-docs`) | ZAP API (OpenAPI/Swagger) | Rapport HTML |
| Idem | Tous les rapports | Barrière | **Une alerte HIGH fait échouer `dast-staging` : la promotion vers la demo est bloquée** |
| Après chaque déploiement en **demo** | URL publique (`DEMO_URL`, HTTPS obligatoire) | ZAP baseline | HTTPS, en-têtes de sécurité ; une alerte HIGH échoue le job |
| Idem (demo) | Rapport JSON du scan | [`zap-vers-issues.py`](../.github/scripts/zap-vers-issues.py) | Une issue « securite » par alerte, sans doublon ([indicateurs.md](indicateurs.md), section 3, SCRUM-272) |

Le job `dast-staging` tourne sur le **runner auto-hébergé de la VM Azure** et rejoint le réseau Docker du staging : le staging n'est pas exposé sur Internet. Les rapports HTML (et JSON) sont joints au run (artefact `rapport-dast-staging` ou `rapport-dast-demo`, 30 jours).

## 2. Brancher dans `deploy.yml`

```yaml
dast-staging:
  needs: deploy-staging
  uses: ./.github/workflows/dast.yml
  with: { cible: staging }
deploy-demo:
  needs: dast-staging      # barrière HIGH
dast-demo:
  needs: deploy-demo
  uses: ./.github/workflows/dast.yml
  with: { cible: demo }
```

Variables du dépôt : `DAST_RESEAU_DOCKER` (défaut `infra_default`), `DAST_URL_FRONTEND`, `DAST_URL_GATEWAY`, `DEMO_URL`, `ZAP_IMAGE` (défaut `ghcr.io/zaproxy/zaproxy:2.17.1`).

## 3. Faux positifs (politique N-2)

Suivre la [politique de gestion des vulnérabilités](gestion-vulnerabilites.md) : ajouter une ligne dans `.zap/rules.tsv`

```
<id de règle ZAP>	IGNORE	<regex d'URL optionnelle>
```

avec au-dessus un commentaire (justification, date de révision ≤ 180 jours), **et** la même ligne dans le registre de la politique, dans la même PR. Jamais d'exception sur une gravité entière.

La barrière (`.zap/run-dast.sh barriere`) lit ce fichier : une alerte dont la règle est en `IGNORE` (et dont l'URL correspond à la regex, si elle est donnée) ne compte pas.

## 4. Premier scan et scan final (13/12/2026)

ZAP 2.17.1 (même version que le workflow), mêmes règles que le script : scan baseline du frontend (servi avec les en-têtes du template Nginx) et de la gateway, puis scan d'API actif sur les descriptions OpenAPI de `donor`, `request`, `center` et `loyalty`. La pile visée est la pile complète de BloodLink (gateway, 8 services, PostgreSQL, Kafka) lancée en local, la VM de staging n'étant pas encore disponible.

Rapports HTML : [premier scan baseline](dast/premier-scan-baseline.html), [premier scan API](dast/premier-scan-api.html), [scan final baseline](dast/scan-final-baseline.html), [scan final API](dast/scan-final-api.html).

| Alerte | Gravité | Où | Traitement |
| --- | --- | --- | --- |
| Buffer Overflow (30001) | MEDIUM | donor-service, `/api/donors/me/documents/{id}` | **Corrigé** : un identifiant non numérique provoquait une erreur 500. `MethodArgumentTypeMismatchException` renvoie maintenant 400 (`ParametreInvalideTest`). |
| Application Error Disclosure (90022), Debug Error Messages (10023) | LOW | donor-service, `/api/admin/audit/donneurs?depuis=...` | **Corrigé** par le même changement : une date illisible renvoie 400, plus 500. Le message d'erreur restait générique (aucune trace envoyée). |
| X-Content-Type-Options absent (10021) | LOW | gateway | **Corrigé** : `nosniff` sur toutes les réponses de la gateway (`NoSniffFilter`), y compris les réponses qu'elle produit elle-même : 401/403, 404 et 429 du rate limiting. |
| X-Content-Type-Options absent (10021) | LOW | ports internes des services | Faux positif, inscrit au registre (non exposés, la gateway ajoute l'en-tête). |
| SQL Injection (40018) | HIGH | request-service, `POST /requests` | Faux positif vérifié à la main (réponses identiques 400 aux deux charges), inscrit au registre. |
| CSP `style-src 'unsafe-inline'` (10055) | MEDIUM | frontend | Risque accepté, inscrit au registre. |
| Sub Resource Integrity absente (90003) | MEDIUM | frontend | Risque accepté, inscrit au registre. |

| Scan | HIGH | MEDIUM | LOW | Barrière |
| --- | --- | --- | --- | --- |
| Premier scan (baseline + API) | 0 | 3 | 7 | Verte |
| Scan final (baseline + API), exceptions appliquées | 0 | 0 | 4 (en-tête sur les ports internes, ignoré sur le staging) | Verte |

## 5. Limites connues

- Les scans d'API ne sont **pas authentifiés** : les routes protégées répondent 401, seules les routes publiques sont réellement testées. Un jeton dédié au staging est une évolution possible.
- Le premier run du job `dast-staging` sur la VM Azure sera joint au ticket dès que le staging (SCRUM-258) et `deploy.yml` existeront.
- `deploy.yml` n'existe pas encore dans le dépôt : le branchement du §2 est à faire dans le ticket de déploiement.
- **Écart (31/12/2026)** : le job `dast-staging` a été écrit pour l'ancien staging Docker Compose (réseau Docker `infra_default`, noms `frontend:8080`, `api-gateway:8080`, runner auto-hébergé). Le staging tourne maintenant dans **K3s**, déployé par Flux (SCRUM-262) : ces noms n'existent plus. Les mesures ZAP de la boucle de feedback (SCRUM-272) sont donc faites sur la **demo** (`dast-demo`, runner GitHub, URL publique HTTPS). Pour scanner le staging : adapter les URL au K3s (Ingress de staging), ou lancer ZAP dans le cluster.
