# Politique de gestion des vulnérabilités et des exceptions [SCRUM-253]

Détecter ne suffit pas : chaque vulnérabilité trouvée est **corrigée** ou **acceptée de façon tracée**. Une alerte justifiée ne doit jamais se confondre avec une alerte oubliée.

Cette politique couvre les alertes de **SonarQube Cloud** (SAST), **OWASP ZAP** (DAST), **Trivy** (SCA), **Gitleaks** (secrets), et les signalements faits par une personne (voir [SECURITY.md](../SECURITY.md)).

## 1. Délais de correction

Le délai part du jour où l'alerte apparaît (PR, run sur `main` ou signalement).

| Gravité | Délai maximal | Effet sur la livraison |
| --- | --- | --- |
| **CRITICAL** | 3 jours | Bloque la fusion et la Release |
| **HIGH** | 7 jours | À traiter avant la Release |
| **MEDIUM** | 30 jours | Planifiée dans un sprint |
| **LOW** | 90 jours | Corrigée à l'occasion d'une mise à jour |

- Un **secret exposé** est toujours traité comme CRITICAL : on le **révoque et on le remplace immédiatement**. Le retirer du code ne suffit pas, il reste dans l'historique Git.
- SonarQube utilise ses propres niveaux : *Blocker* = CRITICAL, *High* = HIGH, *Medium* = MEDIUM, *Low* et *Info* = LOW. Un **Security Hotspot** doit être revu avant la fusion.
- La personne qui ouvre la PR traite les alertes de sa PR. Une alerte apparue sur `main` est prise en charge par la responsable du service concerné.
- Si le délai ne peut pas être tenu, il faut ouvrir une exception (section 2).

## 2. Accepter un risque

On n'accepte un risque que si la correction est impossible ou pas encore disponible, ou si la faille n'est pas exploitable dans BloodLink.

Quelle que soit la gravité, un risque est accepté par **2 personnes** : la **responsable du service** concerné **et Chaimaa** (administratrice du dépôt). Si Chaimaa est elle-même la responsable du service, la seconde personne est un autre membre de l'équipe.

| Gravité | Durée maximale de l'acceptation |
| --- | --- |
| CRITICAL | 30 jours |
| HIGH | 90 jours |
| MEDIUM, LOW | 180 jours |

Procédure :

1. Décrire dans la PR l'alerte, la raison de l'acceptation et ce qui limite le risque.
2. Ajouter l'exception dans l'outil (section 3) **et** dans le registre (section 4), dans la même PR.
3. Indiquer une **date de révision** (obligatoire).
4. Faire approuver la PR par les deux personnes prévues ci-dessus.

À la date de révision, on corrige, ou on renouvelle l'exception avec une nouvelle justification. Une exception expirée est considérée comme une alerte non traitée.

**Jamais acceptable :** un vrai secret exposé ; la désactivation d'un outil ou d'un check pour faire passer une PR ; une exception globale (tout un dossier, toute une gravité).

## 3. Faux positifs, outil par outil

Un faux positif est une alerte qui ne correspond à aucune faille réelle. Ce n'est pas un risque accepté : les durées de la section 2 ne s'appliquent pas. Il est justifié, approuvé à la relecture de la PR, inscrit au registre, et **revu au plus tard au bout de 180 jours**, quelle que soit la gravité annoncée.

| Outil | Comment faire |
| --- | --- |
| **SonarQube Cloud** | Dans Sonar : *Status* → **False positive** (vulnérabilité) ou **Review** → **Safe** (hotspot), avec un commentaire. Voir [sast-sonarqube.md](sast-sonarqube.md). |
| **Trivy** | Ajouter l'identifiant CVE dans `.trivyignore`, avec au-dessus un commentaire : justification et date de révision. |
| **OWASP Dependency-Check** | Ajouter un bloc `<suppress>` **limité à un composant précis** dans `.dependency-check-suppressions.xml`, avec une note. |
| **OWASP ZAP** (DAST) | Ajouter une ligne `IGNORE` dans `.zap/rules.tsv`, avec au-dessus un commentaire : justification et date de révision. Voir [dast-zap.md](dast-zap.md). |
| **Gitleaks** | Ajouter l'empreinte (*fingerprint*) de l'alerte dans un fichier `.gitleaksignore`, avec un commentaire. Uniquement pour une valeur qui n'est **pas** un secret (exemple, donnée de test). |
| **Dependabot** | Dans GitHub : *Security* → *Dependabot* → l'alerte → **Dismiss** (*Vulnerable code is not actually used* ou *Risk is tolerable*), avec un commentaire qui renvoie au registre. |

## 4. Registre unique des exceptions

Toute exception est inscrite ici. Une exception présente dans un outil mais absente du registre est refusée à la relecture.

