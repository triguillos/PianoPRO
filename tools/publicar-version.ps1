# Pasa todas las pruebas, compila PianoPRO y publica el APK como nueva versión en GitHub Releases.
# Uso (desde la carpeta del proyecto):  powershell -ExecutionPolicy Bypass -File tools\publicar-version.ps1 [-Notas "Novedades..."]
# Requiere GitHub CLI con sesión iniciada:  winget install GitHub.cli ; gh auth login
param([string]$Notas = "")
$ErrorActionPreference = "Stop"
$Repo = "triguillos/PianoPRO"

$gradle = Get-Content "app\build.gradle.kts" -Raw
$version = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $version) { throw "No encuentro versionName en app\build.gradle.kts" }
$tag = "v$version"

# En Windows PowerShell 5.1 el stderr de gh ("release not found") se convierte en error y, con Stop, corta el script.
$ErrorActionPreference = "Continue"
gh release view $tag --repo $Repo 2>&1 | Out-Null
$existe = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = "Stop"
if ($existe) { throw "La versión $tag ya está publicada: sube versionCode y versionName antes." }

# Sin las pruebas en verde no se publica nada
.\gradlew.bat :core:test :app:assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Alguna prueba o la compilación ha fallado: no se publica" }

$apk = "app\build\outputs\apk\release\PianoPRO-$version.apk"
Copy-Item "app\build\outputs\apk\release\app-release.apk" $apk -Force

if (-not $Notas) { $Notas = "PianoPRO $version" }
gh release create $tag $apk --repo $Repo --title "PianoPRO $version" --notes $Notas
if ($LASTEXITCODE -ne 0) { throw "No se pudo publicar en GitHub" }
Write-Host "Publicada $tag. Los móviles la verán la próxima vez que abran PianoPRO."
