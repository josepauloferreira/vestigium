# Shared settings for the Vestigium scripts. Windows PowerShell 5.1 compatible.
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

# Installed layout: <Root>\scripts\comum.ps1, so the root is one level up.
$Root = Split-Path -Parent $PSScriptRoot

$Jre = Join-Path $Root 'jre'
$PgBin = Join-Path $Root 'pgsql\bin'
$Data = Join-Path $Root 'dados'
$Logs = Join-Path $Root 'logs'
$Backups = Join-Path $Root 'backups'
$Jar = Join-Path $Root 'app\vestigium.jar'
$EnvFile = Join-Path $Root '.env'
$DbPort = 5433
$AppPort = 8080

function Read-EnvValue([string]$Name) {
  foreach ($line in Get-Content -Path $EnvFile -Encoding UTF8) {
    if ($line -match "^\s*$Name=(.*)$") { return $Matches[1] }
  }
  throw "Valor $Name nao encontrado em $EnvFile"
}

function Test-Postgres {
  # Redirected stderr of a native command becomes an error record in PowerShell 5.1,
  # which 'Stop' would turn into a failure; only the exit code matters here.
  $previous = $ErrorActionPreference
  $ErrorActionPreference = 'Continue'
  try {
    & (Join-Path $PgBin 'pg_ctl.exe') status -D $Data *> $null
    return ($LASTEXITCODE -eq 0)
  } finally { $ErrorActionPreference = $previous }
}

function Start-Postgres {
  if (Test-Postgres) { return }
  New-Item -ItemType Directory -Force -Path $Logs | Out-Null
  # Never pipe pg_ctl start: the server it launches inherits the pipe, and
  # PowerShell would wait for that pipe to close, that is, forever.
  & (Join-Path $PgBin 'pg_ctl.exe') start -w -D $Data -l (Join-Path $Logs 'postgres.log')
  if ($LASTEXITCODE -ne 0) { throw 'O banco de dados nao iniciou. Veja logs\postgres.log' }
}

function Stop-Postgres {
  if (Test-Postgres) {
    & (Join-Path $PgBin 'pg_ctl.exe') stop -w -D $Data -m fast
  }
}

# Creates the "vestigium" database when it is missing, so a failed installation heals
# on the next start or installer run.
function Initialize-Database {
  $env:PGPASSWORD = Read-EnvValue 'DB_PASSWORD'
  try {
    $exists = & (Join-Path $PgBin 'psql.exe') -h 127.0.0.1 -p $DbPort -U vestigium -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = 'vestigium'"
    if ($LASTEXITCODE -ne 0) { throw 'Nao consegui conectar ao banco de dados' }
    if ("$exists".Trim() -ne '1') {
      & (Join-Path $PgBin 'createdb.exe') -h 127.0.0.1 -p $DbPort -U vestigium vestigium
      if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar o banco vestigium' }
    }
  } finally {
    Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
  }
}

function Get-AppProcess {
  Get-CimInstance Win32_Process -Filter "Name = 'javaw.exe' OR Name = 'java.exe'" |
    Where-Object { $_.CommandLine -like '*vestigium.jar*' }
}

function Test-AppHealthy {
  try {
    $r = Invoke-WebRequest -UseBasicParsing -TimeoutSec 3 -Uri "http://127.0.0.1:$AppPort/actuator/health"
    return ($r.StatusCode -eq 200)
  } catch { return $false }
}

function Invoke-Backup {
  New-Item -ItemType Directory -Force -Path $Backups | Out-Null
  $env:PGPASSWORD = Read-EnvValue 'DB_PASSWORD'
  try {
    $file = Join-Path $Backups ('vestigium-' + (Get-Date -Format 'yyyy-MM-dd_HHmm') + '.dump')
    & (Join-Path $PgBin 'pg_dump.exe') -h 127.0.0.1 -p $DbPort -U vestigium -F c -f $file vestigium
    if ($LASTEXITCODE -ne 0) { throw 'Falha no backup (pg_dump)' }
    # A dump that pg_restore cannot list is not a backup.
    & (Join-Path $PgBin 'pg_restore.exe') --list $file *> $null
    if ($LASTEXITCODE -ne 0) { Remove-Item $file; throw 'Backup gerado esta corrompido' }
    # Keep the 60 most recent backups.
    Get-ChildItem $Backups -Filter 'vestigium-*.dump' | Sort-Object Name -Descending |
      Select-Object -Skip 60 | Remove-Item
    return $file
  } finally {
    Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
  }
}
