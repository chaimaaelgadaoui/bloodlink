# HTTPS : certificat Let's Encrypt, redirection et HSTS [SCRUM-261]

## Principe
| Élément | Rôle | Où |
|---|---|---|
| Nom public | `bloodlink-demo.swedencentral.cloudapp.azure.com` (gratuit, fourni par Azure). Let's Encrypt refuse les noms `nip.io` : il faut ce vrai nom. | `etiquette_dns` dans `terraform.tfvars` |
| cert-manager | Demande le certificat à Let's Encrypt et le renouvelle seul (30 jours avant la fin). Défi HTTP-01 : Let's Encrypt appelle le port 80. | `deploy/https/installer-cert-manager.sh` |
| Ingress `bloodlink` | Port 443, certificat dans le Secret `bloodlink-tls`, en-têtes de sécurité. | `templates/ingress.yaml` |
| Ingress `bloodlink-http` | Port 80 : redirection permanente (308, Traefik v3) vers HTTPS. | `templates/ingress.yaml` + `ingress-middlewares.yaml` |
| HSTS | `Strict-Transport-Security: max-age=31536000` : le navigateur n'utilise plus que HTTPS pendant 1 an. | `ingress-middlewares.yaml` |
| NetworkPolicy `autoriser-defi-acme` | Laisse Traefik joindre le pod temporaire du défi (port 8089). Sans elle, le mur bloque le défi. | `templates/networkpolicies.yaml` |

Activation : `ingress.tls.enabled=true` (déjà à `true` dans `values-demo.yaml`). Désactivé par défaut : staging reste en HTTP sur `nip.io`.
Les liens des e-mails (`BLOODLINK_FRONTENDURL`) passent automatiquement en `https://`.

## Mise en place (ordre à respecter, chaque étape demande un accord)
1. **Nom DNS** : dans `infra/terraform/terraform.tfvars` (non versionné) mettre `etiquette_dns = "bloodlink-demo"`, puis `terraform plan` : attendu **0 à détruire**, 1 modification sur place (IP publique). Après `apply`, l'ancien nom `bloodlink-sara-2612…` ne répond plus.
2. **cert-manager** (sur la VM) : `sudo bash deploy/https/installer-cert-manager.sh <e-mail>`.
3. **Essai sans risque** : déployer demo avec `--set ingress.tls.issuer=letsencrypt-staging`. Le navigateur affiche un avertissement (normal), mais la chaîne complète est vérifiée sans limite d'essais.
4. **Vrai certificat** : redéployer avec `letsencrypt-prod` (valeur par défaut). Limite Let's Encrypt : 5 échecs par heure et par nom.
5. Vérifications ci-dessous.

## Vérifications
```bash
H=bloodlink-demo.swedencentral.cloudapp.azure.com
curl -sI http://$H/                     # attendu : 308 Permanent Redirect vers https://
curl -sI https://$H/ | grep -i strict   # attendu : strict-transport-security: max-age=31536000
kubectl get certificate -n demo         # attendu : READY=True
```
Note SSL Labs (`https://www.ssllabs.com/ssltest/`) visée : **A ou A+** (la cible du ticket est A minimum). Mettre la capture dans le ticket.

## Preuves obtenues sur demo (31/12/2026)

| Preuve | Résultat |
|---|---|
| Test `letsencrypt-staging` (Certificate isolé dans un namespace de test, supprimé ensuite) | `essai-staging` READY=True ; namespace `test-https` supprimé (NotFound) |
| Certificat de demo | `bloodlink-tls` READY=True, émis par `letsencrypt-prod` pour `bloodlink-demo.swedencentral.cloudapp.azure.com` |
| Accès HTTPS | `curl -sI https://bloodlink-demo…` : `HTTP/2 200` |
| Redirection HTTP vers HTTPS | `308 Permanent Redirect` : Traefik v3 utilise 308 (comme 301, mais en conservant la méthode HTTP) |
| HSTS | `Strict-Transport-Security: max-age=31536000` |
| SSL Labs | **A+** (TLS 1.3, HSTS longue durée, CAA) |

Problèmes rencontrés au déploiement, corrigés : la ConfigMap `bloodlink-hote` portait l'ancienne adresse `nip.io` (404 sur le nouveau nom, corrigée) ; Flux n'avait pas le droit de gérer les Middlewares Traefik (rôle limité aux middlewares de demo).

## Risques connus
- Le port 80 doit rester ouvert (NSG) : Let's Encrypt s'en sert pour valider et pour renouveler.
- Si le défi reste « pending » : `kubectl describe challenge -n demo`, puis vérifier la NetworkPolicy `autoriser-defi-acme`.
- Un seul nom DNS par IP publique : staging reste sur `nip.io` en HTTP tant qu'il n'a pas son propre nom.

## Pourquoi staging reste en HTTP
- Let's Encrypt refuse les noms `nip.io` et Azure ne donne qu'**un seul** nom `cloudapp.azure.com` par IP publique : ce nom (`bloodlink-demo`) sert à demo, l'environnement montré au jury.
- Un second nom exigerait un vrai nom de domaine payant, hors du budget du projet.
- Staging est un environnement de test : il ne contient aucune donnée réelle, et ses mots de passe et clés sont générés sur la VM (jamais ceux de demo).
- Le HTTPS est donc démontré sur demo, avec exactement le même chart (`ingress.tls.enabled`). Si un nom de domaine est ajouté plus tard, staging l'active avec la même valeur, sans autre changement.

### Écart accepté au critère 5 du ticket (31/12/2026)

Le critère 5 dit « seul le namespace demo est exposé sur Internet ; le staging n'est jamais exposé ». **Ce n'est pas respecté à la lettre** : staging a un Ingress sur `staging.<IP>.nip.io`, donc il répond sur les ports 80 et 443 de la même adresse publique que demo.

- **Pourquoi** : une seule adresse publique pour le projet, et les tests automatiques après déploiement (`STAGING_URL`) joignent staging par cette adresse.
- **Ce qui limite le risque** : staging ne contient aucune donnée réelle ; ses secrets sont générés sur la VM et ne sont jamais ceux de demo ; il est protégé par les NetworkPolicy et par le WAF (N-24).
- **Décision** : écart accepté par l'équipe (Chaimaa, 31/12/2026) et documenté ici. Pour le supprimer : retirer l'Ingress de staging, ou lui donner un vrai nom de domaine et le protéger.
