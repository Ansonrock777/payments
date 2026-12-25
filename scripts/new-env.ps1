# Makes .env from .env.example with a new random value for every password and key.
# Never overwrites an existing file. Shows no values.
param([string]$Path = '.env')
Push-Location "$PSScriptRoot\.." -ErrorAction Stop
try {
    if (Test-Path $Path) { throw "$Path already exists. Delete it yourself if you want a new one." }
    $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $lines = foreach ($line in [IO.File]::ReadAllLines((Resolve-Path '.env.example'))) {
        if ($line -match '^([A-Z_]+)=(change-me.*)?$') {
            $name = $Matches[1]
            $bytes = New-Object byte[] 32
            $random.GetBytes($bytes)
            # The key must be base64. The rest is hex, because it is easier to copy.
            if ($name -eq 'PAYMENTS_SECRETS_KEY') { "$name=" + [Convert]::ToBase64String($bytes) }
            else { "$name=" + [BitConverter]::ToString($bytes, 0, 16).Replace('-', '').ToLower() }
        }
        else { $line }
    }
    $target = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Path)
    [IO.File]::WriteAllLines($target, [string[]]$lines)  # UTF-8 without BOM
    Write-Host "Made $Path. The staff password for the console is PAYMENTS_STAFF_PASSWORD in it."
}
finally { Pop-Location }
