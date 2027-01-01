# Boucle de feedback DevSecOps et indicateurs de sécurité [SCRUM-272]

Détecter ne suffit pas : une alerte que personne ne traite ne protège rien. Cette page décrit comment les alertes de sécurité de BloodLink **deviennent des tâches** du backlog, et comment on **mesure** dans le temps que la sécurité s'améliore.

```
 détecter  ──►  créer une tâche  ──►  corriger ou justifier  ──►  mesurer  ──►  (recommencer)
 ZAP, Dependabot,   issue « securite »     PR « Closes #n », ou        workflow hebdomadaire
 SonarQube, WAF,    (automatique pour ZAP)  exception tracée            « Indicateurs de sécurité »
 Falco, Wazuh
```

## 1. Les indicateurs

Le workflow [`indicateurs-securite.yml`](../.github/workflows/indicateurs-securite.yml) tourne **chaque lundi à 7 h 17 UTC** (après le scan SCA) et à la demande (*Actions > Indicateurs de sécurité > Run workflow*). Il est en **lecture seule** : il ne modifie rien et ne bloque rien. Le résultat est publié dans la page du run (*Summary*) et conservé 90 jours (artefact `indicateurs-securite`, JSON et Markdown).

| Indicateur | Source | Calcul | Objectif |
| --- | --- | --- | --- |
| Alertes Dependabot ouvertes, par gravité | API GitHub (Dependabot alerts) | alertes créées avant la date et pas encore corrigées ni justifiées | 0 CRITICAL, 0 HIGH |
| Alertes Dependabot corrigées / justifiées | API GitHub | `fixed_at` / `dismissed_at` avant la date | chaque alerte fermée est l'un des deux |
| Délai moyen de correction (Dependabot) | API GitHub | moyenne de `fixed_at − created_at` | dans les délais de la politique (§ 4) |
| Vulnérabilités ouvertes (SAST) | SonarQube Cloud, branche `main` | métrique `vulnerabilities` de la dernière analyse avant la date | 0 |
| Security Hotspots | SonarQube Cloud | métrique `security_hotspots` | tous revus |
| Note de sécurité | SonarQube Cloud | `security_rating` (A à E) | A |
| Issues « securite » ouvertes / fermées | API GitHub (issues avec l'étiquette `securite`) | état à la date | pas d'issue ouverte hors délai |
| Délai moyen de traitement des issues | API GitHub | moyenne de `closed_at − created_at` | dans les délais de la politique (§ 4) |

**Avant / maintenant.** Chaque indicateur est donné pour deux dates. L'état « avant » n'est pas une valeur notée à la main : il est **recalculé** à partir des dates de création et de fermeture de chaque alerte (Dependabot, issues) et de l'historique des analyses de SonarQube Cloud. On peut donc mesurer n'importe quelle date passée (champ `date_avant` du lancement manuel).

**Une source illisible** (API en panne, jeton sans le droit) est marquée « non disponible » dans le tableau, avec un avertissement dans le run ; les autres indicateurs restent publiés.

## 2. Valeurs relevées : avant et après

N-22 (SCRUM-283) a corrigé les dépendances vulnérables le **31/12/2026** (PR #240 et #242). Les chiffres de référence sont ceux du workflow : datés, et recalculables par n'importe qui (relancer avec le même `date_avant`).

| Indicateur | Avant (30/12/2026) | Après | Où relever la valeur |
| --- | --- | --- | --- |
| **Vulnérabilités Dependabot** | **17** à 0 h UTC (2 critiques, 9 élevées, 5 moyennes, 1 faible) ; **20** à 23 h 59 UTC (2 critiques, 12 élevées, 5 moyennes, 1 faible) | **0** le 31/12/2026 : 20 corrigées, 3 justifiées (exception jjwt, alertes #16, #17 et #18, § 4 de [gestion-vulnerabilites.md](gestion-vulnerabilites.md)) | workflow « Indicateurs de sécurité », lignes Dependabot |
| Vulnérabilités SonarQube Cloud (branche `main`) | **3** (note de sécurité **D**), 0 Security Hotspot | **0** (note de sécurité **A**), 0 Security Hotspot : #251 corrigée (PR #246), #249 et #250 justifiées ([run du 31/12/2026, 18 h 21 UTC](https://github.com/chaimaaelgadaoui/bloodlink/actions/runs/53016145323)) | workflow « Indicateurs de sécurité », lignes SonarQube Cloud |
| Issues « securite » ouvertes / fermées | 0 / 0 | **0 / 3** : #249 et #250 (*not planned*, justifiées), #251 (corrigée) ; délai moyen de traitement **0,1 jour** ([run du 31/12/2026, 18 h 21 UTC](https://github.com/chaimaaelgadaoui/bloodlink/actions/runs/53016145323)) | workflow « Indicateurs de sécurité » |
| Vérifications obligatoires sur `main` | 8 | 8 (PR #245, 31/12/2026) | *Settings > Rules* (règles de `main`), liste des vérifications requises |
| Alertes ZAP (DAST) | 0 HIGH sur staging (13/12/2026, ancien staging Docker Compose) | **demo** : **0 HIGH, 0 MEDIUM**, 4 LOW, 4 INFO ; barrière verte ; **2 issues créées automatiquement** : #264 corrigée (PR #265), #263 justifiée (PR #266) ([run du 31/12/2026](https://github.com/chaimaaelgadaoui/bloodlink/actions/runs/53055909624)) | résumé du job `dast-demo` ; staging non scanné depuis le passage à K3s (écart, [dast-zap.md](dast-zap.md) § 5) |
| Attaques de test bloquées par le WAF | 2/2 (403) | **2/2 (403)** le 31/12/2026, staging en v1.0.5 (requête normale : 200) | injection SQL et XSS de test → 403 (registre CE-12), alerte Grafana « CE-12 / B-1 » |
| Flux interdits refusés par les NetworkPolicies | 14/14 (intrus dans le namespace) | **14/14** pour l'intrus dans `staging` et **14/14** pour l'intrus dans un autre namespace (`default`), le 31/12/2026 en v1.0.6 : « aucun intrus n'atteint un composant » | `deploy/helm/tester-isolation.sh staging` (SCRUM-261), lancé par Sara |

**La baisse est visible** : 17 à 20 vulnérabilités Dependabot le 30/12 (3 alertes HIGH publiées dans la journée), **0** après N-22 ; 3 vulnérabilités SonarQube Cloud (note D), **0** (note A) le 31/12 après la boucle ci-dessous.

> **NetworkPolicies : « 7/7 entre namespaces ».** Ce chiffre de la description Jira n'a pas pu être retrouvé ni reproduit : le script `tester-isolation.sh` teste toujours **14 cibles** (10 services Java, une route interne, Kafka, PostgreSQL et Redis) pour chacun des deux intrus. On garde donc uniquement les chiffres reproductibles du script (décision du 31/12/2026).

> **Comptage manuel de Jira : 15.** Ce chiffre (2 critiques, 7 élevées, 5 moyennes, 1 faible) vient du message affiché par GitHub lors d'un `git push` le 30/12, sans heure précise. Il n'est pas recalculable ; on garde donc les chiffres du workflow comme référence (décision d'équipe, 31/12/2026).

### La boucle en pratique : les alertes réelles du 31/12/2026 (SonarQube Cloud et ZAP)

Le premier run du workflow a montré **3 vulnérabilités ouvertes sur `main`** (note D), que la barrière SAST ne voyait pas : elle ne juge que le **nouveau code** de chaque PR. Chaque alerte est devenue une issue « securite », puis a été traitée le jour même (délai moyen 0,1 jour). Résultat : **0 vulnérabilité, note A** ([run du 31/12/2026, 18 h 21 UTC](https://github.com/chaimaaelgadaoui/bloodlink/actions/runs/53016145323)).

| Issue | Alerte | Décision | Fermeture |
| --- | --- | --- | --- |
| #249 | CSRF désactivé, `auth-service` `SecurityConfig.java` (High) | **justifiée** : API stateless, aucun cookie de session (registre, révision 31/03/2027) | fermée *not planned* le 31/12 ; « False positive » dans SonarQube Cloud (Chaimaa), avec renvoi au registre |
| #250 | `HmacSHA1`, `auth-service` `TotpService.java` (High) | **justifiée** : TOTP RFC 6238, HMAC non concerné par les collisions (registre, révision 31/03/2027) | fermée *not planned* le 31/12 ; « Accepted » dans SonarQube Cloud (Chaimaa), avec renvoi au registre |
| #251 | `npm ci` sans `--ignore-scripts`, `frontend/Dockerfile` (Medium) | **corrigée** : PR #246 | fermée automatiquement à la fusion de la #246 (`Closes #251`), le 31/12 |
| #263 | ZAP 90004 : COEP, COOP et CORP absents (LOW, demo), **issue créée automatiquement** | **justifiée** : COEP casserait les tuiles OpenStreetMap et Google Fonts ; pas d'isolation cross-origin utilisée (registre, révision 31/03/2027) | fermée *not planned* après la PR #266 |
| #264 | ZAP 10063 : Permissions-Policy absent sur `/assets/*.js` (LOW, demo), **issue créée automatiquement** | **corrigée** : le bloc `/assets/` du Nginx n'héritait pas de l'en-tête | fermée automatiquement à la fusion de la PR #265 (`Closes #264`) |

Les issues #263 et #264 ont été **créées automatiquement** par le scan DAST de la demo (`zap-vers-issues.py`, PR #261), sans intervention humaine : c'est la boucle complète (détecter, créer la tâche, traiter, mesurer).

## 3. Alertes ZAP → issues « securite »

Le scan DAST OWASP ZAP ([dast-zap.md](dast-zap.md), SCRUM-263) écrit un rapport JSON par cible dans le dossier `rapport-dast/`. Le script [`zap-vers-issues.py`](../.github/scripts/zap-vers-issues.py) lit **uniquement ce dossier** (aucun chemin passé en argument) et crée **une issue par alerte**, avec l'étiquette `securite` :

| Situation au scan | Action |
| --- | --- |
| Nouvelle alerte | issue créée : règle ZAP, gravité, CWE, URL, description, correction proposée, délai de correction |
| Alerte déjà suivie par une issue ouverte | rien (**pas de doublon**) |
| Issue fermée comme **corrigée** et alerte revenue | issue **rouverte** avec un commentaire (régression) |
| Issue fermée comme **non planifiée** (*Close as not planned*) | rien : le risque est accepté et justifié |
| Alerte en `IGNORE` dans `.zap/rules.tsv` | rien : exception déjà tracée (même règle que la barrière HIGH) |

**Pas de doublon** : chaque issue contient une empreinte cachée `<!-- zap-empreinte: <règle>:<cible>:<rapport> -->`, retrouvée au scan suivant. Les alertes INFO sont ignorées (seuil `ZAP_RISQUE_MIN`, LOW par défaut).

**Pas de fuite** : l'issue contient la règle, l'URL, la méthode et le paramètre, **jamais** la preuve (*evidence*), les en-têtes ou les cookies vus par ZAP.

**Traiter une issue** (délais du § 4) :
- **corriger** : la PR de correction contient `Closes #<numéro>` ; au scan suivant, l'alerte a disparu ;
- **justifier** (faux positif ou risque accepté) : ligne `IGNORE` dans `.zap/rules.tsv` et au registre de [gestion-vulnerabilites.md](gestion-vulnerabilites.md), dans la même PR, puis *Close as not planned* avec la justification.

**Branchement dans `dast.yml`** (job `dast-demo`, après la barrière, quand la PR #142 est fusionnée) :

```yaml
  dast-demo:
    permissions:
      contents: read
      issues: write          # creer les issues « securite »
    steps:
      # ... scan baseline et barriere ...
      - name: Alertes ZAP vers issues « securite »
        if: always()          # meme si la barriere HIGH echoue : surtout dans ce cas
        env:
          GH_TOKEN: ${{ github.token }}
          CIBLE: demo
          LIEN_RUN: ${{ github.server_url }}/${{ github.repository }}/actions/runs/${{ github.run_id }}
        run: python3 .github/scripts/zap-vers-issues.py >> "$GITHUB_STEP_SUMMARY"
```

Pour vérifier sans rien créer : `SIMULATION=1` affiche les issues qui seraient créées.

## 4. Délais de traitement

Les délais sont ceux de la politique de [gestion-vulnerabilites.md](gestion-vulnerabilites.md), § 1 : **CRITICAL 3 jours, HIGH 7 jours, MEDIUM 30 jours, LOW 90 jours**. Le délai moyen mesuré (Dependabot, issues) se compare à ces valeurs.

## 5. Tableau de bord Grafana « Sécurité »

Décision d'équipe (31/12/2026) :

| Source | Où la voir | État |
| --- | --- | --- |
| **WAF** (attaques bloquées 403 par jour, refus 401, dernières attaques) | Grafana, tableau de bord de [detection.md](detection.md) | en place (Chaimaa) |
| **Falco** (alertes par jour) | Grafana, même tableau de bord | panneau ajouté quand Falco est installé (SCRUM-269) |
| **Wazuh** (alertes de l'agent) | tableau de bord Wazuh, sur sa VM privée ([azure.md](azure.md) § 9) | Wazuh n'envoie pas ses alertes à Loki : on garde son tableau de bord, plutôt que d'ouvrir un flux entre les deux VM |

## 6. Jeton du workflow

Le workflow utilise d'abord le jeton automatique du run (`contents`, `issues` et `security-events` en lecture). Si la ligne Dependabot affiche « non disponible (HTTP 403) », ce jeton ne lit pas les alertes Dependabot : l'administratrice du dépôt ajoute le secret **`INDICATEURS_TOKEN`** :

1. *Settings > Developer settings > Fine-grained tokens > Generate new token* ;
2. **Repository access** : uniquement `chaimaaelgadaoui/bloodlink` ; **expiration** : 90 jours maximum ;
3. **Permissions** en **lecture seule** : *Dependabot alerts*, *Issues*, *Metadata* ;
4. dans le dépôt : *Settings > Secrets and variables > Actions > New repository secret*, nom `INDICATEURS_TOKEN`.

Le jeton n'est jamais affiché ni écrit dans le dépôt ; à son expiration, le run affiche de nouveau « non disponible » pour Dependabot.

**État (31/12/2026)** : `INDICATEURS_TOKEN` créé par Chaimaa (bloodlink seulement, lecture seule : *Dependabot alerts*, *Issues*, *Metadata*), **expire le 31/03/2027** : à renouveler avant cette date.

## 7. Critères d'acceptation

- [x] Au moins **1 issue « securite » créée automatiquement** à partir d'une alerte ZAP, puis **traitée** : scan de la demo du 31/12/2026, #264 (Permissions-Policy, LOW) **corrigée** par la PR #265, #263 (COEP, LOW) **justifiée** (PR #266, registre, révision 31/03/2027).
- [x] Indicateurs mesurés **avant et après N-22** (SCRUM-283) : la baisse des vulnérabilités est visible (§ 2 : Dependabot 17 à 20 → 0).
- [ ] Le tableau Grafana affiche les **attaques bloquées par le WAF** et les **alertes Falco par jour** (§ 5).
- [x] Workflow « Indicateurs de sécurité » fusionné (PR #245), premier run vert, résumé publié.
- [x] Boucle démontrée sur 3 alertes réelles (SonarQube Cloud, issues #249, #250, #251) : 2 justifiées, 1 corrigée, note de sécurité **D → A** le 31/12/2026 (§ 2).
- [x] Cases *à relever* du § 2 complétées (WAF, NetworkPolicies, ZAP sur la demo).
