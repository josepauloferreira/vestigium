# Starts the database and the app, makes the daily backup and opens the browser.
param([switch]$SemNavegador)
. (Join-Path $PSScriptRoot 'comum.ps1')

Start-Postgres
Initialize-Database

# One backup per day, taken at the first start of the day.
$today = 'vestigium-' + (Get-Date -Format 'yyyy-MM-dd') + '_*.dump'
if (-not (Get-ChildItem $Backups -Filter $today -ErrorAction SilentlyContinue)) {
  try { Invoke-Backup | Out-Null } catch { Add-Content (Join-Path $Logs 'backup.log') "$(Get-Date) $_" }
}

if (-not (Get-AppProcess)) {
  $java = Join-Path $Jre 'bin\javaw.exe'
  # The app writes its log to logs\vestigium.log (logging.file.name in .env).
  Start-Process -FilePath $java -WorkingDirectory $Root -ArgumentList @('-Xmx512m', '-jar', "`"$Jar`"")
}

# The work PC takes about 45 s to start the app, so wait up to 3 minutes.
Write-Host 'Iniciando o Vestigium (pode levar 1 minuto)...'
for ($i = 0; $i -lt 180 -and -not (Test-AppHealthy); $i++) {
  if ($i -gt 5 -and -not (Get-AppProcess)) {
    throw 'O Vestigium fechou ao iniciar. Veja o fim de logs\vestigium.log'
  }
  Start-Sleep -Seconds 1
}
if (-not (Test-AppHealthy)) { throw 'O Vestigium nao respondeu em 3 minutos. Veja logs\vestigium.log' }

if (-not $SemNavegador) { Start-Process "http://127.0.0.1:$AppPort" }
