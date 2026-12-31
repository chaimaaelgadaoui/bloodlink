# Politique de gestion des vulnérabilités et des exceptions [SCRUM-253]

Détecter ne suffit pas : chaque vulnérabilité trouvée est **corrigée** ou **acceptée de façon tracée**. Une alerte justifiée ne doit jamais se confondre avec une alerte oubliée.

Cette politique couvre les alertes de **SonarQube Cloud** (SAST), **Trivy** (SCA), **Gitleaks** (secrets), et les signalements faits par une personne (voir [SECURITY.md](../SECURITY.md)).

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
| **Gitleaks** | Ajouter l'empreinte (*fingerprint*) de l'alerte dans un fichier `.gitleaksignore`, avec un commentaire. Uniquement pour une valeur qui n'est **pas** un secret (exemple, donnée de test). |
| **Dependabot** | Dans GitHub : *Security* → *Dependabot* → l'alerte → **Dismiss** (*Vulnerable code is not actually used* ou *Risk is tolerable*), avec un commentaire qui renvoie au registre. |

## 4. Registre unique des exceptions

Toute exception est inscrite ici. Une exception présente dans un outil mais absente du registre est refusée à la relecture.

| Outil | Alerte | Fichier / composant | Justification | Acceptée par | Date de révision |
| --- | --- | --- | --- | --- | --- |
| Dependency-Check | CVE d'XStream (CPE `xstream:xstream`) | `mxparser` 1.2.2 (via `eureka-client`) | Faux positif : confusion de version entre `mxparser` 1.2.2 et XStream. Le projet utilise XStream 1.4.21, analysé normalement. | À confirmer | 2027-03-01 |
| Dependency-Check | CVE-2026-53914 | `kotlin-stdlib` (matching-service) | Non applicable : la faille concerne les outils de build Kotlin, pas la bibliothèque d'exécution. Aucun build Kotlin dans le projet. | À confirmer | 2027-03-01 |
| Trivy | AZU-0047 | `infra/terraform/reseau.tf` (règle web) | Application web publique : seuls les ports 80 et 443 sont ouverts à Internet. SSH et API K3s jamais ouverts à Internet. | Chaimaa, Sara | 2027-01-15 |
| SonarQube Cloud | terraform:S6329 (adresse IP publique) | `infra/terraform/vm.tf` (VM BloodLink) | Application web publique : l'adresse est nécessaire, le NSG n'ouvre que 80 et 443. Acceptée dans SonarQube Cloud le 16/12/2026. | Sara, Chaimaa | 2027-01-15 |
| Dependabot | CVE-2026-142242 (JWE : décompression sans limite), alertes #16, #17, #18 | `jjwt-impl` 0.12.6 (api-gateway, auth-service, request-service) | Non exploitable : BloodLink n'utilise que des jetons **signés** (`parseSignedClaims`, `verifyWith(clé publique RS256)`) ; aucune clé de déchiffrement n'est configurée, donc un JWE est refusé avant toute décompression. Aucune version corrigée publiée (faille jusqu'à 0.13.0) : mise à jour dès sa sortie. | Chaimaa, Kaoutar (à approuver) | 2027-03-31 |
| SonarQube Cloud | « Make sure disabling Spring Security's CSRF protection is safe » (issue #249) | `auth-service/.../config/SecurityConfig.java` (ligne 23) | Justifié : API sans session, authentifiée par un jeton JWT dans l'en-tête `Authorization` (`SessionCreationPolicy.STATELESS`, `formLogin` et `httpBasic` désactivés, aucun cookie d'authentification). Sans cookie envoyé automatiquement par le navigateur, une attaque CSRF n'est pas possible. À revoir si une authentification par cookie est un jour introduite. À marquer *Accepted* dans SonarQube Cloud. | Chaimaa, Sara | 2027-03-31 |
| SonarQube Cloud | « Make sure this weak hash algorithm is not used in a sensitive context » (issue #250) | `auth-service/.../service/TotpService.java` (ligne 81) | Justifié : HMAC-SHA1 est imposé par la norme TOTP (RFC 6238, RFC 4226) et par les applications d'authentification (Google Authenticator, etc.). La faiblesse connue de SHA-1 concerne les collisions, pas son usage en HMAC. N'est utilisé que pour le code à usage unique. À marquer *Accepted* dans SonarQube Cloud. | Chaimaa, Sara | 2027-03-31 |

`.trivyignore` est vide : l'exception Trivy sur Terraform est un commentaire `#trivy:ignore` placé sur la seule règle concernée. Aucune exception à ce jour pour Gitleaks. Les décisions déjà prises dans SonarQube Cloud sont à reporter ici.

## 5. Revue

- Le registre est relu à chaque fin de sprint et avant chaque Release.
- Cette politique est relue par les 4 membres :

- [ ] Chaimaa
- [ ] Kaoutar
- [ ] Sara
- [ ] Soukaina
