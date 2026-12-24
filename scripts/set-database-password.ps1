<#
.SYNOPSIS
  Step 5.1: saves the support_agent database password as the environment variable DB_PASSWORD.
.DESCRIPTION
  Logs in with the password first, and saves it only if the login works. Never shows the password.
#>
$ErrorActionPreference = 'Stop'
$Psql = 'C:\Program Files\PostgreSQL\16\bin\psql.exe'

<# .SYNOPSIS
  Tries to log in to the support_agent database. Returns $true if it works. #>
function Test-DatabasePassword([string]$Password) {
    $env:PGPASSWORD = $Password   # psql reads it from here, so it is not visible in the command
    try {
        & $Psql -w -h localhost -U support_agent -d support_agent -tAc 'SELECT 1' | Out-Null
        return $LASTEXITCODE -eq 0
    } finally {
        Remove-Item Env:PGPASSWORD
    }
}

$secure = Read-Host 'Password of the support_agent database login (hidden)' -AsSecureString
$password = [System.Net.NetworkCredential]::new('', $secure).Password
if (-not $password) { throw 'The password is empty. Nothing was saved.' }

if (-not (Test-DatabasePassword $password)) {
    Write-Host '[FAIL] Login failed, so nothing was saved. The reason is shown above.' -ForegroundColor Red
    Write-Host 'If the login or database does not exist, run scripts\01-create-database.sql first (see task-01-setup.md).'
    exit 1
}

# "User" keeps it after a restart, for this Windows user only.
[Environment]::SetEnvironmentVariable('DB_PASSWORD', $password, 'User')
Write-Host '[OK]   PostgreSQL login works. DB_PASSWORD is saved.' -ForegroundColor Green
Write-Host 'Close and reopen VS Code and PowerShell so they can see the new value.'
