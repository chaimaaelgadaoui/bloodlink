#!/usr/bin/env python3
# Alertes OWASP ZAP -> issues GitHub « securite » [SCRUM-272].
#
# Boucle de feedback : chaque alerte du scan DAST devient une tache dans le backlog.
#   - une issue par alerte (regle ZAP + cible), jamais de doublon : une empreinte cachee
#     <!-- zap-empreinte: ... --> dans le texte de l'issue permet de la retrouver au scan suivant ;
#   - alerte deja suivie par une issue ouverte : rien a faire ;
#   - issue fermee comme corrigee (completed) et alerte revenue : l'issue est rouverte (regression) ;
#   - issue fermee comme justifiee (not planned) : risque accepte, rien a faire ;
#   - les exceptions IGNORE de .zap/rules.tsv sont respectees (meme regle que la barriere).
#
# Usage (dans le job DAST, apres le scan, depuis la racine du depot) :
#   python3 .github/scripts/zap-vers-issues.py
# Le script lit les rapports JSON du dossier fixe rapport-dast/ (ecrit par .zap/run-dast.sh) et les
# exceptions de .zap/rules.tsv : aucun chemin de fichier ne vient de l'exterieur.
# Variables : GH_TOKEN (droit issues: write), GITHUB_REPOSITORY, CIBLE (staging|demo),
#   ZAP_RISQUE_MIN (defaut 1 = LOW ; 0 inclut les alertes INFO), LIEN_RUN (lien du run),
#   SIMULATION=1 (affiche ce qui serait fait, sans rien creer).
# Securite : l'issue ne contient ni preuve (evidence), ni en-tetes, ni cookie : seulement la regle,
#   l'URL, la methode et le parametre. Le jeton n'est jamais affiche.

import glob
import html
import json
import os
import re
import sys
import urllib.error
import urllib.parse
import urllib.request

API_GITHUB = os.environ.get("API_GITHUB_URL", "https://api.github.com")
ETIQUETTE = "securite"
RISQUES = {"3": "HIGH", "2": "MEDIUM", "1": "LOW", "0": "INFO"}
# Delais de correction de docs/gestion-vulnerabilites.md, section 1.
DELAIS = {"3": "7 jours", "2": "30 jours", "1": "90 jours", "0": "à l'occasion"}
MAX_INSTANCES = 5
DOSSIER_RAPPORTS = "rapport-dast"  # dossier fixe des rapports JSON de ZAP
REGLES = os.path.join(".zap", "rules.tsv")
CONFIANCES = {"0": "faux positif", "1": "faible", "2": "moyenne", "3": "haute", "4": "confirmée"}


