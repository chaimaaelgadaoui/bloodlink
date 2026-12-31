#!/usr/bin/env python3
# Indicateurs de securite de BloodLink [SCRUM-272].
#
# Lecture seule : ce script ne modifie rien. Il lit trois sources et calcule, pour deux dates,
# l'etat de la securite du depot :
#   1. Dependabot (API GitHub)     : alertes ouvertes par gravite, corrigees, justifiees, delai moyen ;
#   2. SonarQube Cloud (API Sonar) : vulnerabilites et Security Hotspots de la branche main ;
#   3. Issues GitHub "securite"    : ouvertes, fermees, delai moyen de traitement.
# Les deux dates sont "avant" (DATE_AVANT, par defaut la veille de N-22) et "maintenant".
# L'etat "avant" est recalcule a partir des dates de creation et de fermeture de chaque alerte,
# et de l'historique des mesures de SonarQube Cloud.
#
# Sorties : un tableau Markdown (sortie standard, pour la page du run) et un fichier JSON.
# Une source illisible (jeton sans le droit, API en panne) est signalee dans le tableau,
# sans faire echouer le run : les autres indicateurs restent publies.
#
# Variables d'environnement :
#   GITHUB_REPOSITORY  proprietaire/depot (fourni par GitHub Actions)
#   GH_TOKEN           jeton en lecture seule (voir docs/indicateurs.md)
#   SONAR_PROJECT_KEY  cle du projet SonarQube Cloud
#   SONAR_TOKEN        optionnel : le projet est public, l'API se lit sans jeton
#   DATE_AVANT         date ISO 8601 de l'etat "avant" (ex. 2026-12-30T23:59:59Z)
#   SORTIE_JSON        fichier JSON a ecrire (defaut : indicateurs.json)
# Securite : aucun jeton n'est affiche ; les messages d'erreur ne reprennent pas les en-tetes.

import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone

# Adresses modifiables pour les tests (serveur local) ; en production, les valeurs par defaut.
API_GITHUB = os.environ.get("API_GITHUB_URL", "https://api.github.com")
API_SONAR = os.environ.get("API_SONAR_URL", "https://sonarcloud.io")
GRAVITES = ["critical", "high", "medium", "low"]
ETIQUETTE = "securite"


def date_iso(texte):
    """'2026-12-30T23:59:59Z' -> datetime UTC (None si vide)."""
    if not texte:
        return None
    return datetime.fromisoformat(texte.replace("Z", "+00:00")).astimezone(timezone.utc)


def lire_json(url, entetes):
    """GET -> (donnees, lien vers la page suivante). Leve RuntimeError sans divulguer le jeton."""
    requete = urllib.request.Request(url, headers=entetes)
    try:
        with urllib.request.urlopen(requete, timeout=30) as reponse:
            suivant = None
            lien = reponse.headers.get("Link", "")
            m = re.search(r'<([^>]+)>;\s*rel="next"', lien)
            if m:
                suivant = m.group(1)
            return json.loads(reponse.read().decode("utf-8")), suivant
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"HTTP {e.code}") from None
    except urllib.error.URLError as e:
        raise RuntimeError(f"reseau : {e.reason}") from None


def lire_pages(url, entetes, limite=50):
    """Toutes les pages d'une liste de l'API GitHub (pagination par l'en-tete Link)."""
    resultats = []
    for _ in range(limite):
        donnees, url = lire_json(url, entetes)
        resultats.extend(donnees)
        if not url:
            break
    return resultats


def jours(debut, fin):
    return (fin - debut).total_seconds() / 86400


def moyenne(valeurs):
    return round(sum(valeurs) / len(valeurs), 1) if valeurs else None


# ---------------------------------------------------------------- 1. Dependabot

def fermeture_dependabot(alerte):
    """Date et nature de la fermeture d'une alerte : corrigee, justifiee, ou (None, None) si ouverte."""
    if alerte.get("fixed_at"):
        return date_iso(alerte["fixed_at"]), "corrigee"
    if alerte.get("dismissed_at"):
        return date_iso(alerte["dismissed_at"]), "justifiee"
    if alerte.get("auto_dismissed_at"):
        return date_iso(alerte["auto_dismissed_at"]), "justifiee"
    if alerte.get("state") != "open":
        # Fermee sans date connue : on prend la derniere mise a jour.
        return date_iso(alerte.get("updated_at")), "corrigee" if alerte.get("state") == "fixed" else "justifiee"
    return None, None


