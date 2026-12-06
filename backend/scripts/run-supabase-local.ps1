# Arranca el backend en tu maquina conectado a la base de Supabase.
# Uso (desde la carpeta backend):  .\scripts\run-supabase-local.ps1
# La contrasena de la base se pide al arrancar y no se guarda en ningun archivo.

param(
    # Host del "Session pooler" (Supabase > boton Connect > Session pooler).
    [string]$PoolerHost = $env:SIGEM_SUPABASE_POOLER_HOST,
    [string]$ProjectRef = "spomfsxrptccnxtugftg"
)

if (-not $PoolerHost) {
    $PoolerHost = Read-Host "Host del Session pooler (ej: aws-0-sa-east-1.pooler.supabase.com)"
}

$env:SIGEM_DB_URL = "jdbc:postgresql://${PoolerHost}:5432/postgres?sslmode=require"
$env:SIGEM_DB_USERNAME = "postgres.$ProjectRef"

if (-not $env:SIGEM_DB_PASSWORD) {
    $secure = Read-Host "Contrasena de la base de Supabase" -AsSecureString
    $env:SIGEM_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringAuto(
        [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
}

$jwtLen = 0
if ($env:SIGEM_JWT_SECRET_BASE64) { try { $jwtLen = [Convert]::FromBase64String($env:SIGEM_JWT_SECRET_BASE64).Length } catch {} }
if ($jwtLen -lt 48 -or $jwtLen -gt 63) {
    # Secreto aleatorio para esta ejecucion: al reiniciar, hay que volver a iniciar sesion en la app.
    # JwtUtil (HS384) exige entre 48 y 63 bytes.
    $bytes = New-Object byte[] 48
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $env:SIGEM_JWT_SECRET_BASE64 = [Convert]::ToBase64String($bytes)
}

Set-Location (Join-Path $PSScriptRoot "..")
# La salida tambien queda en target\supabase-run.log para poder revisar errores.
New-Item -ItemType Directory -Force target | Out-Null
.\mvnw.cmd spring-boot:run 2>&1 | Tee-Object -FilePath target\supabase-run.log
