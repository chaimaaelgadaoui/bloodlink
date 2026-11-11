<#
  Définit le mot de passe PostgreSQL de notification-postgres dans infra/.env (ignoré par Git).
  Saisie masquée : le mot de passe n'apparaît ni à l'écran, ni dans l'historique, ni dans les logs.
  À lancer dans VOTRE terminal PowerShell :   .\infra\set-notification-password.ps1
  Les autres lignes de infra/.env sont conservées.
#>
$ErrorActionPreference = 'Stop'
$envPath = Join-Path $PSScriptRoot '.env'

function Read-PlainSecret([string]$prompt) {
    $secure = Read-Host -Prompt $prompt -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
}

$p1 = Read-PlainSecret 'Nouveau mot de passe notification-postgres'
$p2 = Read-PlainSecret 'Confirmer le mot de passe'

if ($p1 -ne $p2)                 { throw 'Les deux saisies ne correspondent pas. Rien n''a été écrit.' }
if ($p1.Length -lt 12)           { throw 'Minimum 12 caractères. Rien n''a été écrit.' }
if ($p1 -match "['\r\n]")        { throw 'Les apostrophes et retours à la ligne sont interdits (format .env). Rien n''a été écrit.' }

$keep = @()
if (Test-Path $envPath) {
    $keep = Get-Content -Path $envPath | Where-Object { $_ -notmatch '^\s*NOTIFICATION_DB_(NAME|USERNAME|PASSWORD)\s*=' }
}
$lines = @($keep) + @(
    'NOTIFICATION_DB_NAME=notification_db',
    'NOTIFICATION_DB_USERNAME=notification_user',
    "NOTIFICATION_DB_PASSWORD='$p1'"
)
# UTF-8 sans BOM (un BOM corromprait la première clé du .env)
[IO.File]::WriteAllText($envPath, (($lines -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))
$p1 = $null; $p2 = $null

Write-Host "OK : $envPath mis à jour (mot de passe non affiché)."
Write-Host 'ATTENTION : si le volume notification-postgres-data existe déjà, PostgreSQL ignore ce nouveau mot de passe (il n''est lu qu''à la 1re initialisation). Voir la procédure ALTER USER dans le rapport.'
