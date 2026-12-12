$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force target/classes | Out-Null
$sources = @(Get-ChildItem src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& javac -encoding UTF-8 --release 17 -cp 'lib/*' -d target/classes $sources
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed.' }
Copy-Item src/main/resources/* target/classes -Recurse -Force
if (!$env:DB_URL -and ($env:USE_LOCAL_MYSQL -eq "1" -or (Test-Path "data/mysql-configured"))) { . "$PSScriptRoot/scripts/mysql-local.ps1" }
& java -cp 'target/classes;lib/*' com.closetmuse.Main
