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

Variables du dépôt : `DAST_RESEAU_DOCKER` (défaut `infra_default`), `DAST_URL_FRONTEND`, `DAST_URL_GATEWAY`, `DEMO_URL`, `ZAP_IMAGE` (pour figer une version de ZAP).

## 3. Faux positifs (politique N-2)

Suivre la [politique de gestion des vulnérabilités](gestion-vulnerabilites.md) : ajouter une ligne dans `.zap/rules.tsv`

```
<id de règle ZAP>	IGNORE	<regex d'URL optionnelle>
```

avec au-dessus un commentaire (justification, date de révision ≤ 180 jours), **et** la même ligne dans le registre de la politique, dans la même PR. Jamais d'exception sur une gravité entière.

## 4. Limites connues

- Les scans d'API ne sont **pas authentifiés** : les routes protégées répondent 401, seules les routes publiques sont réellement testées. Un jeton dédié au staging est une évolution possible.
- Le premier scan sur le staging réel (critère 8 : alertes corrigées ou justifiées) reste à exécuter et à joindre au ticket.
- `deploy.yml` n'existe pas encore dans le dépôt : le branchement du §2 est à faire dans le ticket de déploiement.
