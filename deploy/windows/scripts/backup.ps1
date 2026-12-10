# Takes a backup now. Backups go to the "backups" folder; the 60 newest are kept.
. (Join-Path $PSScriptRoot 'comum.ps1')

Start-Postgres
$file = Invoke-Backup
Write-Host "Backup criado: $file"
