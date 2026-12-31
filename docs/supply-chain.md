# Chaîne d'approvisionnement : signature et provenance des images [SCRUM-260]

Objectif : seules des images construites par notre pipeline peuvent être déployées. Une image modifiée ou inconnue est refusée.

## 1. La chaîne complète

| Étape | Outil | Où | Bloque ? |
| --- | --- | --- | --- |
| Détection de secrets | Gitleaks | `gitleaks.yml` | Oui |
| Analyse du code | SonarQube | `sast.yml` | Oui |
| Analyse des dépendances et des images | Trivy | `sca.yml` | Oui (CRITICAL) |
| Tests | Maven, Vite | `ci.yml` | Oui |
| Publication des images par digest | Docker (`docker build` / `docker push`) | `release.yml` (tag `vX.Y.Z`) | Oui |
| Scan de l'image avant publication (regles N-6) | Trivy | `release.yml` | Oui |
| SBOM CycloneDX | Trivy | `release.yml` | Oui |
| Signature | Cosign | `release.yml` | Oui |
| Attestation SBOM + provenance SLSA | `cosign attest` | `release.yml` | Oui |
| Vérification avant déploiement | `cosign verify`, `verify-attestation` | `.github/actions/verifier-image` (pour `deploy.yml`, N-10) | Oui |

## 2. Choix techniques

- **Cosign avec une paire de clés** (secrets GitHub), pas le mode *keyless* : la vérification ne dépend ainsi d'aucun service externe (ni Fulcio, ni le journal public Rekor). Ce choix a été fait quand le dépôt était privé, pour ne pas publier son nom dans Rekor, et reste valable maintenant qu'il est public. On signe donc avec `--tlog-upload=false` et on vérifie avec `--private-infrastructure`.
- **Attestations avec `cosign attest`** : elles étaient indisponibles avec le dépôt privé ; `cosign attest` garde un format unique, vérifié par la même clé que la signature.
- **Signature par digest** (`image@sha256:...`), jamais par tag : un tag peut être déplacé, un digest non. `scripts/verify-image.sh` refuse une image désignée par un tag.
- Les versions de Cosign et Trivy sont fixées avec leur empreinte SHA-256.

## 3. Mise en place (une seule fois, par l'administratrice)

1. Générer la paire de clés, en local. Le plus simple est de laisser Cosign écrire directement les secrets du dépôt (jeton GitHub avec le droit d'administration du dépôt dans `GITHUB_TOKEN`) :
   ```bash
   cosign generate-key-pair github://chaimaaelgadaoui/bloodlink   # saisir un mot de passe fort
   ```
   Cette commande crée les secrets `COSIGN_PRIVATE_KEY`, `COSIGN_PASSWORD` et `COSIGN_PUBLIC_KEY`, et écrit `cosign.pub` dans le dossier courant.
2. Sans jeton : `cosign generate-key-pair`, puis créer à la main les secrets GitHub (**Settings → Secrets and variables → Actions**) `COSIGN_PRIVATE_KEY` (contenu de `cosign.key`) et `COSIGN_PASSWORD`.
3. Committer `cosign.pub` à la racine du dépôt. **Ne jamais committer `cosign.key`** (Gitleaks la bloquerait) ; la ranger dans le gestionnaire de mots de passe de l'équipe puis la supprimer du poste.
4. Publier : `git tag v1.0.0 && git push origin v1.0.0`.

## 4. Vérifier à la main

```bash
IMG=ghcr.io/<proprietaire>/bloodlink-auth-service@sha256:<digest>
scripts/verify-image.sh "$IMG"
# ou directement :
cosign verify --key cosign.pub --private-infrastructure "$IMG"
cosign verify-attestation --key cosign.pub --private-infrastructure --type cyclonedx "$IMG"
cosign verify-attestation --key cosign.pub --private-infrastructure --type slsaprovenance "$IMG"
```

Le digest de chaque image est affiché dans les logs du job `Release <service>` (ligne `OK ...@sha256:...`).

## 5. Dans `deploy.yml` (N-10)

```yaml
- uses: ./.github/actions/verifier-image
  with:
    images: |
      ghcr.io/<proprietaire>/bloodlink-auth-service@sha256:<digest>
```
À placer **avant** toute étape de déploiement. Si l'étape échoue, rien n'est déployé.

## 6. Test négatif

Une image non signée doit être refusée :
```bash
scripts/verify-image.sh ghcr.io/<proprietaire>/bloodlink-auth-service@sha256:<digest-image-non-signee>
# attendu : "Error: no signatures found", code de sortie non nul
```
Une image signée avec une autre clé échoue aussi (`no matching signatures`), et une image désignée par un tag est refusée (code 2).

## 7. Résultat du test (13/12/2026)

> Depuis N-7 (SCRUM-259), le SBOM est produit par Trivy (meme format CycloneDX). Le test ci-dessous a ete realise avant ce changement, avec Syft ; il sera refait sur la v1.0.0.

Test réalisé avec les mêmes versions que le workflow (Cosign v2.4.1, Syft 1.18.1, empreintes vérifiées), sur un registre local et une paire de clés de test. Une image frontend a été signée par digest, avec ses deux attestations (SBOM CycloneDX produit par Syft, provenance SLSA), puis contrôlée par `scripts/verify-image.sh` :

| Cas | Résultat | Code de sortie |
| --- | --- | --- |
| Image signée, SBOM et provenance attachés | `OK : ... signee, SBOM et provenance verifies` | 0 |
| Image **non signée** | `Error: no signatures found` → refusée | 10 |
| Image désignée par un **tag** | `REFUSE : l'image doit etre designee par son digest` | 2 |
| Tag `v1.0.0` déplacé vers **une autre image** | `no signatures found` → refusée | 10 |
| Vérification avec **une autre clé publique** | `no matching signatures` → refusée | 12 |

La vérification sur les 11 images de la version `v1.0.0` (critère 4) se fait dans le job `Release <service>`, à la première publication après la mise en place de la clé (section 3).

## 8. Rotation de la clé

À faire tous les 12 mois, ou tout de suite si la clé privée a pu fuiter.
1. `cosign generate-key-pair` (nouvelle paire).
2. Remplacer les secrets `COSIGN_PRIVATE_KEY` et `COSIGN_PASSWORD`.
3. Remplacer `cosign.pub` par la nouvelle clé publique, via une PR relue (CODEOWNERS).
4. Republier une version (nouveau tag) : ses images sont signées avec la nouvelle clé.
5. Les images signées avec l'ancienne clé ne passent plus la vérification : ne déployer que des images de la nouvelle version. En cas de fuite, ne jamais redéployer l'ancienne.
6. Détruire l'ancienne `cosign.key` et noter la date de rotation ici.

Chaque création ou rotation de clé est ajoutée au tableau ci-dessous (date, motif, personne).

| Date | Motif | Par |
| --- | --- | --- |
