# Replaces ALL current data with a backup. Takes a safety backup of the current data first.
param([Parameter(Mandatory = $true)][string]$Arquivo)
. (Join-Path $PSScriptRoot 'comum.ps1')

if (-not (Test-Path $Arquivo)) { throw "Arquivo nao encontrado: $Arquivo" }
Write-Host "Isto vai SUBSTITUIR todos os dados atuais pelo backup:"
Write-Host "  $Arquivo"
if ((Read-Host 'Digite RESTAURAR para continuar') -ne 'RESTAURAR') { Write-Host 'Cancelado.'; exit 1 }

Start-Postgres
$safety = Invoke-Backup
Write-Host "Copia de seguranca dos dados atuais: $safety"

Get-AppProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
$env:PGPASSWORD = Read-EnvValue 'DB_PASSWORD'
try {
  $psql = Join-Path $PgBin 'psql.exe'
  & $psql -h 127.0.0.1 -p $DbPort -U vestigium -d postgres -v ON_ERROR_STOP=1 -c 'DROP DATABASE IF EXISTS vestigium WITH (FORCE)' -c 'CREATE DATABASE vestigium OWNER vestigium'
  if ($LASTEXITCODE -ne 0) { throw 'Falha ao recriar o banco' }
  & (Join-Path $PgBin 'pg_restore.exe') -h 127.0.0.1 -p $DbPort -U vestigium -d vestigium --exit-on-error $Arquivo
  if ($LASTEXITCODE -ne 0) { throw "Falha ao restaurar. Os dados anteriores estao em $safety" }
} finally {
  Remove-Item Env:\PGPASSWORD -ErrorAction SilentlyContinue
}
Write-Host 'Restaurado. Iniciando o Vestigium...'
& (Join-Path $PSScriptRoot 'iniciar.ps1')
