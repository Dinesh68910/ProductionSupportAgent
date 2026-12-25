<#
.SYNOPSIS
  Step 6.1: saves the email address and first password of both admins as environment variables.
.PARAMETER Clear
  Removes the saved passwords. Do this after both logins were created: the app then only needs
  the hashes in the database.
#>
param([switch]$Clear)

$ErrorActionPreference = 'Stop'
$Admins = 'DINESH', 'ROJA'

<# .SYNOPSIS
  Asks for a new password twice without showing it. Returns it when both are the same. #>
function Read-NewPassword([string]$Who) {
    while ($true) {
        $first, $second = foreach ($text in "New password for $Who (12 to 72 characters, hidden)", 'Same password again') {
            $secure = Read-Host $text -AsSecureString
            [System.Net.NetworkCredential]::new('', $secure).Password
        }
        # BCrypt can use at most 72 bytes; some letters need more than one byte.
        $bytes = [Text.Encoding]::UTF8.GetByteCount($first)
        if ($first -cne $second) { Write-Host 'The passwords are different. Try again.' -ForegroundColor Yellow }
        elseif ($first.Length -lt 12 -or $bytes -gt 72) { Write-Host 'Use 12 to 72 characters. Try again.' -ForegroundColor Yellow }
        else { return $first }
    }
}

if ($Clear) {
    foreach ($admin in $Admins) { [Environment]::SetEnvironmentVariable("ADMIN_${admin}_PASSWORD", $null, 'User') }
    Write-Host 'The admin passwords were removed from the environment variables. The logins still work.'
    exit 0
}

foreach ($admin in $Admins) {
    $email = (Read-Host "Email address of $admin").Trim()
    if ($email -notmatch '^[^@\s]+@[^@\s]+\.[^@\s]+$') { throw 'That is not an email address.' }
    $password = Read-NewPassword $admin
    [Environment]::SetEnvironmentVariable("ADMIN_${admin}_EMAIL", $email, 'User')
    [Environment]::SetEnvironmentVariable("ADMIN_${admin}_PASSWORD", $password, 'User')
    Write-Host "[OK]   Saved for $admin" -ForegroundColor Green
}
Write-Host 'Close and reopen VS Code and PowerShell so they can see the new values.'