class Github:
    def __init__(self, depot, jeton, simulation):
        self.depot, self.simulation = depot, simulation
        self.entetes = {"Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}
        if jeton:
            self.entetes["Authorization"] = f"Bearer {jeton}"

    def appel(self, methode, chemin, donnees=None):
        url = chemin if chemin.startswith("http") else f"{API_GITHUB}/repos/{self.depot}{chemin}"
        corps = json.dumps(donnees).encode("utf-8") if donnees is not None else None
        requete = urllib.request.Request(url, data=corps, method=methode, headers=self.entetes)
        if corps:
            requete.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(requete, timeout=30) as r:
                lien = r.headers.get("Link", "")
                texte = r.read().decode("utf-8")
                return (json.loads(texte) if texte else None), lien
        except urllib.error.HTTPError as e:
            raise RuntimeError(f"{methode} {chemin.split('?')[0]} : HTTP {e.code}") from None

    def ecrire(self, methode, chemin, donnees):
        if self.simulation:
            print(f"[simulation] {methode} {chemin} {donnees.get('title') or donnees.get('state') or ''}")
            return {"number": 0, "html_url": "(simulation)"}
        return self.appel(methode, chemin, donnees)[0]

    def issues_securite(self):
        """Toutes les issues « securite » (ouvertes et fermees), sans les PR."""
        url, issues = f"/issues?labels={ETIQUETTE}&state=all&per_page=100", []
        for _ in range(50):
            page, lien = self.appel("GET", url)
            issues += [i for i in page if "pull_request" not in i]
            m = re.search(r'<([^>]+)>;\s*rel="next"', lien)
            if not m:
                break
            url = m.group(1)
        return issues

    def creer_etiquette(self):
        try:
            self.appel("GET", f"/labels/{ETIQUETTE}")
        except RuntimeError:
            self.ecrire("POST", "/labels", {"name": ETIQUETTE, "color": "b60205",
                                            "description": "Alerte ou faille de sécurité à traiter"})


def lire_regles(chemin):
    """Exceptions IGNORE de .zap/rules.tsv : (id de regle, regex d'URL ou None)."""
    ignores = []
    if not os.path.exists(chemin):
        return ignores
    with open(chemin, encoding="utf-8") as f:
        lignes = [l.rstrip("\n") for l in f if l.strip() and not l.startswith("#")]
    for champs in (l.split("\t") for l in lignes):
        if len(champs) >= 2 and champs[1] == "IGNORE":
            ignores.append((champs[0], champs[2] if len(champs) > 2 and champs[2] else None))
    return ignores


def texte_simple(valeur, limite=1500):
    """Le texte de ZAP contient du HTML : on garde le texte seul."""
    t = html.unescape(re.sub(r"<[^>]+>", " ", valeur or ""))
    t = "\n".join(" ".join(morceau.split()) for morceau in t.splitlines() if morceau.strip())
    return t if len(t) <= limite else t[:limite] + " …"


def ignoree(regle, instance, ignores):
    """Instance couverte par une exception IGNORE (regle + regex d'URL facultative) ?"""
    uri = instance.get("uri", "")
    return any(r == regle and (rx is None or re.search(rx, uri)) for r, rx in ignores)


def alertes_du_rapport(chemin, ignores, risque_min):
    """(alerte, instances restantes) d'un rapport ZAP, au-dessus du seuil et hors exceptions."""
    with open(chemin, encoding="utf-8") as f:
        sites = json.load(f).get("site", [])
    for site in sites:
        for a in site.get("alerts", []):
            if int(a.get("riskcode", "0")) < risque_min:
                continue
            instances = [i for i in a.get("instances", []) if not ignoree(a["pluginid"], i, ignores)]
            if instances:
                yield a, instances


def alertes(rapports, ignores, risque_min, cible):
    """Alertes a suivre, regroupees par empreinte (regle ZAP + cible + nom du rapport)."""
    trouvees = {}
    for chemin in rapports:
        nom_rapport = os.path.splitext(os.path.basename(chemin))[0]
        for a, instances in alertes_du_rapport(chemin, ignores, risque_min):
            empreinte = f"{a['pluginid']}:{cible}:{nom_rapport}"
            if empreinte in trouvees:
                trouvees[empreinte]["instances"].extend(instances)
            else:
                trouvees[empreinte] = dict(a, instances=instances, rapport=nom_rapport)
    return trouvees


def titre(a, cible):
    return f"[ZAP] {a.get('name') or a.get('alert')} ({RISQUES[a['riskcode']]}, {cible})"


def corps(a, empreinte, cible, lien_run):
    risque = RISQUES[a["riskcode"]]
    lignes = [
        f"<!-- zap-empreinte: {empreinte} -->",
        "Issue créée automatiquement par le scan DAST OWASP ZAP (boucle de feedback, SCRUM-272).",
        "",
        "| | |",
        "| --- | --- |",
        f"| Règle ZAP | [{a['pluginid']}](https://www.zaproxy.org/docs/alerts/{a['pluginid']}/) |",
        f"| Gravité | **{risque}** (confiance : {CONFIANCES.get(str(a.get('confidence', '')), '—')}) |",
        f"| CWE | {('CWE-' + a['cweid']) if a.get('cweid') not in (None, '', '-1', '0') else '—'} |",
        f"| Cible | {cible} (rapport `{a['rapport']}`) |",
        f"| Délai de correction | {DELAIS[a['riskcode']]} (docs/gestion-vulnerabilites.md) |",
    ]
    if lien_run:
        lignes.append(f"| Scan | [run GitHub Actions]({lien_run}) |")
    lignes += ["", f"### URL concernées ({len(a['instances'])})", ""]
    for i in a["instances"][:MAX_INSTANCES]:
        param = f" — paramètre `{i['param']}`" if i.get("param") else ""
        lignes.append(f"- `{i.get('method', 'GET')} {i.get('uri', '')}`{param}")
    if len(a["instances"]) > MAX_INSTANCES:
        lignes.append(f"- … et {len(a['instances']) - MAX_INSTANCES} autres (voir le rapport HTML du run)")
    lignes += [
        "", "### Description", "", texte_simple(a.get("desc")),
        "", "### Correction proposée par ZAP", "", texte_simple(a.get("solution")),
        "", "### Pour fermer cette issue", "",
        "- **Corrigée** : la PR de correction contient `Closes #<numéro>` ; au scan suivant, l'alerte a disparu.",
        "- **Faux positif ou risque accepté** : ajouter la ligne `IGNORE` dans `.zap/rules.tsv` et au registre de "
        "`docs/gestion-vulnerabilites.md`, puis fermer l'issue avec **Close as not planned** et la justification.",
    ]
    return "\n".join(lignes)


def main():
    rapports = sorted(glob.glob(os.path.join(DOSSIER_RAPPORTS, "*.json")))
    if not rapports:
        print(f"Aucun rapport ZAP (JSON) dans {DOSSIER_RAPPORTS}/ : rien a faire.")
        return
    cible = os.environ.get("CIBLE", "staging")
    simulation = os.environ.get("SIMULATION") == "1"
    gh = Github(os.environ.get("GITHUB_REPOSITORY", "chaimaaelgadaoui/bloodlink"),
                os.environ.get("GH_TOKEN", ""), simulation)
    a_suivre = alertes(rapports, lire_regles(REGLES),
                       int(os.environ.get("ZAP_RISQUE_MIN", "1")), cible)

    gh.creer_etiquette()
    existantes = {}
    for issue in gh.issues_securite():
        m = re.search(r"<!-- zap-empreinte: (\S+) -->", issue.get("body") or "")
        if m:
            existantes[m.group(1)] = issue

    lien_run = os.environ.get("LIEN_RUN", "")
    bilan = {"creees": [], "rouvertes": [], "deja_suivies": [], "justifiees": []}
    for empreinte, a in sorted(a_suivre.items(), key=lambda e: -int(e[1]["riskcode"])):
        issue = existantes.get(empreinte)
        if issue is None:
            nouvelle = gh.ecrire("POST", "/issues", {"title": titre(a, cible), "labels": [ETIQUETTE],
                                                     "body": corps(a, empreinte, cible, lien_run)})
            bilan["creees"].append((nouvelle["number"], titre(a, cible)))
        elif issue["state"] == "open":
            bilan["deja_suivies"].append((issue["number"], issue["title"]))
        elif issue.get("state_reason") == "not_planned":
            bilan["justifiees"].append((issue["number"], issue["title"]))
        else:
            gh.ecrire("PATCH", f"/issues/{issue['number']}", {"state": "open"})
            gh.ecrire("POST", f"/issues/{issue['number']}/comments",
                      {"body": f"L'alerte est revenue au scan {cible} ({lien_run or 'voir le run'}) : issue rouverte."})
            bilan["rouvertes"].append((issue["number"], issue["title"]))

    print("## Alertes ZAP -> issues « securite »\n")
    print(f"{len(a_suivre)} alerte(s) suivie(s) sur la cible {cible}.\n")
    print("| Action | Issues |\n| --- | --- |")
    noms = {"creees": "Créées", "rouvertes": "Rouvertes (régression)",
            "deja_suivies": "Déjà suivies (ouvertes)", "justifiees": "Justifiées (not planned)"}
    for cle, nom in noms.items():
        liste = ", ".join(f"#{n}" for n, _ in bilan[cle]) or "—"
        print(f"| {nom} | {liste} |")


if __name__ == "__main__":
    try:
        main()
    except RuntimeError as e:
        print(f"::error::{e}", file=sys.stderr)
        sys.exit(1)
