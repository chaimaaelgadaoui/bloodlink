<#
  Définit l'adresse Gmail et le mot de passe d'application qui envoient les codes OTP (auth-service)
  dans infra/.env (ignoré par Git). Saisie masquée : rien n'apparaît à l'écran, dans l'historique ni dans les logs.
  À lancer une fois par machine, dans VOTRE terminal PowerShell :   .\infra\set-gmail-credentials.ps1
  Mot de passe d'application : https://myaccount.google.com/apppasswords (validation en deux étapes requise).
  Sans ces valeurs, auth-service fonctionne quand même : le code OTP s'affiche dans sa console.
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

$adresse = (Read-Host -Prompt 'Adresse Gmail qui envoie les codes (ex. bloodlink.equipe@gmail.com)').Trim()
# Google affiche le mot de passe d'application par groupes de 4 lettres : on retire les espaces
$pass = (Read-PlainSecret 'Mot de passe d''application Gmail (16 lettres)') -replace '\s', ''

if ($adresse -notmatch '^[^@\s]+@[^@\s]+\.[^@\s]+$') { throw 'Adresse e-mail invalide. Rien n''a été écrit.' }
if ([string]::IsNullOrWhiteSpace($pass))              { throw 'Le mot de passe est obligatoire. Rien n''a été écrit.' }
if (($adresse + $pass) -match "['`"\\\r\n]")          { throw 'Apostrophes, guillemets, antislash et retours à la ligne interdits. Rien n''a été écrit.' }

$keep = @()
if (Test-Path $envPath) {
    $keep = Get-Content -Path $envPath | Where-Object { $_ -notmatch '^\s*GMAIL_(ADRESSE|MOT_DE_PASSE_APP)\s*=' }
}
# Sans guillemets : le fichier est lu à la fois par Docker Compose et par Spring Boot (format .properties)
$lines = @($keep) + @(
    "GMAIL_ADRESSE=$adresse",
    "GMAIL_MOT_DE_PASSE_APP=$pass"
)
# UTF-8 sans BOM (un BOM corromprait la première clé du .env)
[IO.File]::WriteAllText($envPath, (($lines -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))
$pass = $null

Write-Host "OK : $envPath mis à jour (mot de passe non affiché)."
Write-Host 'Pour appliquer : redémarrer auth-service (cd auth-service ; .\mvnw.cmd spring-boot:run)'
