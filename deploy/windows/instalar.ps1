# Installs Vestigium for the current Windows user, without administrator rights.
# Downloads a Java runtime and PostgreSQL (checked against pinned SHA-256 hashes),
# creates the database, asks for the two login passwords and adds a Startup shortcut.
# Run again with the same folder to update the app; data and passwords are kept.
param([string]$Destino = (Join-Path $env:USERPROFILE 'Vestigium'))

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$Kit = $PSScriptRoot
$Downloads = @(
  @{ Name = 'jre'; Url = 'https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jre_x64_windows_hotspot_25.0.5.1_2.zip'
     Sha256 = '3260a1b9899f30ac80d737daafc053042c525249f52d066101fbf81d78d73f25' },
  @{ Name = 'pgsql'; Url = 'https://get.enterprisedb.com/postgresql/postgresql-18.6-1-windows-x64-binaries.zip'
     Sha256 = 'fbe23da234ee31547bf8a36d29dfd81e82b849df2d2b78d2eecb43d360252f8c' }
)

function New-Secret([int]$Length) {
  $chars = 'abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789'.ToCharArray()
  $bytes = New-Object byte[] $Length
  [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
  return -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
}

function Read-Password([string]$Prompt) {
  while ($true) {
    $first = Read-Host -AsSecureString $Prompt
    $second = Read-Host -AsSecureString 'Repita a senha'
    $a = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($first))
    $b = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($second))
    if ($a -ne $b) { Write-Host 'As senhas nao conferem.'; continue }
    if ($a.Length -lt 8) { Write-Host 'Use pelo menos 8 caracteres.'; continue }
    # Values go into a Java properties file, where a backslash is an escape character.
    return $a.Replace('\', '\\')
  }
}

Write-Host "Instalando o Vestigium em $Destino"
New-Item -ItemType Directory -Force -Path $Destino, (Join-Path $Destino 'app'), (Join-Path $Destino 'scripts'), (Join-Path $Destino 'logs') | Out-Null

# 1. Java runtime and PostgreSQL, verified before use.
foreach ($d in $Downloads) {
  $target = Join-Path $Destino $d.Name
  if (Test-Path $target) { continue }
  $zip = Join-Path $env:TEMP ($d.Name + '.zip')
  Write-Host "Baixando $($d.Name)..."
  Invoke-WebRequest -UseBasicParsing -Uri $d.Url -OutFile $zip
  $hash = (Get-FileHash -Algorithm SHA256 $zip).Hash.ToLowerInvariant()
  if ($hash -ne $d.Sha256) { Remove-Item $zip; throw "Download de $($d.Name) nao confere (SHA-256). Instalacao cancelada." }
  $tmp = Join-Path $env:TEMP ('vestigium-' + $d.Name)
  if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
  Expand-Archive -Path $zip -DestinationPath $tmp
  $inner = Get-ChildItem $tmp -Directory | Select-Object -First 1
  Move-Item $inner.FullName $target
  Remove-Item -Recurse -Force $tmp, $zip
}

# 2. App and scripts (always replaced, so running the installer again updates them).
Copy-Item (Join-Path $Kit 'app\vestigium.jar') (Join-Path $Destino 'app\vestigium.jar') -Force
Copy-Item (Join-Path $Kit 'scripts\*.ps1') (Join-Path $Destino 'scripts') -Force
Copy-Item (Join-Path $Kit 'LEIA-ME.txt') $Destino -Force
. (Join-Path $Destino 'scripts\comum.ps1')

# 3. Settings and passwords, only on the first installation.
if (-not (Test-Path $EnvFile)) {
  $dbPassword = New-Secret 32
  Write-Host ''
  Write-Host 'Senha do usuario OPERADOR (voce: lanca e consulta):'
  $operator = Read-Password 'Senha do operador'
  Write-Host 'Senha do usuario CONSULTA (chefe: so consulta):'
  $viewer = Read-Password 'Senha da consulta'
  $content = @(
    "DB_URL=jdbc:postgresql://127.0.0.1:$DbPort/vestigium",
    'DB_USERNAME=vestigium',
    "DB_PASSWORD=$dbPassword",
    "SERVER_PORT=$AppPort",
    'SERVER_ADDRESS=0.0.0.0',
    'VESTIGIUM_OPERATOR_USER=operador',
    "VESTIGIUM_OPERATOR_PASSWORD=$operator",
    'VESTIGIUM_VIEWER_USER=consulta',
    "VESTIGIUM_VIEWER_PASSWORD=$viewer",
    'logging.file.name=logs/vestigium.log'
  )
  [IO.File]::WriteAllLines($EnvFile, $content, (New-Object Text.UTF8Encoding $false))
  # Only the current user may read the passwords.
  icacls $EnvFile /inheritance:r /grant:r "$($env:USERNAME):(R,W)" | Out-Null
}

# 4. Database cluster, only on the first installation.
if (-not (Test-Path (Join-Path $Data 'PG_VERSION'))) {
  $pwFile = Join-Path $env:TEMP 'vestigium-pw.txt'
  [IO.File]::WriteAllText($pwFile, (Read-EnvValue 'DB_PASSWORD'))
  try {
    & (Join-Path $PgBin 'initdb.exe') -D $Data -U vestigium --pwfile=$pwFile -A scram-sha-256 -E UTF8 --locale-provider=builtin --builtin-locale=C.UTF-8
    if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar o banco (initdb)' }
  } finally { Remove-Item $pwFile -ErrorAction SilentlyContinue }
  Add-Content (Join-Path $Data 'postgresql.conf') "`nport = $DbPort`nlisten_addresses = 'localhost'"
  Start-Postgres
  $env:PGPASSWORD = Read-EnvValue 'DB_PASSWORD'
  & (Join-Path $PgBin 'createdb.exe') -h 127.0.0.1 -p $DbPort -U vestigium vestigium
  Remove-Item Env:\PGPASSWORD
  if ($LASTEXITCODE -ne 0) { throw 'Falha ao criar o banco vestigium' }
}

# 5. Start with Windows: a shortcut in the user's Startup folder.
$startup = [Environment]::GetFolderPath('Startup')
$shell = New-Object -ComObject WScript.Shell
foreach ($link in @(
    @{ Path = (Join-Path $startup 'Vestigium.lnk'); Args = '-SemNavegador' },
    @{ Path = (Join-Path ([Environment]::GetFolderPath('Desktop')) 'Vestigium.lnk'); Args = '' })) {
  $shortcut = $shell.CreateShortcut($link.Path)
  $shortcut.TargetPath = 'powershell.exe'
  $shortcut.Arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$(Join-Path $Destino 'scripts\iniciar.ps1')`" $($link.Args)"
  $shortcut.WorkingDirectory = $Destino
  $shortcut.Save()
}

# 6. Start now.
Get-AppProcess | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
& (Join-Path $Destino 'scripts\iniciar.ps1')

$ip = (Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
  Where-Object { $_.IPAddress -notlike '127.*' -and $_.IPAddress -notlike '169.254.*' } |
  Select-Object -First 1).IPAddress
Write-Host ''
Write-Host 'Pronto. Neste PC: http://127.0.0.1:8080'
if ($ip) { Write-Host "Outros PCs da rede: http://$($ip):8080 (usuario consulta)" }
Write-Host 'Se o Windows perguntar sobre o firewall para o Java, permita em redes privadas.'
