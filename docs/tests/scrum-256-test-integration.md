# Test d'intégration de bout en bout sur la pile Docker complète [SCRUM-256]

Ce document décrit le test manuel de la pile complète (11 images, 19 conteneurs), ses résultats et les constats ouverts. Il sert de preuve pour SCRUM-256 et de procédure à rejouer avant chaque release.

- **Date :** 25/12/2026
- **Testeuse :** Chaimaa Elgadaoui
- **Version testée :** `main` au commit `c03ec89` (après les PR #147, #148, #153, #155, #156, #157 et #158)
- **Environnement :** Windows 11, Docker Desktop, PowerShell 5, Chrome et Edge
- **Données :** comptes et coordonnées **fictifs** uniquement (`*@bloodlink.test`, téléphone inventé, « Avenue Fictive 1 »)

## 1. Critères d'acceptation et résultat

| Critère | Résultat |
| --- | --- |
| 1. `infra/.env` contient toutes les variables de `infra/.env.example` | ✅ `Compare-Object` sur les noms de variables : aucune différence |
| 2. Tous les services démarrent et s'inscrivent dans Eureka | ✅ 19 conteneurs `Up`, Eureka **8/8 UP** |
| 3. Parcours complet : demande → matching → alerte → réponse → validation → stock, points, éligibilité | ✅ sauf l'**e-mail d'alerte** (constat C-1, ticket séparé) |

**Décision :** SCRUM-256 est clôturé avec C-1 documenté comme constat connu. Le rôle du test était de trouver ce type de bug d'intégration, que les tests unitaires ne voient pas (le donor-service y est simulé).

## 2. Procédure

### 2.1 Préparer un dossier isolé

```powershell
git clone https://github.com/chaimaaelgadaoui/bloodlink.git bloodlink-test
cd bloodlink-test\infra
# .env copié depuis .env.example puis complété ; COMPOSE_PROJECT_NAME=bloodlinktest pour ne pas toucher la pile de développement
Compare-Object (Get-Content .env.example | ForEach-Object { ($_ -split '=')[0] }) (Get-Content .env | ForEach-Object { ($_ -split '=')[0] })
```

`Compare-Object` ne compare que les **noms** des variables : aucune valeur secrète n'est affichée.

### 2.2 Construire et démarrer

Sur une connexion instable, construire les images **une à la fois** (voir `infra/README-docker.md`, section Dépannage), puis :

```powershell
docker compose up -d
docker compose ps        # 19 conteneurs Up
```

Puis ouvrir http://localhost:8761 : 8 applications `UP`.

### 2.3 Administrateur

1. Premier démarrage avec `ADMIN_REINITIALISER_2FA=true` (PR #158) : log `Double authentification de l'administrateur ... reinitialisee`.
2. Remettre `ADMIN_REINITIALISER_2FA=false`, puis `docker compose up -d auth-service`. Le log ne doit plus afficher de réinitialisation.
3. Connexion admin, scan du QR code TOTP.

### 2.4 Centre et donneur

Utiliser **deux navigateurs** (centre dans Edge, donneur dans Chrome) : le jeton est stocké dans le navigateur, une seule session par navigateur.

| Étape | Action | Vérification |
| --- | --- | --- |
| Centre | L'admin crée « Centre de transfusion Test Marrakech » (Marrakech, 31.6295 / -7.9811) | E-mail d'activation dans Mailpit (http://localhost:8025) |
| Activation | Lien d'activation, mot de passe, TOTP | Tableau de bord du centre |
| Donneur | Inscription (O-, 60 kg, Marrakech) | Code de vérification dans Mailpit |
| Demande | Le centre crée une demande A+, 2 poches, Critique | Log matching : `2 donneur(s) retenu(s) sur 2 candidat(s) (rayon 10.0 km)` |
| Notification | — | Log notification-service : `2 donneur(s) a notifier pour la demande 1` ; **aucun e-mail** (C-1) |
| Alerte | Donneur → « Mes alertes » | Alerte visible : « Votre groupe O- peut donner à A+ » |
| Réponse | « Je suis disponible » | Centre → « Réponses des donneurs » : 1 confirmé |
| Validation | Centre → « Valider le don » | « Le don a été validé » |
| Effets de `don-valide` | Stock, fidélité, profil | Stock +1 poche ; **100 points**, niveau BRONZE ; donneur non éligible jusqu'au **19/02/2027** (56 jours) |

### 2.5 Vérifications de sécurité

| Vérification | Commande | Résultat |
| --- | --- | --- |
| Ancienne route `/requests` supprimée (CE-11, #153) | `curl.exe -s -o NUL -w "%{http_code}" http://localhost:8080/requests` | ✅ **404** derrière la gateway |
| request-service non joignable directement | `docker compose port request-service 8082` | Port **non publié** (voir C-11) |
| Téléphone du donneur chiffré en base | `SELECT left(telephone, 40) FROM donneur` dans `donor_db` | ✅ `v1:...` (AES, préfixe = version de la clé) |
| E-mail du donneur | même requête | ⚠️ en clair (C-10) |
| Traçabilité des accès | `\dt` dans `donor_db` | ✅ tables `audit_acces_donneur` et `journal_audit_donneur` |

Les requêtes SQL passent par `docker exec ... psql -U $POSTGRES_USER` : le mot de passe n'est jamais tapé ni affiché.

## 3. Constats

| # | Constat | Gravité | Responsable | Suivi |
| --- | --- | --- | --- | --- |
| C-1 | Le notification-service appelle `GET /internal/donors/{id}/contact`, qui n'existe pas → 404 → `DONNEUR_INTROUVABLE`, sans log. Aucun e-mail d'alerte ni de confirmation de points. Les deux appels utilisent en plus des identifiants différents (profil pour l'alerte, compte pour les points) | 🔴 Haute | Kaoutar | Route `/internal/donors/by-user/{utilisateurId}/contact`, `utilisateurId` dans `/nearby` et `donneurs-trouves` |
| C-2 | `DonValideProducer` publie le groupe de la **demande** : un don O- est compté dans le stock A+ | 🔴 Haute | Chaimaa | Après C-1 (groupe du donneur via `/contact`) |
| C-3 | L'alerte du donneur affichait « #4 » (id du compte du centre) au lieu du nom et de l'adresse : le frontend comparait l'id du compte à l'id de la fiche | 🟠 Moyenne | Chaimaa | ✅ Corrigé par la PR #159 |
| C-4 | Le centre voit « Donneur n°X » sans nom, groupe ni téléphone (`FrontMapper.donneur()` renvoie une valeur provisoire) | 🟠 Moyenne | Chaimaa | Après C-1 |
| C-5 | `SuiviService` relie les donneurs notifiés (id du profil) aux réponses (id du compte) : donneurs en double dans le suivi | 🟠 Moyenne | Chaimaa | Après C-1 (champ `utilisateurId`) |
| C-6 | Aucun `log.warn` quand le contact du donneur est introuvable | 🟠 Moyenne | Sara | — |
| C-7 | Le code de vérification apparaît dans l'**objet** de l'e-mail (visible sur un écran verrouillé) | 🟠 Moyenne | À identifier | — |
| C-8 | Le centre apparaît deux fois dans « Centres près de vous » | 🟡 Basse | À vérifier en base | — |
| C-9 | Les services métier n'ont pas de healthcheck dans le Compose | 🟡 Basse | Chaimaa | Après la soutenance |
| C-10 | L'e-mail du donneur est stocké en clair, et toutes les bases appartiennent au même utilisateur PostgreSQL `bloodlink` | 🟡 Basse | Kaoutar / Chaimaa | Registre des risques |
| C-11 | `docker-compose.full.yml` déclare `ports: !reset` suivi de `127.0.0.1:8082:8082` : `!reset` vide la liste, le port n'est donc **pas** publié et le Swagger du request-service n'est pas joignable, contrairement à `README-docker.md` | 🟡 Basse | Chaimaa | Choisir : `!override` (Swagger local) ou retirer la ligne et la doc |
| C-12 | Avertissements Compose sur les réseaux `bloodlink-*-net` déjà créés par un autre projet | ⚪ Info | — | Sans impact |

À vérifier pendant la relecture de la #159 : l'historique des dons (« Mon profil ») utilise le même affichage `#centreId`.

## 4. Rejouer ce test

Avant une release : reprendre la section 2, puis vérifier que les constats corrigés ne réapparaissent pas (C-1 : e-mail d'alerte dans Mailpit ; C-2 : stock crédité dans le groupe du donneur ; C-3 : nom du centre dans l'alerte).
