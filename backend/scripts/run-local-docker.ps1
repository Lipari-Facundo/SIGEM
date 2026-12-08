# Arranca el backend en tu maquina contra un PostgreSQL local en Docker (no toca Supabase).
# Uso (desde la carpeta backend):
#   .\scripts\run-local-docker.ps1          # arranca
#   .\scripts\run-local-docker.ps1 -Seed    # primera vez: crea admin/admin123 y el catalogo de inventario
# Requiere Docker Desktop encendido. La base queda en el contenedor "db" del docker-compose.yml (puerto 5433).
# Para apagar la base sin perder datos: docker compose stop db

param(
    [switch]$Seed
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

# Contrasena local: se genera una vez y se guarda fuera del repo.
$secretDir = Join-Path $env:LOCALAPPDATA "sigem"
$secretFile = Join-Path $secretDir "local-db-password"
if (-not $env:POSTGRES_PASSWORD) {
    if (-not (Test-Path $secretFile)) {
        New-Item -ItemType Directory -Force $secretDir | Out-Null
        $bytes = New-Object byte[] 24
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        [Convert]::ToBase64String($bytes).Replace("+", "a").Replace("/", "b").Replace("=", "") |
            Set-Content -NoNewline $secretFile
    }
    $env:POSTGRES_PASSWORD = (Get-Content -Raw $secretFile).Trim()
}
if (-not $env:POSTGRES_DB) { $env:POSTGRES_DB = "sigem_dev" }
if (-not $env:POSTGRES_PORT) { $env:POSTGRES_PORT = "5433" }

docker compose up -d db
if ($LASTEXITCODE -ne 0) { throw "No se pudo levantar PostgreSQL. Esta Docker Desktop encendido?" }

# Esperar a que PostgreSQL acepte conexiones.
$ready = $false
for ($i = 0; $i -lt 30; $i++) {
    docker compose exec -T db pg_isready -U sigem -d $env:POSTGRES_DB *> $null
    if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    Start-Sleep -Seconds 1
}
if (-not $ready) { throw "PostgreSQL no respondio en 30 s (docker compose logs db)." }

$env:SIGEM_DB_URL = "jdbc:postgresql://localhost:$($env:POSTGRES_PORT)/$($env:POSTGRES_DB)?options=-c%20timezone=UTC"
$env:SIGEM_DB_USERNAME = "sigem"
# Sin Brevo configurado, la contraseña temporal de los usuarios nuevos se escribe en target\local-run.log (solo local).
if (-not $env:SIGEM_MAIL_LOG_CREDENCIALES) { $env:SIGEM_MAIL_LOG_CREDENCIALES = "true" }
$env:SIGEM_DB_PASSWORD = $env:POSTGRES_PASSWORD

# Secreto JWT aleatorio por ejecucion (HS384 exige 48-63 bytes): al reiniciar hay que volver a loguearse.
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:SIGEM_JWT_SECRET_BASE64 = [Convert]::ToBase64String($bytes)

$runArgs = @("spring-boot:run")
if ($Seed) { $runArgs += "-Dspring-boot.run.profiles=bootstrap" }

New-Item -ItemType Directory -Force target | Out-Null
.\mvnw.cmd @runArgs 2>&1 | Tee-Object -FilePath target\local-run.log
