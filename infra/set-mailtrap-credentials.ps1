<#
  Définit les identifiants SMTP Mailtrap du notification-service dans infra/.env (ignoré par Git).
  Saisie masquée : rien n'apparaît à l'écran, dans l'historique ni dans les logs.
  À lancer dans VOTRE terminal PowerShell :   .\infra\set-mailtrap-credentials.ps1
  Les identifiants se trouvent dans Mailtrap : Email Testing > Inboxes > SMTP Settings.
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

$user = Read-PlainSecret 'Username Mailtrap (SMTP)'
$pass = Read-PlainSecret 'Password Mailtrap (SMTP)'

if ([string]::IsNullOrWhiteSpace($user) -or [string]::IsNullOrWhiteSpace($pass)) { throw 'Username et password sont obligatoires. Rien n''a été écrit.' }
if (($user + $pass) -match "['\r\n]")                                           { throw 'Les apostrophes et retours à la ligne sont interdits (format .env). Rien n''a été écrit.' }

$keep = @()
if (Test-Path $envPath) {
    $keep = Get-Content -Path $envPath | Where-Object { $_ -notmatch '^\s*NOTIFICATION_MAIL_(USERNAME|PASSWORD)\s*=' }
}
$lines = @($keep) + @(
    "NOTIFICATION_MAIL_USERNAME='$user'",
    "NOTIFICATION_MAIL_PASSWORD='$pass'"
)
# UTF-8 sans BOM (un BOM corromprait la première clé du .env)
[IO.File]::WriteAllText($envPath, (($lines -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))
$user = $null; $pass = $null

Write-Host "OK : $envPath mis à jour (identifiants non affichés)."
Write-Host 'Pour appliquer : cd infra ; docker compose --profile notification up -d notification-service'