| Outil | Alerte | Fichier / composant | Justification | Acceptée par | Date de révision |
| --- | --- | --- | --- | --- | --- |
| Dependency-Check | CVE d'XStream (CPE `xstream:xstream`) | `mxparser` 1.2.2 (via `eureka-client`) | Faux positif : confusion de version entre `mxparser` 1.2.2 et XStream. Le projet utilise XStream 1.4.21, analysé normalement. | À confirmer | 2027-03-01 |
| Dependency-Check | CVE-2026-53914 | `kotlin-stdlib` (matching-service) | Non applicable : la faille concerne les outils de build Kotlin, pas la bibliothèque d'exécution. Aucun build Kotlin dans le projet. | À confirmer | 2027-03-01 |
| OWASP ZAP | 40018 SQL Injection (HIGH) | request-service, `POST /requests`, paramètre `groupeSanguin` | Faux positif : les charges `AND 1=1` et `AND 1=2` reçoivent la même réponse 400 (énumération fermée, refusée avant tout accès à la base), aucune requête SQL construite avec une chaîne. Route interne, non routée par la gateway. | Soukaina BACHIR, relecture de la PR | 2027-06-01 |
| OWASP ZAP | 10055 CSP `style-src 'unsafe-inline'` (MEDIUM) | frontend | Risque accepté : styles en ligne des graphiques et de Leaflet ; `script-src 'self'` sans script en ligne. | Soukaina BACHIR, relecture de la PR | 2027-06-01 |
| OWASP ZAP | 90003 Sub Resource Integrity absente (MEDIUM) | frontend, feuille Google Fonts | Risque accepté : CSS généré par Google selon le navigateur, empreinte variable ; CSP limitée à `fonts.googleapis.com` et `fonts.gstatic.com`. | Soukaina BACHIR, relecture de la PR | 2027-06-01 |
| OWASP ZAP | 10021 X-Content-Type-Options absent (LOW) | ports internes des services | Faux positif pour un navigateur : la gateway ajoute `nosniff` à toutes ses réponses ; les services ne sont joignables que sur le réseau interne. | Soukaina BACHIR, relecture de la PR | 2027-06-01 |
| OWASP ZAP | 90004 Cross-Origin-Embedder-Policy / Opener-Policy / Resource-Policy absents (LOW), issue #263 | frontend (Nginx), demo | Risque accepté : COEP `require-corp` bloquerait les tuiles OpenStreetMap de la carte et Google Fonts (sans en-tête CORP) ; ces en-têtes ne servent qu'à l'isolation cross-origin (`SharedArrayBuffer`, `crossOriginIsolated`), que le frontend n'utilise pas ; CSP stricte en place. | Soukaina, Chaimaa (31/12/2026) | 2027-03-31 |
| Trivy | AZU-0047 | `infra/terraform/reseau.tf` (règle web) | Application web publique : seuls les ports 80 et 443 sont ouverts à Internet. SSH et API K3s jamais ouverts à Internet. | Chaimaa, Sara | 2027-01-15 |
| Revue SCRUM-261 | Critère 5 : staging répond sur Internet (`staging.<IP>.nip.io`, ports 80 et 443) | Ingress de staging, `docs/https.md` (« Écart accepté au critère 5 ») | Risque accepté : une seule adresse publique, et les tests après déploiement (`STAGING_URL`) joignent staging par cette adresse. Staging ne contient aucune donnée réelle, ses secrets sont propres, il est protégé par les NetworkPolicy et le WAF (N-24). | Chaimaa, Sara (31/12/2026) | 2027-01-24 |
| SonarQube Cloud | terraform:S6329 (adresse IP publique) | `infra/terraform/vm.tf` (VM BloodLink) | Application web publique : l'adresse est nécessaire, le NSG n'ouvre que 80 et 443. Acceptée dans SonarQube Cloud le 16/12/2026. | Sara, Chaimaa | 2027-01-15 |
| Dependabot | CVE-2026-142242 (JWE : décompression sans limite), alertes #16, #17, #18 | `jjwt-impl` 0.12.6 (api-gateway, auth-service, request-service) | Non exploitable : BloodLink n'utilise que des jetons **signés** (`parseSignedClaims`, `verifyWith(clé publique RS256)`) ; aucune clé de déchiffrement n'est configurée, donc un JWE est refusé avant toute décompression. Aucune version corrigée publiée (faille jusqu'à 0.13.0) : mise à jour dès sa sortie. | Chaimaa, Kaoutar | 2027-03-31 |
| SonarQube Cloud | Désactivation de la protection CSRF de Spring Security (High), issue #249 | `auth-service/.../config/SecurityConfig.java` ligne 23 | Faux positif dans notre contexte : API **stateless** (`SessionCreationPolicy.STATELESS`), sans formulaire de login ni cookie de session ; le JWT est envoyé dans l'en-tête `Authorization`, que le navigateur n'ajoute jamais tout seul. Aucun cookie posé par auth-service ni par la gateway (vérifié par Chaimaa le 31/12/2026). À revoir si un cookie de session est ajouté. | Kaoutar, Chaimaa (31/12/2026), relu par Sara | 2027-03-31 |
| SonarQube Cloud | Algorithme de hachage faible : `HmacSHA1` (High), issue #250 | `auth-service/.../service/TotpService.java` ligne 81 | Code TOTP de la double authentification (RFC 6238) : HMAC-SHA1 est l'algorithme imposé par les applications d'authentification. Les attaques connues contre SHA-1 (collisions) ne s'appliquent pas à HMAC. SHA-1 n'est utilisé nulle part ailleurs dans le code (vérifié le 31/12/2026). | Kaoutar, Chaimaa (31/12/2026), relu par Sara | 2027-03-31 |
| Trivy (`trivy image`, images tierces) | CVE-2026-111108 | `apache/kafka:3.8.0` (`kafka-clients` et `kafka_2.13` 3.8.0), correctif 4.2.2 ou 4.3.2 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2026-111115 | `apache/kafka:3.8.0` (`kafka-clients` et `kafka_2.13` 3.8.0), correctif 4.2.2 ou 4.3.2 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2026-75595 | `apache/kafka:3.8.0` (`netty-handler` 4.1.110), correctif 4.1.137 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2026-31789 | `apache/kafka:3.8.0` (`libcrypto3` et `libssl3` (OpenSSL) 3.3.1-r3), correctif 3.3.7-r0 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2024-45491 | `apache/kafka:3.8.0` (`libexpat` 2.6.2), correctif 2.6.3-r0 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2024-45492 | `apache/kafka:3.8.0` (`libexpat` 2.6.2), correctif 2.6.3-r0 | Risque accepté jusqu'à une montée de version planifiée (3.8.0 vers 4.x, trop risquée avant le rendu) : Kafka n'est joignable que depuis nos services (NetworkPolicy ; 14/14 accès refusés depuis un intrus dans `staging`, 14/14 depuis `default`) et jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2025-68121 | `postgres:16.16` (binaire `gosu`, Go `stdlib` v1.24.6), correctif Go 1.24.13 | Risque accepté : `gosu` ne tourne qu'au démarrage du conteneur (pour passer en non-root) et ne reçoit aucune connexion ; aucun correctif dans la dernière image 16.x. PostgreSQL n'est joignable que depuis nos services (NetworkPolicy, 14/14 refusés), jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, images tierces) | CVE-2026-6653 | `postgres:16.16` (`libxml2` 2.12.7 de Debian) | Risque accepté : aucun correctif publié, et `libxml2` n'est utilisé que si une requête SQL appelle les fonctions XML, ce que nos services ne font pas. PostgreSQL n'est joignable que depuis nos services (NetworkPolicy, 14/14 refusés), jamais depuis Internet. | Chaimaa, Sara (01/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 3 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-api-gateway` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; seul le trafic filtré par le WAF atteint la passerelle, et les NetworkPolicy (14/14 refusées) l'isolent des autres pods. | Kaoutar, Chaimaa (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 7 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-auth-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Kaoutar, Chaimaa (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 6 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-center-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 2 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-config-server` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Kaoutar, Chaimaa (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 6 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-donor-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Kaoutar, Chaimaa (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 3 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-eureka-server` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Kaoutar, Chaimaa (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 6 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-loyalty-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 6 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-matching-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Kaoutar (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 6 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-notification-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 7 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `bloodlink-request-service` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Kaoutar (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 57 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `apache/kafka:3.8.0` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 56 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `postgres:16.16 / postgres:16` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 1 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `axllent/mailpit:v1.35.1` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy image`, HIGH) | 5 CVE HIGH, liste dans [l'annexe](annexe-exceptions-high.md) | `redis:7.4-alpine` (staging v1.0.7) | Mise à jour reportée après le rendu (trop risquée avant la démo) ; service isolé par les NetworkPolicy (14/14 refusées), non joignable depuis Internet. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |
| Trivy (`trivy k8s`, HIGH) | 6 règles de configuration HIGH (KSV-0014, KSV-0024, KSV-0118), liste dans [l'annexe](annexe-exceptions-high.md) | `kube-system` : svclb-traefik, coredns, local-path-provisioner, metrics-server (composants K3s) | Composants fournis par K3s, hors de notre code ; correctif reporté après le rendu ; NetworkPolicy en place dans nos namespaces. | Chaimaa, Sara (02/01/2027) | 2027-01-24 |

`.trivyignore` est vide : l'exception Trivy sur Terraform est un commentaire `#trivy:ignore` placé sur la seule règle concernée. Aucune exception à ce jour pour Gitleaks. Les décisions déjà prises dans SonarQube Cloud sont à reporter ici.

## 5. Revue

- Le registre est relu à chaque fin de sprint et avant chaque Release.
- Cette politique est relue par les 4 membres :

- [ ] Chaimaa
- [ ] Kaoutar
- [ ] Sara
- [ ] Soukaina
