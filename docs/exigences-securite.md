# Exigences de sécurité de BloodLink [SCRUM-252]

> Statut : **version de travail**, à relire par les 4 membres.
> Ce document correspond aux étapes 4 et 5 du modèle de menaces (`docs/threat-model.md`).

## 1. Exigences rattachées à OWASP ASVS niveau 1

Référentiel : **OWASP ASVS 4.0.3**, niveau 1 (le minimum attendu pour toute application exposée
sur Internet). Chaque exigence est reliée à une **preuve** : un test automatisé, un contrôle de la
CI ou une vérification manuelle décrite dans la PR du ticket.

Quand une exigence dépasse le niveau 1, la colonne « ASVS » l'indique (« N2 ») : on la garde parce
que BloodLink traite des données de santé.

Ce tableau dit **ce qui doit être vrai** à la fin du projet ; il ne dit pas que c'est déjà fait.
Chaque exigence est validée quand sa preuve existe (test qui passe, check au vert, capture dans la PR).

### 1.1 Authentification et sessions

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-01 | Un mot de passe fait au moins 12 caractères ; aucune règle de composition imposée | 2.1.1 | Test unitaire de l'auth-service | SCRUM-61 |
| EX-02 | Après 5 tentatives de connexion rapides depuis la même IP, la 6ᵉ reçoit 429 | 2.2.1 | Test e2e (mode API) | SCRUM-104, SCRUM-255 |
| EX-03 | Un code TOTP n'est valable que pendant sa fenêtre de temps et une seule fois | 2.8.1 | Test unitaire de l'auth-service | SCRUM-61 |
| EX-04 | Un JWT absent, expiré ou à la signature modifiée est refusé (401) par la gateway | 3.5.3 (N2) | Test e2e | SCRUM-255 |

### 1.2 Contrôle d'accès

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-05 | Le contrôle d'accès est fait côté serveur ; un service ignore les en-têtes `X-User-*` envoyés par le client | 4.1.1 | Test e2e : faux en-tête → 401 ou 403 | SCRUM-255, SCRUM-261 |
| EX-06 | Un donneur ne peut lire ni modifier les données d'un autre donneur, ni un centre celles d'un autre centre | 4.2.1 | Test e2e (IDOR) sur chaque route qui reçoit un identifiant | SCRUM-255 |
| EX-07 | Un rôle n'accède qu'à ses routes (donneur ≠ centre ≠ administrateur), côté API et côté frontend | 4.1.3 | Test e2e ; garde de routes du frontend | SCRUM-111, SCRUM-255 |

### 1.3 Validation des entrées et protection contre les injections

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-08 | Toute requête SQL est paramétrée (JPA ou paramètres liés), jamais construite par concaténation | 5.3.4 | Check obligatoire « SAST SonarQube » ; démonstration PR #93 bloquée | SCRUM-105 |
| EX-09 | Aucune donnée n'est injectée dans la page sans échappement (protection XSS) | 5.3.3 | SonarQube ; revue du frontend (aucun `v-html` non nettoyé) | SCRUM-111 |
| EX-10 | Les entrées de l'API sont validées (types, bornes, formats) avant traitement | 5.1.3 | Annotations de validation ; tests unitaires | Chaque service |

### 1.4 Protection des données

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-11 | Les champs sensibles des donneurs sont chiffrés en base (AES) ; les champs laissés en clair sont justifiés | 8.3.4 ; 6.2.1 | Liste des champs dans la PR ; test de lecture directe en base | SCRUM-102 |
| EX-12 | Aucune donnée sensible (mot de passe, jeton, code OTP, donnée de santé) n'apparaît dans les journaux | 7.1.1 | Recherche dans les logs pendant le parcours de démo | SCRUM-109, SCRUM-264 |
| EX-13 | Une erreur renvoie un message générique, sans trace technique | 7.4.1 | Test e2e : réponse d'erreur sans stack trace | Chaque service |
| EX-14 | Chaque accès aux données d'un donneur (profil, éligibilité, documents, recherche, accès refusés) est enregistré dans un journal en ajout seul | 7.1.3 (N2) | Test du donor-service (`AuditAccesAspect`). Aujourd'hui : profil et éligibilité tracés ; documents, recherche et refus prévus | SCRUM-109 |

