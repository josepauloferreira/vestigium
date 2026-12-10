# Stops the app and then the database.
. (Join-Path $PSScriptRoot 'comum.ps1')

Get-AppProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
Stop-Postgres
Write-Host 'Vestigium parado.'
