# APLICA EN PRODUCCION (Supabase) la limpieza y la carga de demostracion de produccion-limpieza-y-demo.sql.
# Conserva admin + lara@gmail.com + pammluna00@gmail.com + benjac20100@gmail.com; borra a los demas usuarios
# y la actividad; crea usuarios demo @sigem.com (Demo1234) y carga 180 dias de actividad.
# Todo corre en UNA transaccion: si algo falla, produccion queda exactamente como estaba.
# Uso (desde la carpeta backend, con Docker Desktop abierto):
#   .\scripts\aplicar-limpieza-produccion.ps1
# Requisitos: un backup de HOY hecho con .\scripts\backup-supabase.ps1.

param(
    [string]$PoolerHost = $env:SIGEM_SUPABASE_POOLER_HOST,
    [string]$ProjectRef = "spomfsxrptccnxtugftg",
    [string]$CarpetaBackups = (Join-Path $env:USERPROFILE "SIGEM-backups")
)

$ErrorActionPreference = "Stop"

# 1. Backup de hoy obligatorio
$hoy = Get-Date -Format "yyyyMMdd"
$backup = Get-ChildItem -Path $CarpetaBackups -Filter "sigem-produccion-$hoy-*.sql" -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending | Select-Object -First 1
if (-not $backup) {
    throw "No hay un backup de hoy en $CarpetaBackups. Corre primero .\scripts\backup-supabase.ps1"
}
Write-Host "Backup de hoy encontrado: $($backup.FullName)" -ForegroundColor Green

docker info *> $null
if ($LASTEXITCODE -ne 0) { throw "Docker no responde. Abri Docker Desktop, espera a que diga 'Running' y volve a correr el script." }
$container = docker ps -a --filter "label=com.docker.compose.project=backend" --filter "label=com.docker.compose.service=db" --format "{{.Names}}" | Select-Object -First 1
if (-not $container) { throw "No existe el PostgreSQL local de Docker (se usa su psql). Corre una vez .\scripts\run-local-docker.ps1" }
if ((docker inspect -f "{{.State.Running}}" $container) -ne "true") { docker start $container | Out-Null; Start-Sleep -Seconds 3 }

# 2. Datos de conexion
if (-not $PoolerHost) {
    $PoolerHost = Read-Host "Host del Session pooler de Supabase (ej: aws-0-sa-east-1.pooler.supabase.com)"
}
$PoolerHost = $PoolerHost.Trim()
if ($PoolerHost -notmatch 'pooler\.supabase\.com$') { throw "El host debe ser el del Session pooler de Supabase (termina en pooler.supabase.com)." }

# 3. Confirmacion escrita
Write-Host ""
Write-Host "ATENCION: esto BORRA en PRODUCCION todos los usuarios salvo admin y las 3 cuentas indicadas," -ForegroundColor Yellow
Write-Host "y toda la actividad (incidentes, guardias, controles, reposiciones), y carga datos de demostracion." -ForegroundColor Yellow
$confirmacion = Read-Host "Para continuar escribi exactamente: LIMPIAR PRODUCCION"
if ($confirmacion -cne "LIMPIAR PRODUCCION") { Write-Host "Cancelado. No se cambio nada."; exit 1 }

$sql = Join-Path $PSScriptRoot "produccion-limpieza-y-demo.sql"
$log = Join-Path $CarpetaBackups ("limpieza-produccion-" + (Get-Date -Format "yyyyMMdd-HHmm") + ".log")
docker cp $sql "${container}:/tmp/produccion-limpieza-y-demo.sql" | Out-Null

$secure = Read-Host "Contrasena de la base de Supabase (no se muestra al escribir)" -AsSecureString
$env:PGPASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
    [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
try {
    Write-Host "Aplicando en produccion (puede tardar uno o dos minutos)..."
    # Los avisos de psql salen por stderr: con "Stop" PowerShell 5.1 los trataria como error y cortaria.
    $ErrorActionPreference = "Continue"
    docker exec -e PGPASSWORD -e PGCLIENTENCODING=UTF8 $container psql `
        "host=$PoolerHost port=5432 dbname=postgres user=postgres.$ProjectRef sslmode=require" `
        -v ON_ERROR_STOP=1 -f /tmp/produccion-limpieza-y-demo.sql 2>&1 | Tee-Object -FilePath $log
    $codigo = $LASTEXITCODE
    $ErrorActionPreference = "Stop"
} finally {
    Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue
    docker exec $container rm -f /tmp/produccion-limpieza-y-demo.sql | Out-Null
}

Write-Host ""
if ($codigo -ne 0) {
    Write-Host "Fallo (codigo $codigo). La transaccion se deshizo: produccion quedo como estaba." -ForegroundColor Red
    Write-Host "Detalle guardado en $log"
    exit $codigo
}
Write-Host "Listo: produccion limpia y con datos de demostracion." -ForegroundColor Green
Write-Host "Usuarios demo: <usuario>@sigem.com con contrasena Demo1234 (el resumen de arriba lista las cuentas)."
Write-Host "Registro guardado en $log"