### 1.5 Communications

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-15 | Tout le trafic des utilisateurs passe en HTTPS (certificat Let's Encrypt), HTTP redirigé, HSTS actif | 9.1.1 ; 14.4.5 | Capture du certificat et des en-têtes en staging | SCRUM-261 |
| EX-16 | Le frontend envoie les en-têtes CSP, `X-Content-Type-Options`, `X-Frame-Options` et `Referrer-Policy` | 14.4.3 ; 14.4.4 ; 14.4.6 ; 14.4.7 | Capture des en-têtes dans la PR | SCRUM-111 |
| EX-17 | CORS n'autorise que l'origine du frontend | 14.5.3 | Test : requête depuis une autre origine refusée | SCRUM-61 |
| EX-23 | L'envoi d'e-mails exige une connexion chiffrée (STARTTLS obligatoire, pas seulement activé) ; les alertes limitent les données de santé au strict nécessaire | 9.2.2 (N2) | Configuration SMTP (`starttls.required=true`) ; relecture du texte des alertes | SCRUM-103 |

### 1.6 Configuration, dépendances et chaîne CI/CD

| ID | Exigence | ASVS | Preuve | Ticket |
| --- | --- | --- | --- | --- |
| EX-18 | Aucun secret dans le code ni dans l'historique Git ; les secrets viennent de l'environnement | 2.10.4 (N2) | Check obligatoire « Détection de secrets » (Gitleaks) | SCRUM-103, SCRUM-110 |
| EX-19 | Aucune dépendance avec une CVE CRITICAL non traitée ; mises à jour de sécurité automatiques | 14.2.1 | Check « Analyse des dépendances » ; Dependabot | SCRUM-108 |
| EX-20 | Les modes de débogage et les endpoints d'administration (Actuator) ne sont pas exposés en staging | 14.3.2 | Test : `/actuator/*` inaccessible depuis Internet | SCRUM-261 |
| EX-21 | Seules des images signées et analysées sont déployées | 10.3.2 | Vérification Cosign dans le pipeline de déploiement | SCRUM-260, SCRUM-262 |
| EX-22 | Aucune modification de `main` sans PR relue et checks de sécurité au vert | Hors ASVS (pratique DevSecOps) | Règles de protection de branche ; CODEOWNERS | SCRUM-254 |

Les numéros ASVS sont ceux de la version 4.0.3. La version 5.0 (2025) a renuméroté les exigences :
si le module demande la 5.0, il faudra faire la correspondance, sans changer les exigences elles-mêmes.

## 2. Données de santé et loi 09-08

### 2.1 Ce que dit la loi

La **loi n° 09-08** (2009) protège les personnes physiques à l'égard du traitement de leurs données
personnelles au Maroc. La **CNDP** (Commission nationale de contrôle de la protection des données à
caractère personnel) veille à son application.

Les points qui concernent BloodLink :

- **Données sensibles** : les données de santé (groupe sanguin, aptitude au don, historique des
  dons) sont des données sensibles. Leur traitement demande une **autorisation préalable** de la
  CNDP, et non une simple déclaration (article 12).
- **Consentement et information** : le donneur donne son consentement et est informé de la
  finalité du traitement, des destinataires et de ses droits (article 5).
- **Droits des personnes** : accès, rectification et opposition.
- **Sécurité du traitement** : le responsable du traitement met en place des mesures techniques
  et organisationnelles adaptées aux risques.
- **Transfert à l'étranger** : héberger les données hors du Maroc (région Azure en Europe, par
  exemple) est un transfert soumis à l'autorisation de la CNDP.

### 2.2 Ce que BloodLink fait

| Obligation | Mesure dans BloodLink | Exigence ou ticket |
| --- | --- | --- |
| Limiter l'accès aux données de santé | Rôles séparés, contrôle IDOR, journal des accès | EX-05 à EX-07, EX-14 |
| Protéger les données stockées | Chiffrement AES des champs sensibles, sauvegardes chiffrées | EX-11, SCRUM-266 |
| Protéger les données en transit | HTTPS de bout en bout côté utilisateur ; TLS obligatoire pour les e-mails | EX-15, EX-23 |
| Ne collecter que le nécessaire | Champs en clair limités à ceux dont le matching a besoin (groupe sanguin, position) | EX-11 |
| Tracer les accès | Journal d'audit des accès (ajout seul garanti par l'API ; couverture complète prévue) | EX-14 |

### 2.3 Limites du projet

BloodLink est un **projet académique** : il n'y a ni vrai donneur ni demande d'autorisation à la
CNDP. Toutes les données de démonstration sont fictives. Pour une mise en production réelle, il
faudrait en plus :

1. déposer une demande d'autorisation préalable auprès de la CNDP ;
2. obtenir l'autorisation de transfert si l'hébergement reste hors du Maroc, ou choisir un
   hébergement au Maroc ;
3. rédiger les mentions d'information et le recueil du consentement dans l'application ;
4. permettre au donneur d'exercer ses droits d'accès, de rectification et d'opposition depuis son
   espace.
