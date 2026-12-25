# Détection à l'exécution avec Falco [SCRUM-269]

Falco surveille les appels système des conteneurs dans le cluster K3s et lève une alerte en cas de comportement suspect. Il agit **après** le déploiement, là où SAST, SCA et l'analyse d'images ne voient plus rien.

Fichiers : [`infra/falco/values.yaml`](../infra/falco/values.yaml), [`infra/falco/bloodlink-rules.yaml`](../infra/falco/bloodlink-rules.yaml), [`infra/falco/test-alerts.sh`](../infra/falco/test-alerts.sh).

## 1. Installation (Helm, namespace `security`)

Version retenue : chart `falcosecurity/falco` **9.2.2** (Falco **0.45.2**).

```bash
helm repo add falcosecurity https://falcosecurity.github.io/charts
helm repo update
helm install falco falcosecurity/falco --version 9.2.2 -n security --create-namespace \
  -f infra/falco/values.yaml \
  --set-file customRules."bloodlink-rules\.yaml"=infra/falco/bloodlink-rules.yaml
kubectl get daemonset,pods -n security -o wide   # 1 pod Falco par nœud
```

Mise à jour des règles : même commande avec `helm upgrade`.

- Sonde : `modern_ebpf` (noyau Linux standard de la VM Azure, aucun module à compiler).
- Règles par défaut de Falco (`falco_rules.yaml`) : **actives**, rien n'est désactivé.
- Métadonnées Kubernetes : plugins `container` et `k8smeta` (champs `k8s.ns.name`, `k8s.pod.name`).
- Alertes : Falco → Falcosidekick → **Loki** (`hostport` dans `values.yaml`, à aligner sur le service Loki de N-13). Wazuh : non branché, dépend de N-16 option A.

## 2. Règles BloodLink

Périmètre : conteneurs du namespace `bloodlink` (macro `bl_container` ; à modifier si l'application est déployée dans un autre namespace).

| Règle | Se déclenche quand | Priorité |
| --- | --- | --- |
| `BloodLink - Shell lance dans un conteneur` | un shell (`sh`, `bash`, `ash`…) est exécuté dans un conteneur | WARNING |
| `BloodLink - Lecture d'un fichier sensible` | lecture de `/etc/shadow`, `/etc/gshadow`, `/etc/sudoers` ou du jeton du compte de service Kubernetes | WARNING |
| `BloodLink - Connexion sortante inattendue` | connexion vers une IP publique ; seul le SMTP (25, 465, 587, 2525) de `notification-service` est autorisé | WARNING |

Démarrage du frontend : l'image nginx lance `/docker-entrypoint.sh`, dont le processus porte le nom du script et non `sh`. Le démarrage normal ne déclenche donc pas la règle « shell ».

## 3. Validation déjà faite

| Contrôle | Commande | Résultat |
| --- | --- | --- |
| Syntaxe des règles, Falco 0.42.1 et 0.45.2 | `falco -V /etc/falco/falco_rules.yaml -V bloodlink-rules.yaml` | `Ok`, aucun avertissement |
| Rendu du chart 9.2.2 avec `values.yaml` et les règles | `helm template falco falcosecurity/falco -n security -f values.yaml --set-file …` | OK : 1 DaemonSet, Falcosidekick vers Loki, règles montées dans `/etc/falco/rules.d`, moteur `modern_ebpf`, limites 500m / 512Mi |

La première version des règles utilisait `evt.dir = <` : Falco 0.42 le signale comme obsolète (les événements d'entrée ne sont plus produits). La condition a été retirée.

## 4. Déclencher les alertes

```bash
./infra/falco/test-alerts.sh donor-service bloodlink
```

Le script exécute un shell, lit le jeton du compte de service (les images BloodLink tournent sans root, `/etc/shadow` n'est pas lisible) et ouvre une connexion vers `1.1.1.1`.

Dans Grafana → Explore → Loki : `{source="syscall"} |= "BloodLink"`. Joindre une capture par règle au ticket.

## 5. Faux positifs (politique [SCRUM-253](gestion-vulnerabilites.md))

Un faux positif ne se supprime jamais en désactivant la règle. On ajoute une condition à la macro d'exception correspondante dans `bloodlink-rules.yaml` (`bl_shell_exceptions`, `bl_sensitive_read_exceptions`, `bl_egress_exceptions`), avec un commentaire (justification, date de révision dans les 180 jours), dans la même PR, et on l'inscrit au **registre** de `docs/gestion-vulnerabilites.md` (section 4).

Syntaxe d'une exception :

```yaml
- macro: bl_sensitive_read_exceptions
  condition: (proc.name = java and fd.name in (bl_sa_token_files))
```

## 6. Consommation

```bash
kubectl top pod -n security -l app.kubernetes.io/name=falco
```

Limites configurées : 500m CPU / 512 Mi par nœud. La consommation se relève sur le cluster, au repos puis pendant `test-alerts.sh`, et s'ajoute dans cette section.
