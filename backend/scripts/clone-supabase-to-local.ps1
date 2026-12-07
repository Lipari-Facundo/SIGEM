# Clona el esquema public de Supabase (esquema + datos + flyway_schema_history) en la base LOCAL sigem_dev.
# Supabase solo se LEE (pg_dump). La base local sigem_dev se BORRA y se recrea.
# Uso (desde la carpeta backend, con Docker encendido y el backend local APAGADO):
#   .\scripts\clone-supabase-to-local.ps1                 # dump de Supabase + restore local
#   .\scripts\clone-supabase-to-local.ps1 -SkipDump       # restaura el ultimo dump guardado, sin conectarse a Supabase
# La contrasena de Supabase se pide al arrancar y no se guarda. El dump queda en %LOCALAPPDATA%\sigem\dumps (fuera del repo).
# Despues: .\scripts\run-local-docker.ps1 (sin -Seed). Flyway aplica solo las migraciones nuevas de tu rama.

param(
    [string]$PoolerHost = $env:SIGEM_SUPABASE_POOLER_HOST,
    [string]$ProjectRef = "spomfsxrptccnxtugftg",
    [switch]$SkipDump,
    [string]$DumpFile = (Join-Path $env:LOCALAPPDATA "sigem\dumps\supabase-public.dump")
)

$ErrorActionPreference = "Stop"
$LocalDb = "sigem_dev"

docker info *> $null
if ($LASTEXITCODE -ne 0) { throw "Docker no responde. Abri Docker Desktop, espera a que diga 'Running' y volve a correr el script." }

# Contenedor "db" del docker-compose.yml de backend (encendido o apagado).
$container = docker ps -a --filter "label=com.docker.compose.project=backend" --filter "label=com.docker.compose.service=db" --format "{{.Names}}" | Select-Object -First 1
if (-not $container) { throw "No existe el PostgreSQL local. Corre una vez .\scripts\run-local-docker.ps1 para crearlo y volve a intentar." }
if ((docker inspect -f "{{.State.Running}}" $container) -ne "true") {
    Write-Host "Encendiendo el PostgreSQL local ($container)..."
    docker start $container | Out-Null
}
$ready = $false
for ($i = 0; $i -lt 30; $i++) {
    docker exec $container pg_isready -U sigem *> $null
    if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    Start-Sleep -Seconds 1
}
if (-not $ready) { throw "El PostgreSQL local no respondio en 30 s." }

if (Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue) {
    throw "Hay un backend escuchando en el puerto 8081. Apagalo antes de clonar (usa conexiones a sigem_dev)."
}

New-Item -ItemType Directory -Force (Split-Path $DumpFile) | Out-Null

if (-not $SkipDump) {
    if (-not $PoolerHost) {
        $PoolerHost = Read-Host "Host del Session pooler de Supabase (ej: aws-0-sa-east-1.pooler.supabase.com)"
    }
    if ($PoolerHost -match '^(localhost|127\.)') { throw "El origen debe ser Supabase, no la base local." }

    $secure = Read-Host "Contrasena de la base de Supabase (solo lectura: pg_dump)" -AsSecureString
    $env:PGPASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
        [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
    try {
        Write-Host "Leyendo Supabase con pg_dump (esquema public)..."
        # -e PGPASSWORD sin valor: Docker toma la variable del entorno actual, no queda en la linea de comandos.
        docker exec -e PGPASSWORD $container pg_dump `
            "host=$PoolerHost port=5432 dbname=postgres user=postgres.$ProjectRef sslmode=require" `
            --schema=public --no-owner --no-privileges --format=custom --file=/tmp/supabase-public.dump
        if ($LASTEXITCODE -ne 0) { throw "pg_dump fallo. Revisa host, contrasena y que el pooler sea el Session pooler." }
    } finally {
        Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    }
    docker cp "${container}:/tmp/supabase-public.dump" $DumpFile | Out-Null
    docker exec $container rm -f /tmp/supabase-public.dump
    Write-Host "Dump guardado en $DumpFile"
} elseif (-not (Test-Path $DumpFile)) {
    throw "No existe $DumpFile. Corre el script sin -SkipDump primero."
}

Write-Host "Recreando la base local $LocalDb en $container..."
docker exec $container psql -U sigem -d postgres -v ON_ERROR_STOP=1 -q `
    -c "DROP DATABASE IF EXISTS $LocalDb WITH (FORCE)" -c "CREATE DATABASE $LocalDb TEMPLATE template0"
if ($LASTEXITCODE -ne 0) { throw "No se pudo recrear $LocalDb." }
# El dump trae CREATE SCHEMA public: se borra el vacio para que el restore lo cree.
docker exec $container psql -U sigem -d $LocalDb -q -c "DROP SCHEMA public CASCADE"

docker cp $DumpFile "${container}:/tmp/restore.dump" | Out-Null
docker exec $container pg_restore -U sigem -d $LocalDb --no-owner --no-privileges --single-transaction --exit-on-error /tmp/restore.dump
$restoreExit = $LASTEXITCODE
docker exec $container rm -f /tmp/restore.dump
if ($restoreExit -ne 0) { throw "pg_restore fallo; $LocalDb quedo vacia. Revisa el error de arriba." }

Write-Host "Clon listo. Filas por tabla principal:"
docker exec $container psql -U sigem -d $LocalDb -c "SELECT 'usuarios' tabla, count(*) FROM usuarios UNION ALL SELECT 'moviles', count(*) FROM moviles UNION ALL SELECT 'equipos_medicos', count(*) FROM equipos_medicos UNION ALL SELECT 'incidentes', count(*) FROM incidentes UNION ALL SELECT 'guardias', count(*) FROM guardias"
docker exec $container psql -U sigem -d $LocalDb -tAc "SELECT 'Version Flyway: ' || max(version) FROM flyway_schema_history WHERE success"
Write-Host "Ahora: .\scripts\run-local-docker.ps1 (sin -Seed). Los usuarios y contrasenas son los de Supabase."
