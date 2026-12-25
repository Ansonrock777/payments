# Shared by the db-*.ps1 scripts: reads .env the way Docker Compose does for simple files.
# KEY=value, optional surrounding quotes, "# comment" after an unquoted value, blank and # lines skipped.
# Values already set in the shell win, as they do for Compose. So does COMPOSE_ENV_FILES, for a file with another name.
function Read-DotEnv {
    $file = if ($env:COMPOSE_ENV_FILES) { $env:COMPOSE_ENV_FILES } else { '.env' }
    if (-not (Test-Path $file)) { throw "Missing ${file}: run scripts/new-env.ps1" }
    $cfg = @{}
    foreach ($line in Get-Content $file) {
        if ($line -notmatch '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') { continue }
        $key = $Matches[1]; $val = $Matches[2].Trim()
        if ($val -match '^"(.*)"$' -or $val -match "^'(.*)'$") { $val = $Matches[1] }
        else { $val = ($val -replace '\s+#.*$', '').Trim() }
        $cfg[$key] = $val
    }
    foreach ($key in @($cfg.Keys)) {
        $fromShell = [Environment]::GetEnvironmentVariable($key)
        if ($fromShell) { $cfg[$key] = $fromShell }
    }
    if (-not $cfg['POSTGRES_DB']) { $cfg['POSTGRES_DB'] = 'payments' }  # same default as docker-compose.yml
    return $cfg
}
