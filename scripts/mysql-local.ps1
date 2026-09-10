# Start a dedicated MySQL instance for this project without changing MySQL80.
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$mysqlBase = if ($env:MYSQL_HOME) { $env:MYSQL_HOME } else { 'C:\Program Files\MySQL\MySQL Server 8.0' }
$serverExe = Join-Path $mysqlBase 'bin\mysqld.exe'
$clientExe = Join-Path $mysqlBase 'bin\mysql.exe'
if (!(Test-Path -LiteralPath $serverExe)) { throw 'MySQL Server 8 is required. Install MySQL or set MYSQL_HOME to its installation folder. See README.md.' }
$dataRoot = Join-Path $projectRoot 'data'
$mysqlData = Join-Path $dataRoot 'mysql'
$connectionFile = Join-Path $dataRoot 'mysql-connection.json'
$adminFile = Join-Path $dataRoot 'mysql-admin.cnf'
$serverFile = Join-Path $dataRoot 'mysql-server.cnf'
$completeFile = Join-Path $dataRoot 'mysql-configured'
$mysqlPort = 3307
New-Item -ItemType Directory -Force $dataRoot | Out-Null
function Test-MusePort {
    $socket = New-Object Net.Sockets.TcpClient
    try { $attempt = $socket.BeginConnect('127.0.0.1', $mysqlPort, $null, $null); if (!$attempt.AsyncWaitHandle.WaitOne(250)) { return $false }; $socket.EndConnect($attempt); return $true } catch { return $false } finally { $socket.Dispose() }
}
if (!(Test-Path -LiteralPath (Join-Path $mysqlData 'auto.cnf'))) {
    if (Test-MusePort) { throw 'Port 3307 is already used by another program. Stop that program or configure an external DB_URL.' }
    Write-Host 'Preparing the project MySQL database (first run only)...'
    & $serverExe --no-defaults --initialize-insecure "--basedir=$mysqlBase" "--datadir=$mysqlData" "--log-error=$dataRoot/mysql-initialize.log"
    if ($LASTEXITCODE -ne 0) { throw 'MySQL initialization failed. See data/mysql-initialize.log.' }
}
if (!(Test-Path -LiteralPath $connectionFile)) {
    $appSecret = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
    $rootSecret = [Guid]::NewGuid().ToString('N') + [Guid]::NewGuid().ToString('N')
    @{ url = "jdbc:mysql://127.0.0.1:$mysqlPort/closet_muse?sslMode=REQUIRED&serverTimezone=Asia/Kolkata"; user = 'closet_muse'; password = $appSecret; rootPassword = $rootSecret } | ConvertTo-Json | Set-Content -LiteralPath $connectionFile -Encoding ASCII
}
$credentials = Get-Content -LiteralPath $connectionFile -Raw | ConvertFrom-Json
$serverText = @"
[mysqld]
basedir=$($mysqlBase.Replace('\','/'))
datadir=$($mysqlData.Replace('\','/'))
port=$mysqlPort
bind-address=127.0.0.1
mysqlx=OFF
skip-log-bin
log-error=$($dataRoot.Replace('\','/'))/mysql-server.log
pid-file=$($dataRoot.Replace('\','/'))/mysql.pid
character-set-server=utf8mb4
collation-server=utf8mb4_unicode_ci
"@
$serverText | Set-Content -LiteralPath $serverFile -Encoding ASCII
if (!(Test-MusePort)) {
    Start-Process -FilePath $serverExe -ArgumentList ('--defaults-file="' + $serverFile + '"') -WorkingDirectory $projectRoot -WindowStyle Hidden | Out-Null
    $ready = $false
    for ($attempt = 0; $attempt -lt 80; $attempt++) { if (Test-MusePort) { $ready=$true; break }; Start-Sleep -Milliseconds 250 }
    if (!$ready) { throw 'MySQL did not start. See data/mysql-server.log.' }
}
$adminText = @"
[client]
host=127.0.0.1
port=$mysqlPort
user=root
password=$($credentials.rootPassword)
protocol=TCP
"@
$adminText | Set-Content -LiteralPath $adminFile -Encoding ASCII
if (!(Test-Path -LiteralPath $completeFile)) {
    # Prove we are connected to this project's isolated data directory before setup.
    $actualData = & $clientExe --no-defaults --no-login-paths --host=127.0.0.1 "--port=$mysqlPort" --user=root --protocol=TCP --connect-timeout=5 --batch --skip-column-names --execute='SELECT @@datadir' 2>$null
    if ($LASTEXITCODE -ne 0) {
        $actualData = & $clientExe "--defaults-file=$adminFile" --no-login-paths --batch --skip-column-names --execute='SELECT @@datadir' 2>$null
        if ($LASTEXITCODE -ne 0) { throw 'Unable to authenticate this project MySQL instance. Existing MySQL databases were not changed.' }
        $usePassword = $true
    } else { $usePassword = $false }
    if ([IO.Path]::GetFullPath(($actualData | Select-Object -Last 1)).TrimEnd('\','/') -ine [IO.Path]::GetFullPath($mysqlData).TrimEnd('\','/')) { throw 'Port 3307 belongs to a different MySQL data directory. Setup stopped.' }
    $setupSql = "CREATE DATABASE IF NOT EXISTS closet_muse CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci; CREATE USER IF NOT EXISTS 'closet_muse'@'localhost' IDENTIFIED BY '$($credentials.password)'; GRANT SELECT,INSERT,UPDATE,DELETE,CREATE,ALTER,REFERENCES ON closet_muse.* TO 'closet_muse'@'localhost'; ALTER USER 'root'@'localhost' IDENTIFIED BY '$($credentials.rootPassword)';"
    if ($usePassword) { $setupSql | & $clientExe "--defaults-file=$adminFile" --no-login-paths } else { $setupSql | & $clientExe --no-defaults --no-login-paths --host=127.0.0.1 "--port=$mysqlPort" --user=root --protocol=TCP }
    if ($LASTEXITCODE -ne 0) { throw 'Project MySQL account setup failed.' }
    'configured' | Set-Content -LiteralPath $completeFile -Encoding ASCII
}
$env:DB_URL = $credentials.url
$env:DB_USER = $credentials.user
$env:DB_PASSWORD = $credentials.password
$env:IMPORT_H2 = 'true'
Write-Host "MySQL ready on 127.0.0.1:$mysqlPort. Database: closet_muse"