def etat_dependabot(alertes, date):
    ouvertes = {g: 0 for g in GRAVITES}
    corrigees = justifiees = 0
    delais = []
    for a in alertes:
        creee = date_iso(a["created_at"])
        if creee > date:
            continue
        fermee, nature = fermeture_dependabot(a)
        if fermee is None or fermee > date:
            gravite = (a.get("security_advisory") or {}).get("severity", "low")
            ouvertes[gravite if gravite in ouvertes else "low"] += 1
        elif nature == "corrigee":
            corrigees += 1
            delais.append(jours(creee, fermee))
        else:
            justifiees += 1
    return {
        "ouvertes": ouvertes,
        "total_ouvertes": sum(ouvertes.values()),
        "corrigees": corrigees,
        "justifiees": justifiees,
        "delai_moyen_correction_jours": moyenne(delais),
    }


def dependabot(depot, entetes, dates):
    alertes = lire_pages(
        f"{API_GITHUB}/repos/{depot}/dependabot/alerts?state=open,fixed,dismissed,auto_dismissed&per_page=100",
        entetes,
    )
    return {nom: etat_dependabot(alertes, d) for nom, d in dates.items()}


# ---------------------------------------------------------------- 2. SonarQube Cloud

METRIQUES_SONAR = ["vulnerabilities", "security_hotspots", "security_rating", "security_review_rating"]
NOTES = {"1.0": "A", "2.0": "B", "3.0": "C", "4.0": "D", "5.0": "E"}


def sonar(cle, jeton, dates):
    entetes = {"Accept": "application/json"}
    if jeton:
        entetes["Authorization"] = f"Bearer {jeton}"
    requete = urllib.parse.urlencode({
        "component": cle,
        "branch": "main",
        "metrics": ",".join(METRIQUES_SONAR),
        "ps": 1000,
    })
    donnees, _ = lire_json(f"{API_SONAR}/api/measures/search_history?{requete}", entetes)
    historique = {m["metric"]: m.get("history", []) for m in donnees.get("measures", [])}
    etats = {}
    for nom, date in dates.items():
        etat = {}
        for metrique in METRIQUES_SONAR:
            # Derniere analyse faite avant la date.
            valeur = None
            for point in historique.get(metrique, []):
                if date_iso(point["date"]) <= date and "value" in point:
                    valeur = point["value"]
            if valeur is not None and metrique.endswith("_rating"):
                valeur = NOTES.get(valeur, valeur)
            elif valeur is not None:
                valeur = int(float(valeur))
            etat[metrique] = valeur
        etats[nom] = etat
    return etats


# ---------------------------------------------------------------- 3. Issues "securite"

def etat_issues(issues, date):
    ouvertes = fermees = 0
    delais = []
    for i in issues:
        creee = date_iso(i["created_at"])
        if creee > date:
            continue
        fermee = date_iso(i.get("closed_at"))
        if fermee is None or fermee > date:
            ouvertes += 1
        else:
            fermees += 1
            delais.append(jours(creee, fermee))
    return {"ouvertes": ouvertes, "fermees": fermees, "delai_moyen_traitement_jours": moyenne(delais)}


def issues_securite(depot, entetes, dates):
    issues = lire_pages(
        f"{API_GITHUB}/repos/{depot}/issues?labels={ETIQUETTE}&state=all&per_page=100", entetes
    )
    issues = [i for i in issues if "pull_request" not in i]  # l'API melange issues et PR
    return {nom: etat_issues(issues, d) for nom, d in dates.items()}


# ---------------------------------------------------------------- Rapport

def valeur(v, suffixe=""):
    return "—" if v is None else f"{v}{suffixe}"


def evolution(avant, apres):
    if not isinstance(avant, (int, float)) or not isinstance(apres, (int, float)):
        return ""
    ecart = apres - avant
    if ecart == 0:
        return "="
    return f"{'+' if ecart > 0 else ''}{round(ecart, 1)}"


def ligne(nom, avant, apres, suffixe=""):
    return f"| {nom} | {valeur(avant, suffixe)} | {valeur(apres, suffixe)} | {evolution(avant, apres)} |"


