# =====================================================================
# Cree deploy/helm/values-secrets.local.yaml pour les tests sur kind [SCRUM-107]
# - mots de passe des bases et de Redis : generes au hasard (32 caracteres hexadecimaux)
# - secrets de l'application : recopies depuis infra/.env (memes valeurs que Docker Compose)
# Le fichier est ignore par Git. AUCUNE valeur n'est affichee.
# Usage (depuis la racine du depot) : powershell -ExecutionPolicy Bypass -File deploy\helm\creer-secrets-local.ps1
# =====================================================================
$ErrorActionPreference = "Stop"
$racine = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$envFile = Join-Path $racine "infra\.env"
$sortie = Join-Path $PSScriptRoot "values-secrets.local.yaml"

function Aleatoire {
    $octets = New-Object byte[] 16
    $rng = New-Object System.Security.Cryptography.RNGCryptoServiceProvider
    $rng.GetBytes($octets)
    return ($octets | ForEach-Object { $_.ToString("x2") }) -join ""
}

# Lecture de infra/.env (lignes NOM=valeur, sans afficher les valeurs)
$envVals = @{}
if (Test-Path $envFile) {
    foreach ($ligne in Get-Content $envFile) {
        if ($ligne -match '^\s*([A-Z0-9_]+)\s*=(.*)$') {
            $envVals[$matches[1]] = $matches[2].Trim().Trim('"').Trim("'")
        }
    }
} else {
    Write-Host "infra/.env introuvable : seuls les mots de passe d'infrastructure seront crees."
}

$secrets = [ordered]@{
    "postgres-admin-password" = Aleatoire
    "db-password-auth"         = Aleatoire
    "db-password-donor"        = Aleatoire
    "db-password-request"      = Aleatoire
    "db-password-center"       = Aleatoire
    "db-password-loyalty"      = Aleatoire
    "db-password-notification" = Aleatoire
    "redis-gateway-password"   = Aleatoire
}
$depuisEnv = [ordered]@{
    # [RS256] cles generees par GenererClesJwt dans infra/.env
    "jwt-cle-privee"             = "JWT_CLE_PRIVEE"
    "jwt-cle-publique"           = "JWT_CLE_PUBLIQUE"
    "totp-cle-chiffrement"       = "TOTP_CLE_CHIFFREMENT"
    "donnees-cle-chiffrement"    = "DONNEES_CLE_CHIFFREMENT"
    "notification-mail-password" = "NOTIFICATION_MAIL_PASSWORD"
    "gmail-adresse"              = "GMAIL_ADRESSE"
    "gmail-mot-de-passe-app"     = "GMAIL_MOT_DE_PASSE_APP"
    "admin-email"                = "ADMIN_EMAIL"
    "admin-mot-de-passe"         = "ADMIN_MOT_DE_PASSE"
}
foreach ($cle in $depuisEnv.Keys) {
    $nom = $depuisEnv[$cle]
    if ($envVals.ContainsKey($nom) -and $envVals[$nom]) { $secrets[$cle] = $envVals[$nom] }
}

$lignes = @("# Genere par creer-secrets-local.ps1 - NE PAS COMMITER", "secrets:")
foreach ($cle in $secrets.Keys) {
    $valeur = ([string]$secrets[$cle]).Replace("'", "''")
    $lignes += "  ${cle}: '$valeur'"
}
# UTF-8 sans BOM (lisible par Helm)
[IO.File]::WriteAllText($sortie, ($lignes -join "`n") + "`n", (New-Object System.Text.UTF8Encoding($false)))

Write-Host ("Fichier cree : {0}" -f $sortie)
Write-Host ("Cles ecrites ({0}) : {1}" -f $secrets.Count, ($secrets.Keys -join ", "))
