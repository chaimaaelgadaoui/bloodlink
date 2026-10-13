# Règles de contribution — BloodLink

## 1. Branches

| Branche | Usage |
|---|---|
| `main` | Code stable, **protégée** : aucun push direct |
| `feature/SCRUM-XX-description` | Nouvelle fonctionnalité |
| `fix/SCRUM-XX-description` | Correction de bug |
| `docs/...` | Documentation uniquement |

- Toujours partir d'un `main` à jour : `git checkout main && git pull`
- Une branche = un ticket Jira
- Nom en minuscules, mots séparés par des tirets
  ✅ `feature/SCRUM-50-entite-donneur` ❌ `MaBranche`, `test2`

## 2. Commits

Format **Conventional Commits** + clé Jira :

```
<type>(<service>): <message court à l'impératif> [SCRUM-XX]
```

Types : `feat`, `fix`, `docs`, `test`, `refactor`, `chore`, `ci`

Exemples :
```
feat(donor): ajouter l'entité Donneur [SCRUM-50]
fix(gateway): corriger la route vers request-service [SCRUM-49]
docs: compléter le README [SCRUM-47]
```

Des petits commits fréquents valent mieux qu'un énorme commit.

## 3. Pull Requests (obligatoires)

1. Pousser la branche : `git push -u origin feature/SCRUM-XX-...`
2. Ouvrir une PR vers `main`, titre : `SCRUM-XX — description`
3. Remplir le modèle de PR (cases à cocher)
4. **Au moins 1 relecture approuvée** par un autre membre
5. La CI doit être verte (à partir du sprint 4)
6. Fusion en **Squash and merge**, puis supprimer la branche

Relecteur : on vérifie que ça compile, que le critère d'acceptation Jira est rempli et qu'aucun secret (mot de passe, clé) n'est dans le code.

## 4. Conventions de code

- Java 21, Spring Boot 3, package racine : `com.bloodlink.<service>`
- Structure d'un service : `controller/`, `service/`, `repository/`, `entity/`, `dto/`, `config/`, `event/`
- Pas de secrets dans le code : utiliser des variables d'environnement
- Chaque service a son propre `README.md` court (rôle, port, endpoints)

## 5. Résoudre un conflit

```bash
git checkout main && git pull
git checkout feature/SCRUM-XX-...
git merge main        # résoudre les conflits dans l'éditeur
git add . && git commit
git push
```

En cas de doute, demander sur le groupe avant de forcer quoi que ce soit (`git push --force` interdit sur `main`).
