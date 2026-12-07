# Carga datos demo en la base LOCAL (Docker, sigem_dev) con el backend local corriendo.
# Uso (desde la carpeta backend, con .\scripts\run-local-docker.ps1 ya arrancado):
#   .\scripts\seed-local-demo.ps1
# Crea usuarios de todos los roles y moviles via la API (mismas validaciones que la app) y despues
# corre seed_demo_equipos_medicos.sql dentro del contenedor. Es idempotente: lo que ya existe se saltea.
# Solo apunta a localhost; nunca usar contra Supabase.

param(
    [string]$Api = "http://localhost:8081/api",
    [string]$AdminPassword = "admin123",
    [string]$DemoPassword = "Demo1234"
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if ($Api -notmatch '^http://(localhost|127\.0\.0\.1)[:/]') { throw "Este seed solo se ejecuta contra un backend local." }

$login = Invoke-RestMethod -Method Post -Uri "$Api/auth/login" -ContentType "application/json" `
    -Body (@{ username = "admin"; password = $AdminPassword } | ConvertTo-Json)
$headers = @{ Authorization = "Bearer $($login.token)" }

function Invoke-Crear($ruta, $body, $etiqueta) {
    try {
        Invoke-RestMethod -Method Post -Uri "$Api/$ruta" -Headers $headers -ContentType "application/json; charset=utf-8" `
            -Body ([Text.Encoding]::UTF8.GetBytes(($body | ConvertTo-Json))) | Out-Null
        Write-Host "  + $etiqueta"
    } catch {
        $msg = $_.ErrorDetails.Message
        if ($msg -match "ya est|Ya existe") { Write-Host "  = $etiqueta (ya existia)" } else { throw "Fallo al crear ${etiqueta}: $msg" }
    }
}

Write-Host "Usuarios (contrasena: $DemoPassword)"
$usuarios = @(
    @("jefe",     "Laura",    "Gomez",     "JEF"),
    @("coord",    "Martin",   "Ruiz",      "COORD_ENF"),
    @("enf1",     "Sofia",    "Perez",     "ENF"),
    @("enf2",     "Diego",    "Fernandez", "ENF"),
    @("enf3",     "Carla",    "Lopez",     "ENF"),
    @("enf4",     "Tomas",    "Diaz",      "ENF"),
    @("despacho", "Valeria",  "Sosa",      "DES"),
    @("director", "Ricardo",  "Molina",    "DIR")
)
$dni = 30000001
foreach ($u in $usuarios) {
    Invoke-Crear "usuarios" @{
        username = $u[0]; password = $DemoPassword; nombre = $u[1]; apellido = $u[2]
        dni = "$dni"; email = "$($u[0])@sigem.local"; telefono = "11-5555-$($dni % 10000)"
        rol = $u[3]; activo = $true; disponible = $true
    } "$($u[0]) ($($u[3]))"
    $dni++
}

Write-Host "Moviles"
$hoy = (Get-Date).ToString("yyyy-MM-dd")
$moviles = @(
    @("M-101", "AB101CD", "AMBULANCIA_UTIM",     "Mercedes-Benz", "Sprinter", 2022, "Base Centro", "OPERATIVO"),
    @("M-102", "AB102CD", "AMBULANCIA_UTIM",     "Renault",       "Master",   2021, "Base Norte",  "OPERATIVO"),
    @("M-103", "AB103CD", "AMBULANCIA_TRASLADO", "Fiat",          "Ducato",   2020, "Base Centro", "OPERATIVO"),
    @("M-104", "AB104CD", "AMBULANCIA_TRASLADO", "Peugeot",       "Boxer",    2019, "Base Sur",    "OPERATIVO"),
    @("M-105", "AB105CD", "VEHICULO_APOYO",      "Toyota",        "Hilux",    2023, "Base Norte",  "EN_MANTENIMIENTO"),
    @("M-106", "AB106CD", "AMBULANCIA_UTIM",     "Iveco",         "Daily",    2018, "Base Sur",    "FUERA_DE_SERVICIO")
)
foreach ($m in $moviles) {
    Invoke-Crear "moviles" @{
        numeroInterno = $m[0]; patente = $m[1]; tipoMovil = $m[2]; marca = $m[3]; modelo = $m[4]; anio = $m[5]
        baseOperativa = $m[6]; estadoMovil = $m[7]; fechaRegistro = $hoy; kilometrajeActual = 50000; capacidadPacientes = 1
    } "$($m[0]) $($m[2]) $($m[7])"
}

Write-Host "Equipos medicos (seed_demo_equipos_medicos.sql)"
$container = docker ps --filter "publish=5433" --format "{{.Names}}" | Select-Object -First 1
if (-not $container) { throw "No encuentro el contenedor de PostgreSQL en el puerto 5433." }
Get-Content -Raw scripts\seed_demo_equipos_medicos.sql |
    docker exec -i $container psql -U sigem -d sigem_dev -v ON_ERROR_STOP=1 -q
if ($LASTEXITCODE -ne 0) { throw "El seed SQL fallo (ver mensaje arriba)." }
Write-Host "Listo."
