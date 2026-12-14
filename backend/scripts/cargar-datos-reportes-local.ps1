# Limpia inconsistencias y carga 90 días de actividad de prueba en la base LOCAL (Docker, sigem_dev).
# Nunca apunta a Supabase: ejecuta el SQL dentro del contenedor local de Postgres.
# Uso (desde backend/):  .\scripts\cargar-datos-reportes-local.ps1
param(
    [string]$Contenedor = "backend-db-1",
    [string]$Base = "sigem_dev"
)
$ErrorActionPreference = "Stop"

if ($Base -ne "sigem_dev") {
    throw "Este script solo corre sobre la base local sigem_dev."
}
$estado = docker inspect -f "{{.State.Running}}" $Contenedor 2>$null
if ($estado -ne "true") {
    throw "El contenedor $Contenedor no esta corriendo. Levantalo con .\scripts\run-local-docker.ps1"
}

$usuario = (docker exec $Contenedor printenv POSTGRES_USER).Trim()
$sql = Join-Path $PSScriptRoot "datos-demo-reportes.sql"
# Se copia el archivo al contenedor (pasarlo por la tubería de PowerShell rompe las tildes)
docker cp $sql "${Contenedor}:/tmp/datos-demo-reportes.sql" | Out-Null
docker exec -e PGCLIENTENCODING=UTF8 $Contenedor psql -U $usuario -d $Base -v ON_ERROR_STOP=1 -f /tmp/datos-demo-reportes.sql
if ($LASTEXITCODE -ne 0) { throw "La carga fallo (codigo $LASTEXITCODE). No se aplico ningun cambio." }
Write-Host "Listo: datos limpios y actividad de 90 dias cargada en $Base." -ForegroundColor Green
