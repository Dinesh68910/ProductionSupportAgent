<#
.SYNOPSIS
  Step 3.1: saves the test Gmail address and app password as environment variables.
.PARAMETER Check
  Only shows whether both are saved. Never shows the password.
#>
param([switch]$Check)

$ErrorActionPreference = 'Stop'

<# .SYNOPSIS
  Shows whether each setting is saved for this Windows user. #>
function Show-MailSettings {
    $address = [Environment]::GetEnvironmentVariable('MAIL_USERNAME', 'User')
    $password = [Environment]::GetEnvironmentVariable('MAIL_PASSWORD', 'User')
    Write-Host "MAIL_USERNAME: $(if ($address) { $address } else { 'not set' })"
    Write-Host "MAIL_PASSWORD: $(if ($password) { 'set (hidden)' } else { 'not set' })"
}

<# .SYNOPSIS
  Asks for the app password without showing it. Returns it without spaces. #>
function Read-AppPassword {
    $secure = Read-Host 'App password (hidden while you type or paste)' -AsSecureString
    $plain = [System.Net.NetworkCredential]::new('', $secure).Password
    $plain = $plain -replace '\s', ''   # Google shows it as "abcd efgh ijkl mnop"
    if ($plain -notmatch '^[a-zA-Z]{16}$') {
        throw 'An app password has 16 letters. This is not your normal Gmail password.'
    }
    return $plain
}

if (-not $Check) {
    $address = (Read-Host 'Test Gmail address').Trim()
    if ($address -notmatch '^[^@\s]+@[^@\s]+\.[^@\s]+$') { throw 'That is not an email address.' }
    $password = Read-AppPassword

    # "User" keeps them after a restart, for this Windows user only.
    [Environment]::SetEnvironmentVariable('MAIL_USERNAME', $address, 'User')
    [Environment]::SetEnvironmentVariable('MAIL_PASSWORD', $password, 'User')
    Write-Host 'Saved. Close and reopen VS Code and PowerShell so they can see the new values.'
}
Show-MailSettings
