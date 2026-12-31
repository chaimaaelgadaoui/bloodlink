# Règles de détection reliées au registre des risques [SCRUM-270]

Chaque règle porte l'identifiant du risque qu'elle surveille (registre : `docs/registre-risques.md`). Trois sources, un seul principe : **une alerte = un risque nommé, une procédure de test, une preuve**.

| Source | Ce qu'elle voit | Où sont les règles | Où lire les alertes |
| --- | --- | --- | --- |
| **Loki** (journaux, SCRUM-265) | requêtes HTTP vues par le WAF (codes 401, 403, 429), blocages ModSecurity, alertes Falco | `deploy/monitoring/alertes-securite.yaml` (alertes Grafana) | Grafana → Alerting → Alert rules → dossier **BloodLink** |
| **Prometheus** (métriques, SCRUM-264) | pods disponibles, circuit breaker du matching-service | même fichier | même endroit |
| **Wazuh** (IDS de la VM, SCRUM-267) | SSH, intégrité des fichiers système, rootkits | `deploy/wazuh/local_rules.xml` | tableau de bord Wazuh (tunnel SSH) |
| **Falco** (exécution des conteneurs, SCRUM-269) | shell, fichiers sensibles, connexions sortantes | `infra/falco/bloodlink-rules.yaml` (SCRUM-269) ; alertes relayées par Loki | Grafana (règles Falco ci-dessous) |

## 1. Matrice risque → règle

