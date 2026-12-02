<#
.SYNOPSIS
    Lance un service Spring Boot en local avec les secrets de infra/.env [SCRUM-103].
.DESCRIPTION
    Les secrets (mot de passe de la base, cle JWT, cles de chiffrement...) ne sont plus ecrits dans le code :
    ils sont lus dans infra/.env (jamais commite). Docker Compose lit ce fichier tout seul, mais pas
    "mvnw spring-boot:run" : ce script charge infra/.env dans la fenetre, puis lance le service.
    Les valeurs ne sont jamais affichees.
.EXAMPLE
    .\infra\lancer-service.ps1 api-gateway
    .\infra\lancer-service.ps1 donor-service
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$Service
)

$racine = Split-Path -Parent $PSScriptRoot
$fichierEnv = Join-Path $PSScriptRoot '.env'
if (-not (Test-Path $fichierEnv)) {
    throw "infra/.env introuvable : copier infra/.env.example vers infra/.env et le remplir (voir README, section Secrets)"
}

$nombre = 0
foreach ($ligne in Get-Content $fichierEnv) {
    if ($ligne -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2].Trim().Trim('"'), 'Process')
        $nombre++
    }
}

$dossier = Join-Path $racine $Service
if (-not (Test-Path (Join-Path $dossier 'mvnw.cmd'))) {
    throw "Service introuvable : $Service (exemples : api-gateway, auth-service, donor-service)"
}

Write-Host "Lancement de $Service avec $nombre variable(s) de infra/.env (valeurs non affichees)"
$host.UI.RawUI.WindowTitle = $Service
Set-Location $dossier
& .\mvnw.cmd spring-boot:run
