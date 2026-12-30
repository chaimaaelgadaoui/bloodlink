# BloodLink — lancer tout le projet avec Docker [SCRUM-91]

Une seule commande démarre l'infrastructure (PostgreSQL, Kafka, config-server, Eureka, Mailpit), les microservices et la gateway (8 applications inscrites dans Eureka) et le frontend, sur n'importe quel PC qui a **Docker Desktop**. Pas besoin de Java, Maven ni Node.

## 1. Première installation (une seule fois)

1. Installer et démarrer **Docker Desktop** (attendre « Engine running »).
2. Cloner le dépôt, puis aller dans `infra` :
   ```powershell
   cd bloodlink\infra
   Copy-Item .env.example .env
   ```
3. Compléter `infra/.env` (ce fichier est **ignoré par Git** : on n'y met jamais rien qui doive être partagé publiquement) :

| Variable | Obligatoire | Rôle |
| --- | --- | --- |
| `COMPOSE_FILE` | Oui | `docker-compose.yml;docker-compose.full.yml` (sous Linux/Mac, séparer par `:`) |
| `COMPOSE_PROFILES` | Oui | `full,request,matching,center,loyalty,notification` (ajouter `monitoring` pour Prometheus et Grafana) |
| `POSTGRES_PASSWORD` | Oui | Mot de passe du serveur PostgreSQL partagé (auth, donor, request, matching) |
| `CENTER_DB_PASSWORD`, `LOYALTY_DB_PASSWORD`, `NOTIFICATION_DB_PASSWORD` | Oui | Mots de passe des serveurs PostgreSQL dédiés de center, loyalty et notification. Si vides, ces bases redémarrent en boucle (« You must specify POSTGRES_PASSWORD ») |
| `JWT_CLE_PRIVEE` | Oui | Clé **privée** RSA (PKCS#8, Base64) qui signe les jetons (RS256). **auth-service uniquement**. Générée avec `java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env` (jamais affichée) |
| `JWT_CLE_PUBLIQUE` | Oui | Clé **publique** correspondante (X.509, Base64) : la gateway et le request-service vérifient les jetons avec elle. Générée par la même commande |
| `TOTP_CLE_CHIFFREMENT` | Oui | Clé AES-256 (32 octets en Base64) qui chiffre les secrets de double authentification dans `auth_db`. **Ne jamais la changer** une fois des comptes configurés (voir section 4) |
| `TOTP_OBLIGATOIRE` | Non | `true` par défaut : connexion toujours avec une application d'authentification. `false` : application facultative, code par e-mail pour les autres |
| `GRAFANA_ADMIN_PASSWORD` | Avec `monitoring` | Mot de passe de l'administrateur Grafana |
| `OTP_CODE_FIXE` | Non | Code de connexion par e-mail fixe (par ex. `246810`), utile seulement si `TOTP_OBLIGATOIRE=false` ; exige aussi `OTP_CODE_FIXE_AUTORISE=true`, sinon l'auth-service refuse de démarrer ; **vide en production** |
| `REQUEST_SPRING_PROFILES` | Non | `demo` pour activer le bouton « Lancer la démo » (SCRUM-93) |
| `MAIL_HOST`, `MAIL_PORT` | Non | Par défaut (vides), les e-mails vont dans **Mailpit**. Pour de vrais envois : voir section 1 bis |

Ces mots de passe sont **locaux** : ils protègent des bases qui n'existent que sur votre PC. Chacun peut donc choisir les siens, sans rien partager. Pour les générer sans les afficher (à faire une seule fois, sur un `.env` neuf) :
```powershell
foreach ($k in "POSTGRES_PASSWORD", "CENTER_DB_PASSWORD", "LOYALTY_DB_PASSWORD", "NOTIFICATION_DB_PASSWORD") {
  if (-not (Select-String -Path .env -Pattern "^$k=.+" -Quiet)) {
    $o = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($o)
    $v = [Convert]::ToBase64String($o)
    # Mots de passe de base : sans + / = (genants dans une URL) (cles des jetons : java auth-service/src/main/java/com/bloodlink/auth/outils/GenererClesJwt.java infra/.env)
    $v = $v -replace '[+/=]', ''
    $l = @(Get-Content .env | Where-Object { $_ -notmatch "^$k=" }) + "$k=$v"
    $l | Set-Content .env -Encoding utf8
  }
}
# Clé TOTP : exactement 32 octets
if (-not (Select-String -Path .env -Pattern "^TOTP_CLE_CHIFFREMENT=.+" -Quiet)) {
  $o = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($o)
  Add-Content .env "`r`nTOTP_CLE_CHIFFREMENT=$([Convert]::ToBase64String($o))"
}
```
⚠️ Ne jamais changer `POSTGRES_PASSWORD` sur un PC dont la base existe déjà : la base garde le mot de passe de sa création.

## 1 bis. Recevoir les e-mails dans une vraie boîte Gmail (facultatif)

Le code ne change pas : l'auth-service envoie toujours ses e-mails en SMTP, seul le serveur change (Mailpit par défaut, Gmail en option).

| | Mailpit (défaut) | Gmail |
| --- | --- | --- |
| Où arrivent les e-mails | http://localhost:8025, aucune vraie boîte | Boîte réelle du destinataire |
| Adresses fictives (`...@bloodlink.ma`) | Oui | Non : elles n'existent pas, l'e-mail est perdu |
| Besoin d'Internet / d'un secret | Non | Oui : mot de passe d'application du compte projet |

Pour passer à Gmail, depuis `infra` (le mot de passe d'application est demandé à l'équipe en privé ; il ne s'affiche pas pendant la saisie) :
```powershell
$adr = Read-Host "Adresse Gmail du projet"
$sec = Read-Host "Mot de passe d'application (16 lettres)" -AsSecureString
$mdp = ([Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec))) -replace "\s", ""
$t = Get-Content .env -Raw
foreach ($kv in @(@("GMAIL_ADRESSE",$adr), @("GMAIL_MOT_DE_PASSE_APP",$mdp), @("MAIL_HOST","smtp.gmail.com"), @("MAIL_PORT","587"))) { if ($t -match "(?m)^$($kv[0])=") { $t = $t -replace "(?m)^$($kv[0])=.*$", "$($kv[0])=$($kv[1])" } else { $t = $t.TrimEnd() + "`r`n$($kv[0])=$($kv[1])`r`n" } }
Set-Content .env $t -NoNewline; Remove-Variable mdp, sec
docker compose up -d --force-recreate auth-service
```
Se connecter ensuite avec un compte inscrit avec une **vraie** adresse. Pour revenir à Mailpit : vider `MAIL_HOST` et `MAIL_PORT` dans `.env`, puis relancer la dernière commande.

## 2. Lancer

```powershell
cd bloodlink\infra
docker compose up -d
```

La première fois, les images sont construites : compter 15 à 30 minutes. Ensuite, le démarrage prend environ 2 à 3 minutes.

**Ordre de démarrage** (géré automatiquement par `depends_on` + `condition: service_healthy`) : PostgreSQL et Kafka → config-server → eureka-server → services métier → api-gateway → frontend.

Vérifier que tout est prêt :
```powershell
docker compose ps
```
Tous les services doivent être `Up`, et ceux qui ont un contrôle de santé `(healthy)`.

## 3. Adresses utiles

| Adresse | Contenu |
| --- | --- |
| http://localhost:5173 | **Application Idammen** (frontend) |
| http://localhost:8080 | API Gateway (point d'entrée unique de l'API) |
| http://localhost:8761 | Tableau de bord **Eureka** : tous les services doivent y être `UP` |
| http://localhost:8025 | **Mailpit** : tous les e-mails envoyés (codes d'activation du compte, alertes ; codes de connexion seulement si `TOTP_OBLIGATOIRE=false`) |
| http://localhost:8090 | **Kafka UI** : topics `demande-creee`, `donneurs-trouves`, `don-valide`, `points-credites` |
| http://localhost:8082/swagger-ui.html | Swagger du request-service (depuis ce PC uniquement) — **actuellement non joignable**, voir le constat C-11 de [docs/tests/scrum-256-test-integration.md](../docs/tests/scrum-256-test-integration.md) |
| http://localhost:3000 | Grafana (profil `monitoring`) |

Les autres microservices **ne sont pas joignables depuis le PC** : ils ne parlent qu'à travers la gateway, sur le réseau Docker interne. C'est volontaire (sécurité).

## 4. Connexion et comptes de démo

**Inscription** : le code d'activation du compte arrive par e-mail (Mailpit, ou Gmail si configuré).

**Connexion** (double authentification, `TOTP_OBLIGATOIRE=true`) :
1. Installer **Google Authenticator** ou **Microsoft Authenticator** sur son téléphone.
2. À la **première** connexion d'un compte, un QR code s'affiche : le scanner, puis taper le code à 6 chiffres.
3. Noter les **10 codes de secours** affichés une seule fois : chacun permet une connexion sans le téléphone.
4. Aux connexions suivantes : seulement le code de l'application, aucun e-mail.

La double authentification se gère ensuite dans **Sécurité** (espace donneur ou centre).

> À compléter quand le script de données de démo (SCRUM-91) sera en place. En attendant, créer un compte avec « Devenir donneur ».

| Rôle | E-mail |
| --- | --- |
| Centre | `centre@bloodlink.ma` |
| Donneur | `donneur@bloodlink.ma` |

Les mots de passe des comptes de démo sont communiqués par l'équipe. Ces adresses sont fictives : avec Gmail (section 1 bis), leurs e-mails n'arrivent nulle part.

## 5. Commandes courantes

| Besoin | Commande |
| --- | --- |
| Voir l'état | `docker compose ps` |
| Lire les journaux d'un service | `docker compose logs -f auth-service` |
| Redémarrer un service | `docker compose restart donor-service` |
| Reconstruire après un `git pull` | `docker compose up -d --build` |
| Tout arrêter (les données restent) | `docker compose down` |
| Tout effacer, y compris les bases | `docker compose down -v` ⚠️ |

## 6. Deux modes de lancement

| Mode | Fichiers | Pour qui |
| --- | --- | --- |
| **Complet** (ce guide) | `docker-compose.yml` + `docker-compose.full.yml` | Démo, professeur, nouveau membre |
| **Hybride** | `docker-compose.yml` seul, avec ses profils | Développement : on lance son propre service avec `mvnw spring-boot:run` et le reste dans Docker |

`docker-compose.full.yml` est une **surcharge** : il ajoute les services manquants et remplace les réglages du mode hybride (Eureka sur le PC, `localhost`) par les noms des conteneurs. Le fichier de base n'est pas modifié.

## 7. Dépannage

| Symptôme | Cause probable | Solution |
| --- | --- | --- |
| `required variable ... is missing a value` | Variable obligatoire absente de `infra/.env` | La définir (section 1) |
| `port is already allocated` | Un service tourne déjà sur le PC (ex. `mvnw spring-boot:run`) | L'arrêter, puis relancer |
| Un service reste `unhealthy` | Erreur au démarrage | `docker compose logs <service>` : lire la dernière ligne `Caused by` |
| Aucun e-mail | Normal avec Mailpit | Ouvrir http://localhost:8025 |
| Le code de connexion est **toujours le même** alors que `OTP_CODE_FIXE` est vide dans `.env` | Une variable `OTP_CODE_FIXE` traîne dans la fenêtre PowerShell : Compose donne la priorité aux variables de la fenêtre sur `.env` | `Remove-Item Env:OTP_CODE_FIXE` puis `docker compose up -d --force-recreate auth-service`. Vérifier avec `docker compose config auth-service \| Select-String OTP` |
| Un réglage modifié dans `.env` n'est pas pris en compte | Le conteneur a été créé avec l'ancienne valeur | `docker compose up -d --force-recreate <service>` |
| Gmail : `535 Authentication failed` dans les logs de l'auth-service | Mot de passe d'application invalide ou révoqué | En demander un nouveau à l'équipe (section 1 bis) |
| Le QR code ne s'affiche pas (erreur 401) | Image de la gateway antérieure à la double authentification | `docker compose up -d --build api-gateway` |
| Plus personne ne peut se connecter après un changement de `TOTP_CLE_CHIFFREMENT` | Les secrets TOTP en base ne peuvent plus être déchiffrés | Remettre l'ancienne clé. Sinon, et seulement pour des données de développement : `docker compose down -v` (⚠️ efface toutes les bases) puis relancer |
| Eureka n'affiche pas les 8 applications | Les services s'inscrivent 30 à 60 s après leur démarrage | Attendre puis rafraîchir http://localhost:8761 |
| Le frontend affiche une erreur réseau | Gateway pas encore prête | Attendre `api-gateway (healthy)` dans `docker compose ps` |
| Construction : `SSL peer shut down` ou `Premature end of Content-Length` | Plusieurs images téléchargent leurs dépendances en même temps sur une connexion instable | Construire une image à la fois : `foreach ($s in "config-server","eureka-server","api-gateway","auth-service","donor-service","center-service","request-service","matching-service","notification-service","loyalty-service","frontend") { docker compose build $s }`, puis relancer celle qui a échoué |
| Le centre est déconnecté quand le donneur se connecte | Le jeton est stocké dans le navigateur : une seule session par navigateur | Utiliser deux navigateurs (ou une fenêtre de navigation privée) |
| L'administrateur a perdu son application TOTP | Secret TOTP inutilisable | `ADMIN_REINITIALISER_2FA=true` dans `.env`, `docker compose up -d auth-service`, se reconnecter et scanner le nouveau QR code, puis **remettre `false`** et relancer l'auth-service (sinon la 2FA est effacée à chaque redémarrage) |