def rapport(resultats, dates, erreurs, depot):
    av, ap = dates["avant"].strftime("%Y-%m-%d"), dates["maintenant"].strftime("%Y-%m-%d %H:%M UTC")
    lignes = [
        "## Indicateurs de sécurité",
        "",
        f"| Indicateur | Avant ({av}) | Maintenant ({ap}) | Évolution |",
        "| --- | --- | --- | --- |",
    ]
    d = resultats.get("dependabot")
    if d:
        a, m = d["avant"], d["maintenant"]
        lignes.append(ligne("**Dependabot : alertes ouvertes**", a["total_ouvertes"], m["total_ouvertes"]))
        for g in GRAVITES:
            lignes.append(ligne(f"   dont {g.upper()}", a["ouvertes"][g], m["ouvertes"][g]))
        lignes.append(ligne("Dependabot : alertes corrigées (total)", a["corrigees"], m["corrigees"]))
        lignes.append(ligne("Dependabot : alertes justifiées (total)", a["justifiees"], m["justifiees"]))
        lignes.append(ligne("Dependabot : délai moyen de correction", a["delai_moyen_correction_jours"],
                            m["delai_moyen_correction_jours"], " j"))
    else:
        lignes.append(f"| Dependabot | non disponible ({erreurs.get('dependabot')}) | | |")
    s = resultats.get("sonar")
    if s:
        a, m = s["avant"], s["maintenant"]
        lignes.append(ligne("**SonarQube Cloud : vulnérabilités ouvertes**", a["vulnerabilities"], m["vulnerabilities"]))
        lignes.append(ligne("SonarQube Cloud : Security Hotspots", a["security_hotspots"], m["security_hotspots"]))
        lignes.append(f"| SonarQube Cloud : note de sécurité | {valeur(a['security_rating'])} | "
                      f"{valeur(m['security_rating'])} | |")
        lignes.append(f"| SonarQube Cloud : note de revue des Hotspots | {valeur(a['security_review_rating'])} | "
                      f"{valeur(m['security_review_rating'])} | |")
    else:
        lignes.append(f"| SonarQube Cloud | non disponible ({erreurs.get('sonar')}) | | |")
    i = resultats.get("issues")
    if i:
        a, m = i["avant"], i["maintenant"]
        lignes.append(ligne(f"**Issues « {ETIQUETTE} » ouvertes**", a["ouvertes"], m["ouvertes"]))
        lignes.append(ligne(f"Issues « {ETIQUETTE} » fermées (total)", a["fermees"], m["fermees"]))
        lignes.append(ligne(f"Issues « {ETIQUETTE} » : délai moyen de traitement",
                            a["delai_moyen_traitement_jours"], m["delai_moyen_traitement_jours"], " j"))
    else:
        lignes.append(f"| Issues « {ETIQUETTE} » | non disponible ({erreurs.get('issues')}) | | |")
    lignes += [
        "",
        "Lecture seule. « Avant » est recalculé à partir des dates de création et de fermeture "
        "de chaque alerte (Dependabot, issues) et de l'historique des analyses (SonarQube Cloud). "
        f"Méthode : [docs/indicateurs.md](https://github.com/{depot}/blob/main/docs/indicateurs.md).",
    ]
    return "\n".join(lignes)


def main():
    depot = os.environ.get("GITHUB_REPOSITORY", "chaimaaelgadaoui/bloodlink")
    jeton = os.environ.get("GH_TOKEN", "")
    entetes = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
    if jeton:
        entetes["Authorization"] = f"Bearer {jeton}"
    try:
        avant = date_iso(os.environ.get("DATE_AVANT") or "2026-12-30T23:59:59Z")
    except ValueError:
        print("::error::DATE_AVANT invalide : format attendu 2026-12-30T23:59:59Z", file=sys.stderr)
        return 2
    dates = {
        "avant": avant,
        "maintenant": datetime.now(timezone.utc).replace(microsecond=0),
    }
    sources = {
        "dependabot": lambda: dependabot(depot, entetes, dates),
        "sonar": lambda: sonar(os.environ.get("SONAR_PROJECT_KEY", "chaimaaelgadaoui_bloodlink"),
                               os.environ.get("SONAR_TOKEN", ""), dates),
        "issues": lambda: issues_securite(depot, entetes, dates),
    }
    resultats, erreurs = {}, {}
    for nom, lire in sources.items():
        try:
            resultats[nom] = lire()
        except RuntimeError as e:
            erreurs[nom] = str(e)
            print(f"::warning::Indicateurs {nom} non disponibles : {e}", file=sys.stderr)

    with open(os.environ.get("SORTIE_JSON", "indicateurs.json"), "w", encoding="utf-8") as f:
        json.dump({"depot": depot,
                   "dates": {k: v.isoformat() for k, v in dates.items()},
                   "resultats": resultats, "erreurs": erreurs}, f, ensure_ascii=False, indent=2)
    print(rapport(resultats, dates, erreurs, depot))
    # Lecture seule et indicatif : jamais d'echec, sauf si aucune source n'a pu etre lue.
    return 1 if not resultats else 0


if __name__ == "__main__":
    sys.exit(main())
