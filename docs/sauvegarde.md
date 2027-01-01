# Sauvegarde chiffrée et restauration des bases de données [SCRUM-266]

> Statut (1er janvier 2027) : déployé sur **staging** en v1.0.6. Essai manuel réussi (6 bases sauvegardées,
> chiffrées et envoyées), restauration de `auth_db` prouvée dans une base de test (section 6). Le RTO mesuré
> ne vaut que pour une très petite base ; il reste des points ouverts en section 8.

## 1. Principe

```
PostgreSQL ──pg_dump──▶ age (clé PUBLIQUE) ──▶ fichier .age ──HTTPS + jeton SAS──▶ Blob Azure privé
   (chaque base)         chiffrement dans le pod                 écriture seule        rotation à 7 jours
```

- Un **CronJob** Kubernetes (`sauvegarde`) tourne chaque jour à 2 h (heure du Maroc) et sauvegarde **chaque base**
  (6 bases : `auth_db`, `donor_db`, `request_db`, `center_db`, `loyalty_db`, `notification_db` ; le
  matching-service n'a pas de base. Le ticket annonçait 7 bases).
- Chaque base est sauvegardée avec **son propre compte** (moindre privilège), pas avec l'administrateur.
- Le dump n'est **jamais écrit en clair** sur le disque : il passe par un tube direct vers `age`.
- Seule la **clé publique** `age` est sur le cluster. La **clé privée** reste hors du cluster, **sauf le temps d'une
  restauration** : elle est alors placée dans un Secret temporaire, supprimé dès la fin (comme lors de l'essai du
  01/01/2027). En dehors d'une restauration, même si la VM est piratée, l'attaquant ne peut pas relire les anciennes
  sauvegardes.
- Le jeton SAS du CronJob ne permet que **créer et écrire** (`cw`) : il ne permet ni de lire, ni de lister, ni de
  supprimer. Un attaquant qui le vole ne peut pas effacer les sauvegardes existantes. Les noms de fichiers
  contiennent la date et l'heure : une nouvelle sauvegarde n'écrase jamais l'ancienne.

| Élément | Où |
| --- | --- |
| Stockage Blob (privé, pare-feu limité à l'IP de la VM, rotation 7 jours, suppression « douce » 7 jours) | `infra/terraform/sauvegarde.tf` |
| CronJob | `deploy/helm/bloodlink/templates/sauvegarde.yaml` (désactivé par défaut) |
| Image (`pg_dump`, `age`, `curl`) et scripts | `backup/` (image `bloodlink-backup`, construite par `release.yml` et `images.yml`) |
| Secret `bloodlink-sauvegarde` (clé publique + URL avec jeton) | `deploy/helm/creer-secret-sauvegarde.sh`, saisie au clavier, jamais affiché |

## 2. Mise en place (une seule fois)

1. **Créer le stockage** (3 ressources Azure, quelques centimes par mois) : `terraform plan` puis `terraform apply`
   dans `infra/terraform` (voir `docs/azure.md`). Le nom du compte s'affiche dans la sortie `stockage_sauvegardes`.
2. **Créer la paire de clés `age`** sur **un PC de l'équipe, pas sur la VM** :
   ```bash
   age-keygen -o cle-privee-age.txt        # affiche la clé publique « age1... » : c'est la seule à partager
   ```
   Ranger `cle-privee-age.txt` dans un gestionnaire de mots de passe, **jamais dans Git ni sur la VM**.
   **Perdre cette clé rend toutes les sauvegardes illisibles.** Garder au moins deux copies.
3. **Créer le jeton SAS en écriture seule** (durée de 6 mois au plus, à renouveler avant l'échéance). Un jeton
   signé par une identité (`--as-user`) expire au bout de 7 jours : pour un CronJob, il faut un jeton signé par
   la clé du compte (`--auth-mode key`, réservé à la personne qui administre Azure) :
   ```bash
   az storage container generate-sas --account-name <compte> --name sauvegardes \
     --permissions cw --https-only --expiry <AAAA-MM-JJTHH:MMZ> --auth-mode key -o tsv
   ```
   L'URL à fournir au script est `https://<compte>.blob.core.windows.net/sauvegardes?<jeton>`. Le jeton ne doit
   être ni affiché dans un terminal partagé, ni collé dans un message ou un ticket.
4. **Créer le Secret sur la VM** (par SSH temporaire, voir `docs/azure.md`) :
   `sudo bash deploy/helm/creer-secret-sauvegarde.sh staging` (la clé publique et l'URL sont saisies au clavier).
5. **Activer le CronJob** (une fois l'image `bloodlink-backup` publiée par une release et le Secret créé à l'étape 4).
   Sur **staging**, Flux annule les changements manuels (`helm upgrade --set` ne tient pas) : passer par une PR qui met
   `sauvegarde.enabled: true` dans `deploy/helm/bloodlink/values-staging.yaml`, puis par une release et une promotion.
   L'image est celle de la release promue (son digest figure dans `digests.txt`). **Créer le Secret avant la promotion** :
   sans lui, le Job reste en erreur `CreateContainerConfigError`.
6. **Premier essai à la main**, sans attendre 2 h :
   ```bash
   kubectl create job --from=cronjob/sauvegarde sauvegarde-essai -n staging
   kubectl logs -n staging job/sauvegarde-essai       # une ligne « OK <base> » par base
   ```

## 3. Surveiller

- `kubectl get jobs -n staging` : les Jobs en échec restent visibles (5 derniers) ; `kubectl logs job/<nom>` donne
  la cause. Le message ne contient jamais le jeton.
- Une sauvegarde incomplète fait échouer le Job entier (code 1), même si 5 bases sur 6 ont réussi.
- **Alerte automatique (critère 6) : pas encore branchée.** Elle dépend du monitoring (SCRUM-264, N-15). Règles
  prévues dès que Prometheus existe : `kube_job_status_failed{job_name=~"sauvegarde.*"} > 0` et
  `time() - kube_cronjob_status_last_successful_time{cronjob="sauvegarde"} > 90000` (plus de 25 h sans succès).

## 4. Isolation réseau

Avec les NetworkPolicy (SCRUM-261), le pod `sauvegarde` doit pouvoir joindre `postgres` (5432) et Internet en HTTPS
(443, vers le stockage Blob), et rien d'autre. Ces deux règles sont **générées par le chart quand
`sauvegarde.enabled=true`** (`templates/networkpolicies.yaml`) : une entrée sur PostgreSQL pour `sauvegarde`, et une
sortie vers Internet hors réseaux privés sur le port 443. Sans l'activation du CronJob, les 25 politiques existantes
ne changent pas. Le pare-feu du compte de stockage ne laisse passer que le sous-réseau de la VM (service endpoint) et son IP publique.

⚠️ Le **pod de restauration** (section 5) a besoin des mêmes flux. Une étiquette `app.kubernetes.io/name:
restauration` n'est pas autorisée par les NetworkPolicy. Lors de l'essai du 01/01/2027, le pod a donc porté
l'étiquette **`app.kubernetes.io/name: sauvegarde`** (et `component: backup`), qui hérite des deux règles
existantes. Cela ne convient que pour un essai : en situation réelle, ajouter une règle dédiée à la restauration.

## 5. Restaurer pas à pas

Quand : base corrompue, suppression par erreur, attaque (rançongiciel). **Toujours restaurer d'abord dans une base
de test**, vérifier, puis décider de remplacer la base en service.

1. **Choisir la sauvegarde** : portail Azure → compte de stockage → conteneur `sauvegardes` → dossier de la date
   voulue → fichier `<base>-<heure>.dump.age`. Noter le chemin (ex. `2026-12-30/auth_db-000001.dump.age`).
2. **Créer un jeton de LECTURE de courte durée** (1 heure) :
   ```bash
   az storage container generate-sas --account-name <compte> --name sauvegardes --permissions r --https-only \
     --expiry <dans-une-heure> --auth-mode login --as-user -o tsv
   ```
3. **Fournir la clé privée** à un pod temporaire, sans l'écrire dans le dépôt :
   `kubectl -n staging create secret generic restauration --from-file=cle=cle-privee-age.txt
   --from-literal=sas-lecture-url='https://<compte>.blob.core.windows.net/sauvegardes?<jeton>'`
4. **Lancer la restauration** dans un pod jetable de la même image (mêmes règles de sécurité que le chart) :
   ```bash
   kubectl -n staging apply -f - <<'EOF'
   apiVersion: v1
   kind: Pod
   metadata: { name: restauration, labels: { app.kubernetes.io/name: restauration } }
   spec:
     restartPolicy: Never
     automountServiceAccountToken: false
     securityContext: { runAsNonRoot: true, runAsUser: 10001, runAsGroup: 10001, seccompProfile: { type: RuntimeDefault } }
     containers:
       - name: restauration
         image: ghcr.io/chaimaaelgadaoui/bloodlink-backup:<tag>
         command: ["restaurer.sh", "<chemin-du-blob>", "restauration_auth", "auth"]
         securityContext: { allowPrivilegeEscalation: false, readOnlyRootFilesystem: true, capabilities: { drop: ["ALL"] } }
         env:
           - { name: PGHOST, value: postgres }
           - { name: AGE_CLE_PRIVEE_FICHIER, value: /cle/cle }
           - name: PGPASSWORD_ADMIN
             valueFrom: { secretKeyRef: { name: bloodlink-secrets, key: postgres-admin-password } }
           - name: SAS_LECTURE_URL
             valueFrom: { secretKeyRef: { name: restauration, key: sas-lecture-url } }
         volumeMounts: [ { name: cle, mountPath: /cle, readOnly: true }, { name: tmp, mountPath: /tmp } ]
         resources: { requests: { cpu: 20m, memory: 64Mi, ephemeral-storage: 64Mi }, limits: { cpu: 500m, memory: 192Mi, ephemeral-storage: 320Mi } }
     volumes:
       - { name: cle, secret: { secretName: restauration, items: [ { key: cle, path: cle } ] } }
       - { name: tmp, emptyDir: { sizeLimit: 256Mi } }
   EOF
   kubectl -n staging logs -f pod/restauration
   ```
   La base de test est créée sous un nom qui n'existe pas encore (`restauration_auth`) : le script **refuse**
   d'écraser une base existante.
5. **Vérifier que les données sont identiques** : comparer les nombres de lignes de chaque table entre la base
   source et la base restaurée (`SELECT count(*) FROM <table>` pour chaque table de `\dt`), plus quelques
   enregistrements connus. Faire des captures avant et après (preuve du ticket).
6. **Nettoyer** : `kubectl -n staging delete pod restauration secret/restauration`, puis supprimer la base de test.
   Le jeton de lecture expire seul après 1 heure.
7. **Sinistre réel** (remplacer la base en service) : arrêter le service concerné
   (`kubectl scale deploy/<service> --replicas=0`), restaurer avec `RESTAURATION_SUR_BASE_EXISTANTE=oui`,
   redémarrer, puis vérifier le parcours dans l'application.

## 6. RPO et RTO

| Mesure | Définition | Valeur |
| --- | --- | --- |
| **RPO** (perte de données maximale) | Écart entre deux sauvegardes réussies | **24 h au maximum** (une sauvegarde par jour). Pas de sauvegarde continue : tout ce qui est saisi après 2 h est perdu si la panne a lieu avant la sauvegarde suivante. |
| **RTO** (temps de remise en service) | Durée de la restauration d'une base, mesurée | **1 s** pour `auth_db` sur staging (01/01/2027), **7 s** pour le pod entier (démarrage compris). Mesure sur une très petite base (4 tables, 35 lignes) : elle prouve la chaîne, pas une durée réaliste en production. |

**Sur staging, la sauvegarde est programmée à 19 h** (`values-staging.yaml`) et non à 2 h : la VM s'arrête à 20 h (arrêt automatique, `docs/azure.md`), donc un CronJob à 2 h ne s'exécuterait pas la nuit. Le RPO de 24 h suppose que la VM est allumée à 19 h : un jour où elle reste éteinte, il n'y a pas de sauvegarde (le CronJob manqué est rattrapé une fois au redémarrage). Le défaut du chart (2 h) convient à une VM qui tourne en continu.

### Preuve de restauration (staging, 01/01/2027, v1.0.6)

- **Sauvegarde manuelle** : `kubectl create job --from=cronjob/sauvegarde` → Job *Complete* en 7 s, 6 bases chiffrées
  envoyées (`2027-01-01/<base>-013751.dump.age`, de 4 à 13 Ko chacune).
- **Restauration** de `auth_db` (`2027-01-01/auth_db-013751.dump.age`) dans la base de test `restauration_auth`,
  avec un jeton de lecture d'une heure et la clé privée montée dans un Secret temporaire : 1 s.
- **Comparaison des lignes** de chaque table entre `auth_db` et `restauration_auth` : identiques
  (`code_secours` 30, `token_activation` 1, `token_verification` 0, `utilisateur` 4).
- **Nettoyage** : pod, Secret (clé privée comprise) et base de test supprimés. Les cinq autres bases n'ont pas été
  restaurées lors de cet essai.

### Trois défauts trouvés par l'essai (corrigés)

1. Le Job lançait `pg_dump` avant que le pare-feu des pods autorise le pod neuf (« Connection refused » sur les 6 bases) :
   `pg_isready` attend désormais PostgreSQL, 60 s au plus (PR #257).
2. Le stockage et la VM sont dans la même région : Azure ignore alors la règle « adresse IP » du pare-feu du stockage
   (403). Un service endpoint `Microsoft.Storage` et une règle de sous-réseau l'ont corrigé (PR #259).
3. Le jeton SAS du Secret avait été enregistré trois fois de suite (signature invalide) : Secret recréé. Le script
   `creer-secret-sauvegarde.sh` ne vérifie pas encore qu'il n'y a qu'un seul paramètre `sig`.

## 7. Limites connues

- **Une seule copie, dans une seule région** (stockage LRS, Sweden Central). Une perte de la région ou la
  suppression du groupe de ressources fait perdre les sauvegardes : `terraform destroy` les supprime aussi.
- Le jeton SAS expire : prévoir son renouvellement (calendrier de l'équipe) et le recréer avec
  `creer-secret-sauvegarde.sh`.
- Pas de sauvegarde des documents des donneurs (volume du donor-service) : seules les bases PostgreSQL le sont.
- Pas de sauvegarde de Kafka ni de Redis (données temporaires).

## 8. Reste à faire pour fermer SCRUM-266

1. **Fait** : image `bloodlink-backup` publiée dans les releases (v1.0.6 pour la version corrigée).
2. **Fait** sur staging : stockage créé (`terraform apply`), clés et Secret créés, CronJob activé (PR #247).
3. **Fait** : restauration de `auth_db` chronométrée sur staging (1 s), tables identiques (section 6). **Reste** :
   restaurer les cinq autres bases et chronométrer une base plus volumineuse pour un RTO réaliste.
4. Alerte (section 3) quand le monitoring SCRUM-264 existe. Les règles réseau (section 4) sont faites.
5. Constater la première exécution **automatique** du CronJob (19 h, VM allumée) : `kubectl -n staging get jobs`.
6. Faire refuser un jeton SAS répété par `creer-secret-sauvegarde.sh`, et prévoir une règle réseau dédiée à la restauration.