| Risque | Menace (registre) | Règle | Source | Déclenchement | Gravité |
| --- | --- | --- | --- | --- | --- |
| **KK-4** | force brute sur le mot de passe ou le code 2FA | `KK-4 Force brute sur la connexion` | Loki (WAF) | > 3 réponses 429 sur `POST /api/auth/login`, `verify-otp` ou `2fa/*` en 5 min | warning |
| **KK-2** | faux jeton JWT (administrateur) | `KK-2 Jetons refusés en série` | Loki (WAF) | > 10 réponses 401 en 5 min (le test après déploiement en produit 2 à 3) | warning |
| **KK-5** | un donneur appelle `/api/admin/**` | `KK-5 Accès refusé à l'administration` | Loki (WAF) | > 3 réponses 403 sur `/api/admin` en 5 min | warning |
| **KK-3, SE-6** | inondation de requêtes, VM unique indisponible | `KK-3 / SE-6 Inondation de requêtes` | Loki (WAF) | > 50 réponses 429 en 5 min | warning |
| **CE-12, B-1** | injection SQL ou XSS dans une requête | `CE-12 / B-1 Attaque web bloquée par le WAF` | Loki (WAF) | au moins 1 blocage ModSecurity (`Access denied with code 403`) en 5 min | warning |
| **CE-7** | donor-service en panne : aucun donneur trouvé, **sans alerte** | `CE-7 donor-service arrêté` | Prometheus | 0 pod disponible pendant 2 min | critical |
| **CE-7** | idem (mesure demandée par le registre) | `CE-7 Circuit ouvert vers donor-service` | Prometheus | circuit breaker `open` pendant 1 min (métriques Java : après la promotion v1.0.4) | critical |
| **CE-8, CE-1** | pod compromis : lecture des autres bases, faux messages Kafka | `CE-8 Shell ouvert dans un conteneur (Falco)` | Falco → Loki | règle Falco « Shell lance dans un conteneur » | critical |
| **CE-8, KK-6** | vol de secrets depuis un conteneur | `CE-8 Lecture d'un fichier sensible (Falco)` | Falco → Loki | règle Falco « Lecture d'un fichier sensible » | critical |
| **CE-5** | exfiltration des identifiants et positions des donneurs | `CE-5 Connexion sortante inattendue (Falco)` | Falco → Loki | règle Falco « Connexion sortante inattendue » | warning |
| **SE-7** | règle SSH oubliée ou clé volée | Wazuh 100100 | Wazuh | force brute SSH (règles d'origine 5712, 5720) | 12 |
| **SE-7** | idem | Wazuh 100101 | Wazuh | connexion SSH réussie (5715) : audit de chaque accès | 8 |
| **SE-7** | idem (persistance) | Wazuh 100102, 100103 | Wazuh | `/etc/ssh`, comptes ou `sudoers` modifiés (intégrité, temps réel) | 12 |
| **SE-7** | idem (compromission de l'hôte) | Wazuh 100104 | Wazuh | anomalie rootcheck (510) | 10 |
| **CE-10, KK-12** | prise de contrôle du cluster | Wazuh 100110 | Wazuh | `/etc/rancher/k3s` modifié (intégrité, temps réel) | 12 |

Les codes HTTP sont lus dans le journal d'accès du WAF, qui voit toutes les requêtes vers `/api` (y compris les réponses de la gateway : 401, 403, 429). Les e-mails et les jetons sont masqués par Alloy avant stockage (SCRUM-265).

## 2. Tester chaque règle (staging)

Les alertes passent à l'état **Firing** dans Grafana (Alerting → Alert rules) en 1 à 2 minutes. Remplacer `$S` par `http://staging.20.91.216.148.nip.io`.

| Règle | Test | Attendu |
| --- | --- | --- |
| KK-4 | `for i in $(seq 1 9); do curl -s -o /dev/null -w "%{http_code} " -X POST $S/api/auth/login -H 'Content-Type: application/json' -d '{"email":"test@exemple.ma","motDePasse":"faux"}'; done` | 401… puis **429** dès la 6ᵉ ; alerte KK-4 |
| KK-2 | `J="$(printf '{"alg":"none"}' \| base64 \| tr -d '=').$(printf '{"sub":"x"}' \| base64 \| tr -d '=')."` puis `for i in $(seq 1 12); do curl -s -o /dev/null -w "%{http_code} " -H "Authorization: Bearer $J" $S/api/requests; done` (faux jeton « alg none » fabriqué au moment du test : aucun jeton écrit dans le dépôt) | **401** ×12 ; alerte KK-2 (jeton masqué dans Loki) |
| KK-5 | avec le jeton d'un compte **donneur** de démonstration : 4 appels `GET $S/api/admin/centres` | **403** ×4 ; alerte KK-5 |
| KK-3, SE-6 | `for i in $(seq 1 160); do curl -s -o /dev/null -w "%{http_code}\n" $S/api/public/reserves; done \| sort \| uniq -c` | des **429** après la limite ; alerte au-delà de 50 |
| CE-12, B-1 | `curl -s -o /dev/null -w "%{http_code}\n" "$S/api/public/reserves?q=%3Cscript%3Ealert(1)%3C/script%3E"` | **403** ; alerte CE-12 |
| CE-7 | **avec l'accord de l'équipe** : `sudo k3s kubectl -n staging scale deploy/donor-service --replicas=0` | alerte CE-7 après 2 min ; Flux remet 1 réplique (détection de dérive) : l'alerte se résout seule |
| Falco | `sudo k3s kubectl -n staging exec deploy/frontend -- sh -c 'id'` | règle Falco « Shell » → alerte CE-8 |
| Wazuh 100100 | depuis une IP autorisée : 6 connexions SSH avec un mauvais utilisateur | alerte 100100 (SE-7) dans Wazuh |
| Wazuh 100102 | `sudo touch /etc/ssh/sshd_config.d/test-wazuh.conf` puis `sudo rm` ce fichier | alertes 100102 (ajout puis suppression) |

## 3. Ce qui n'est pas couvert (et pourquoi)

- **Adresse d'origine des requêtes** : derrière Traefik, la gateway et le WAF voient l'adresse du proxy ; une alerte KK-4 ne dit pas encore *qui* attaque (correction prévue : `externalTrafficPolicy: Local` et en-tête `X-Forwarded-For` de confiance).
- **Pas d'envoi d'alerte** (e-mail, Slack) : les alertes sont visibles dans Grafana et Wazuh ; un point de contact pourra être ajouté sans changer les règles.
- **CE-11, KK-1, SE-2** (appels directs aux services) : empêchés par les NetworkPolicy (refus par défaut, SCRUM-261) ; un refus réseau ne produit pas de journal applicatif.
