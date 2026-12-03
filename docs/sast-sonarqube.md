# Analyse SAST avec SonarQube Cloud [SCRUM-105]

Chaque pull request vers `main` est analysée automatiquement par **SonarQube Cloud** (analyse statique de sécurité, « SAST »). L'outil lit le code **sans l'exécuter** et cherche les failles connues (Top 10 OWASP : injection SQL, secrets, mauvaises configurations…), y compris dans les Dockerfiles et les workflows GitHub Actions. C'est le principe **Shift Left** : la faille est trouvée **avant** la fusion, pas après le déploiement.

- Tableau de bord : https://sonarcloud.io/project/overview?id=chaimaaelgadaoui_bloodlink (accès : demander à Chaimaa de vous inviter dans l'organisation Sonar)
- Workflow : `.github/workflows/sast.yml`
- Configuration de l'analyse : `sonar-project.properties` (racine du dépôt)

## 1. Ce que fait le check « SAST SonarQube »

| Étape | Rôle |
| --- | --- |
| PostgreSQL de test + `infra/init-db.sql` | Les tests qui ont besoin d'une base tournent comme dans `ci.yml` (mot de passe : secret `CI_DB_PASSWORD`) |
| Tests des 10 services + **JaCoCo** | Mesure la couverture Java, **sans modifier les `pom.xml`** (plugin appelé par ses coordonnées). Un test qui échoue ne bloque pas le SAST : c'est le rôle du check `backend` |
| Tests du frontend + **Vitest** | Mesure la couverture TypeScript (`lcov.info`) |
| Analyse SonarQube Cloud | Envoie le code, le bytecode Java et la couverture. Jeton : secret `SONAR_TOKEN` |
| **Barrière de sécurité** | Lit le verdict de Sonar et **échoue seulement si une condition de sécurité échoue** (voir section 2) |
| Rapport | Résumé dans la page du run (onglet *Summary*) + fichiers `rapport-sast` téléchargeables (verdict et liste des alertes, gardés 30 jours) |

Un seul projet Sonar couvre tout le dépôt (monorepo : 10 services Maven indépendants + frontend). Les tests, les fichiers générés (`target/`, `frontend/coverage/`, `routeTree.gen.ts`…) et les fichiers binaires (images, polices) sont exclus de l'analyse du code de l'application.

## 2. Ce qui bloque la fusion (et ce qui ne bloque pas)

| Bloque (check SAST rouge) | Visible dans Sonar, ne bloque pas |
| --- | --- |
| Une **nouvelle vulnérabilité** dans le code de la PR (Security Rating différent de A) | La **couverture de tests** (Sonar way demande 80 % sur le nouveau code) |
| Un **Security Hotspot** non revu dans le code de la PR | La maintenabilité (code smells), les duplications |

**Pourquoi ce choix (décision d'équipe) :** avec le plan gratuit de SonarQube Cloud, la Quality Gate « Sonar way » ne peut pas être modifiée. Bloquer les PR pour la couverture n'aurait rien à voir avec la sécurité et bloquerait l'équipe en plein sprint. Le SAST bloque donc **les failles**, et la couverture reste **mesurée et visible** pour être améliorée.

Conséquence : le commentaire du bot Sonar ou le check « SonarCloud Code Analysis » peuvent afficher **« Quality Gate failed » à cause de la couverture** alors que le check **SAST SonarQube** est vert. C'est normal : seul le check SAST est obligatoire pour fusionner.

Le check échoue aussi si Sonar est injoignable, si le jeton est invalide ou si l'analyse échoue : il ne passe **jamais** au vert sans verdict (« fail closed »).

## 3. Mon check SAST est rouge : que faire ?

1. Ouvrir le run (lien *Details* du check) → onglet **Summary** : le tableau indique la condition en échec.
2. Cliquer sur **« See analysis details on SonarQube Cloud »** dans le commentaire du bot → **Issues** (vulnérabilité) ou **Security Hotspots**.
3. Lire l'onglet **« Why is this an issue? »** de l'alerte, puis :

| Situation | Action |
| --- | --- |
| Vraie faille | La corriger dans la PR, pousser : l'analyse se relance |
| Faux positif (vulnérabilité) | Dans Sonar : *Status* → **False positive**, avec un commentaire qui explique pourquoi |
| Security Hotspot sans danger | Dans Sonar : **Review** → **Safe**, avec la justification |
| Risque accepté en connaissance de cause | **Acknowledged / Accepted**, avec la justification et l'accord de l'équipe |

Ne jamais ignorer une alerte en silence : chaque décision est écrite dans Sonar.

## 4. Règles de sécurité apprises (à appliquer dans tous les workflows)

Ces règles viennent d'alertes réelles trouvées par Sonar pendant la mise en place du SAST :

| Règle | Pourquoi |
| --- | --- |
| Référencer les actions GitHub par **empreinte SHA complète**, avec la version en commentaire : `uses: actions/checkout@<40 caractères> # v7.0.1` | Une étiquette comme `@v4` peut être déplacée vers du code malveillant si le dépôt de l'action est piraté (attaque *supply chain*, ex. `tj-actions/changed-files` en 2025). Une empreinte ne peut pas changer |
| Garder les actions **à jour** (dernière version, toujours épinglée) | Une version en fin de vie ne reçoit plus de correctifs de sécurité |
| `npm ci --ignore-scripts` et `npm install --ignore-scripts` en CI | Empêche l'exécution automatique des scripts d'installation (`postinstall`) des paquets, porte d'entrée classique des paquets piratés (ex. `ua-parser-js` en 2021) |
| Lancer les outils installés (`./node_modules/.bin/vitest`) plutôt que `npx` | `npx` peut télécharger et exécuter une version non vérifiée |
| Permissions minimales (`permissions: contents: read`) et secrets uniquement via `${{ secrets.… }}` | Moindre privilège : un workflow compromis ne peut ni modifier le dépôt ni lire un secret écrit en dur |

## 5. Dépannage

| Symptôme | Cause | Solution |
| --- | --- | --- |
| PR bloquée sur « SAST SonarQube — Expected, waiting for status » | La branche a été créée avant l'ajout de `sast.yml` dans `main` | Bouton **Update branch** de la PR (ou fusionner `main` dans la branche) |
| « Quality Gate failed » dans le commentaire du bot, mais check SAST vert | Condition de couverture ou de maintenabilité (non bloquante) | Rien d'obligatoire ; améliorer les tests si possible |
| Badge « analysis warnings » dans Sonar | Problème de configuration de l'analyse (fichier illisible, bibliothèques manquantes…) | Lire le message, puis le log du scanner (étape « Analyse SonarQube Cloud », *View raw logs*) |
| Check SAST rouge avec « Sonar n'a pas terminé à temps » ou erreur `curl` | Sonar injoignable ou lent | Relancer le job (*Re-run jobs*) ; si ça persiste, vérifier le secret `SONAR_TOKEN` |
