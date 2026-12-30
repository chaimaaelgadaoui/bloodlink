# Etat voulu de la VM Azure, applique par Flux [SCRUM-262 (N-10)]

Flux tourne dans K3s et lit ce dossier sur `main` (depot public, sans identifiant). Aucune commande
n'est envoyee a la VM et GitHub n'a aucun acces a Azure.

| Dossier ou fichier | Contenu | Applique par |
| --- | --- | --- |
| `<env>/source.yaml` | Le chart Helm **fige au tag** de la release (`vX.Y.Z`) | Flux (PR de promotion) |
| `<env>/release.yaml` | La release Helm `bloodlink` et les 11 images **par digest** (`digests.txt` de la release) | Flux (PR de promotion) |
| `flux/` | Durcissement multi-tenant de Flux v2.10.2 (3 controleurs, manifestes generes sur la VM) | Un administrateur, une fois |
| `acces/<env>.yaml` | Compte `flux-deployer` (role `edit`, limite au namespace) et branchement sur `main` | Un administrateur, une fois par environnement |
| `installer-flux.sh <env>` | Installation sur la VM, pendant une session SSH temporaire | Un administrateur, une fois par environnement |

Regles :

- `staging/` et `demo/` sont ecrits par `.github/scripts/ecrire-gitops.sh` (workflow **Promotion**), jamais a la main.
- Toute PR qui les touche passe le check obligatoire `GitOps verify` : digests identiques a ceux de la
  release, signature, SBOM et provenance verifies par cosign avec la cle publique de `main`.
- `demo` ne recoit qu'une version deja fusionnee en `staging` : `demo/` n'existe qu'apres cette premiere promotion.
  Toute nouvelle version (nouveaux digests) passe par staging et par le test apres deploiement avant demo.
- Chaque PR est approuvee par une autre personne que son autrice (CODEOWNERS).
- Flux ne lit que `deploy/gitops/staging/` et `deploy/gitops/demo/` : `flux/` et `acces/` (ses propres droits)
  ne changent jamais par une PR seule.
- Aucun secret : le chart utilise le Secret `bloodlink-secrets` cree sur la VM, et le nom d'hote vient
  de la ConfigMap `bloodlink-hote` creee sur la VM (l'IP n'est jamais commitee).

Mise en service : `installer-flux.sh staging` ; verifier le test apres deploiement ; promouvoir la meme
version vers `demo` (workflow Promotion), fusionner ; puis `installer-flux.sh demo`.

Deployer une version : Actions > **Promotion** > version `vX.Y.Z`, environnement `staging` ; ouvrir la PR
proposee, la faire approuver, fusionner ; le workflow **Test apres deploiement** verifie staging. Puis la meme
chose avec `demo`.

Revenir en arriere : **Promotion** avec la version precedente (pour demo : une version qu'elle a deja eue),
ou `git revert` de la PR de promotion. Procedure complete, pause de demo et limites : `docs/kubernetes.md`, section 10.

Mettre a jour Flux : changer ensemble, dans une PR relue, les 3 valeurs epinglees en tete de
`installer-flux.sh` (version, somme de la CLI, somme des manifestes generes), puis relancer le script sur la VM.
