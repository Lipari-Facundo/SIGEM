# Backup completo del esquema public de PRODUCCION (Supabase): esquema + datos + flyway_schema_history.
# Supabase solo se LEE (pg_dump). No modifica nada.
# Uso (desde la carpeta backend, con Docker Desktop abierto):
#   .\scripts\backup-supabase.ps1
# Pide el host del Session pooler y la contrasena de la base (no se guardan).
# Deja dos archivos en C:\Users\<usuario>\SIGEM-backups (fuera del repo y de OneDrive: tiene datos personales):
#   sigem-produccion-AAAAMMDD-HHMM.sql   -> texto plano (se puede abrir o renombrar a .txt)
#   sigem-produccion-AAAAMMDD-HHMM.dump  -> formato de pg_restore (restauracion rapida)
# Ademas copia el .dump a %LOCALAPPDATA%\sigem\dumps para que clone-supabase-to-local.ps1 -SkipDump lo use.

param(
    [string]$PoolerHost = $env:SIGEM_SUPABASE_POOLER_HOST,
    [string]$ProjectRef = "spomfsxrptccnxtugftg",
    [string]$Carpeta = (Join-Path $env:USERPROFILE "SIGEM-backups")
)

$ErrorActionPreference = "Stop"

docker info *> $null
if ($LASTEXITCODE -ne 0) { throw "Docker no responde. Abri Docker Desktop, espera a que diga 'Running' y volve a correr el script." }

# Se usa el pg_dump del PostgreSQL local de Docker (no hace falta instalar nada).
$container = docker ps -a --filter "label=com.docker.compose.project=backend" --filter "label=com.docker.compose.service=db" --format "{{.Names}}" | Select-Object -First 1
if (-not $container) { throw "No existe el PostgreSQL local. Corre una vez .\scripts\run-local-docker.ps1 para crearlo y volve a intentar." }
if ((docker inspect -f "{{.State.Running}}" $container) -ne "true") {
    Write-Host "Encendiendo el PostgreSQL local ($container)..."
    docker start $container | Out-Null
    Start-Sleep -Seconds 3
}

if (-not $PoolerHost) {
    $PoolerHost = Read-Host "Host del Session pooler de Supabase (ej: aws-0-sa-east-1.pooler.supabase.com)"
}
$PoolerHost = $PoolerHost.Trim()
if ($PoolerHost -notmatch 'pooler\.supabase\.com$') { throw "El host debe ser el del Session pooler de Supabase (termina en pooler.supabase.com)." }

New-Item -ItemType Directory -Force $Carpeta | Out-Null
$sello = Get-Date -Format "yyyyMMdd-HHmm"
$archivoDump = Join-Path $Carpeta "sigem-produccion-$sello.dump"
$archivoSql = Join-Path $Carpeta "sigem-produccion-$sello.sql"

$secure = Read-Host "Contrasena de la base de Supabase (no se muestra al escribir)" -AsSecureString
$env:PGPASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
    [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
try {
    Write-Host "Leyendo produccion con pg_dump (puede tardar uno o dos minutos)..."
    # -e PGPASSWORD sin valor: Docker toma la variable del entorno actual, no queda en la linea de comandos.
    docker exec -e PGPASSWORD $container pg_dump `
        "host=$PoolerHost port=5432 dbname=postgres user=postgres.$ProjectRef sslmode=require" `
        --schema=public --no-owner --no-privileges --format=custom --file=/tmp/backup-produccion.dump
    if ($LASTEXITCODE -ne 0) { throw "pg_dump fallo. Revisa el host, la contrasena y que sea el 'Session pooler' (puerto 5432)." }
} finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
}

# El texto plano se genera del mismo dump, sin volver a conectarse a Supabase.
docker exec $container pg_restore --no-owner --no-privileges --file=/tmp/backup-produccion.sql /tmp/backup-produccion.dump
if ($LASTEXITCODE -ne 0) { throw "No se pudo generar el .sql a partir del dump." }
docker cp "${container}:/tmp/backup-produccion.dump" $archivoDump | Out-Null
docker cp "${container}:/tmp/backup-produccion.sql" $archivoSql | Out-Null
docker exec $container rm -f /tmp/backup-produccion.dump /tmp/backup-produccion.sql

# Copia para el ensayo local (clone-supabase-to-local.ps1 -SkipDump)
$dumpClon = Join-Path $env:LOCALAPPDATA "sigem\dumps\supabase-public.dump"
New-Item -ItemType Directory -Force (Split-Path $dumpClon) | Out-Null
Copy-Item $archivoDump $dumpClon -Force

$tablas = (Select-String -Path $archivoSql -Pattern '^COPY public\.' | Measure-Object).Count
$tamano = [Math]::Round((Get-Item $archivoSql).Length / 1MB, 2)
Write-Host ""
Write-Host "Backup listo." -ForegroundColor Green
Write-Host "  Texto plano: $archivoSql ($tamano MB, $tablas tablas con datos)"
Write-Host "  Formato pg_restore: $archivoDump"
Write-Host ""
Write-Host "Para restaurarlo en una base vacia: psql -d <base> -f `"$archivoSql`""
