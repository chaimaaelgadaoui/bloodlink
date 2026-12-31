# Détection à l'exécution avec Falco [SCRUM-269]

Falco surveille les appels système des conteneurs dans le cluster K3s et lève une alerte en cas de comportement suspect. Il agit **après** le déploiement, là où SAST, SCA et l'analyse d'images ne voient plus rien.

Fichiers : [`infra/falco/values.yaml`](../infra/falco/values.yaml), [`infra/falco/bloodlink-rules.yaml`](../infra/falco/bloodlink-rules.yaml), [`infra/falco/test-alerts.sh`](../infra/falco/test-alerts.sh).

## 1. Installation (Helm, namespace `falco`)

Version retenue : chart `falcosecurity/falco` **9.2.2** (Falco **0.45.2**).

```bash
helm repo add falcosecurity https://falcosecurity.github.io/charts
helm repo update
kubectl create namespace falco
# La sonde eBPF a besoin d'un pod privilégié : profil "privileged" pour ce seul namespace
kubectl label namespace falco pod-security.kubernetes.io/enforce=privileged pod-security.kubernetes.io/warn=baseline
helm install falco falcosecurity/falco --version 9.2.2 -n falco \
  -f infra/falco/values.yaml \
  --set-file customRules."bloodlink-rules\.yaml"=infra/falco/bloodlink-rules.yaml
kubectl get daemonset,pods -n falco -o wide   # 1 pod Falco par nœud
```

Mise à jour des règles : même commande avec `helm upgrade`.

- Sonde : `modern_ebpf` (noyau Linux standard de la VM Azure, aucun module à compiler).
- Règles par défaut de Falco (`falco_rules.yaml`) : **actives**, rien n'est désactivé.
- Métadonnées Kubernetes : plugins `container` et `k8smeta` (champs `k8s.ns.name`, `k8s.pod.name`).
- Alertes : Falco écrit ses alertes en JSON sur sa sortie standard ; **Alloy** lit les journaux du namespace `falco` (`deploy/monitoring/alloy.yaml`) et les envoie à **Loki**. Pas de Falcosidekick (un pod de moins sur la VM). Les alertes Grafana de SCRUM-270 cherchent le nom exact de chaque règle (champ `rule` du JSON). Wazuh : non branché, dépend de N-16 option A.

## 2. Règles BloodLink

Périmètre : conteneurs des namespaces `staging` et `demo` (liste `bl_namespaces`, macro `bl_container`).

| Règle | Se déclenche quand | Priorité |
| --- | --- | --- |
| `BloodLink - Shell lance dans un conteneur` | un shell (`sh`, `bash`, `ash`…) est exécuté dans un conteneur | WARNING |
| `BloodLink - Lecture d'un fichier sensible` | lecture (ou tentative) de `/etc/shadow`, `/etc/gshadow`, `/etc/sudoers` ou du jeton du compte de service Kubernetes | WARNING |
| `BloodLink - Connexion sortante inattendue` | connexion vers une IP publique ; seul le SMTP (25, 465, 587, 2525) de `notification-service` est autorisé | WARNING |

Démarrage du frontend : l'image nginx lance `/docker-entrypoint.sh`, dont le processus porte le nom du script et non `sh`. Le démarrage normal ne déclenche donc pas la règle « shell ».

## 3. Validation déjà faite

| Contrôle | Commande | Résultat |
| --- | --- | --- |
| Syntaxe des règles, Falco 0.42.1 et 0.45.2 | `falco -V /etc/falco/falco_rules.yaml -V bloodlink-rules.yaml` | `Ok`, aucun avertissement |
| Rendu du chart 9.2.2 avec `values.yaml` et les règles (avant le passage au namespace `falco` et le retrait de Falcosidekick) | `helm template falco falcosecurity/falco -f values.yaml --set-file …` | OK : 1 DaemonSet, règles montées dans `/etc/falco/rules.d`, moteur `modern_ebpf`, limites 500m / 512Mi |

La première version des règles utilisait `evt.dir = <` : Falco 0.42 le signale comme obsolète (les événements d'entrée ne sont plus produits). La condition a été retirée.

## 4. Déclencher les alertes

```bash
./infra/falco/test-alerts.sh frontend staging
```

Le script exécute un shell, tente de lire `/etc/shadow` (les pods BloodLink tournent sans root et sans jeton de compte de service : la lecture échoue, la tentative reste visible) et ouvre une connexion vers `example.com`.

À vérifier sur staging : que la tentative de lecture refusée déclenche bien la règle 2.

Dans Grafana → Explore → Loki : `{namespace="falco"} |= "BloodLink"`. Joindre une capture par règle au ticket.

## 5. Faux positifs (politique [SCRUM-253](gestion-vulnerabilites.md))

Un faux positif ne se supprime jamais en désactivant la règle. On ajoute une condition à la macro d'exception correspondante dans `bloodlink-rules.yaml` (`bl_shell_exceptions`, `bl_sensitive_read_exceptions`, `bl_egress_exceptions`), avec un commentaire (justification, date de révision dans les 180 jours), dans la même PR, et on l'inscrit au **registre** de `docs/gestion-vulnerabilites.md` (section 4).

Syntaxe d'une exception :

```yaml
- macro: bl_sensitive_read_exceptions
  condition: (proc.name = java and fd.name in (bl_sa_token_files))
```

## 6. Consommation

```bash
kubectl top pod -n falco -l app.kubernetes.io/name=falco
```

Limites configurées : 500m CPU / 512 Mi par nœud. La consommation se relève sur le cluster, au repos puis pendant `test-alerts.sh`, et s'ajoute dans cette section.
