# Etat voulu de la VM Azure, applique par Flux [SCRUM-262 (N-10)]

Flux tourne dans K3s et lit ce dossier sur `main` (depot public, sans identifiant). Aucune commande
n'est envoyee a la VM et GitHub n'a aucun acces a Azure.

| Fichier | Contenu |
| --- | --- |
| `<env>/source.yaml` | Le chart Helm **fige au tag** de la release (`vX.Y.Z`) |
| `<env>/release.yaml` | La release Helm `bloodlink` et les 11 images **par digest** (`digests.txt` de la release) |

Regles :

- Ces fichiers sont ecrits par `.github/scripts/ecrire-gitops.sh`, jamais a la main.
- Toute PR qui les touche passe le check obligatoire `GitOps verify` : digests identiques a ceux de la
  release, signature, SBOM et provenance verifies par cosign avec la cle publique de `main`.
- `demo` ne recoit qu'une version deja fusionnee en `staging`.
- Chaque PR est approuvee par une autre personne que son autrice (CODEOWNERS).
- Aucun secret : le chart utilise le Secret `bloodlink-secrets` cree sur la VM, et le nom d'hote vient
  de la ConfigMap `bloodlink-hote` creee sur la VM.
