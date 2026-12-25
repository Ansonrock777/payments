# Runs one load test against `docker compose --profile app up`, waits until the ledger has caught up,
# and then counts the money at the bank, in our database and in the ledger. All three must agree.
#   bench/run.ps1 pay | repeat
param([ValidateSet('pay', 'repeat')][string]$Scenario = 'pay')
Push-Location "$PSScriptRoot\.." -ErrorAction Stop
try {
    . "$PSScriptRoot\..\scripts\_env.ps1"
    $cfg = Read-DotEnv
    $project = docker compose ps api --format '{{.Project}}'
    if (-not $project) { throw 'The app is not running. Start it: docker compose --profile app up -d --build' }

    function Get-Number($service, $user, $db, $sql) {
        [int](docker compose exec -T $service psql -U $user -d $db -tAc $sql)
    }
    function Get-Ours($sql) { Get-Number postgres $cfg['POSTGRES_USER'] $cfg['POSTGRES_DB'] $sql }

    # Bank, payments, ledger, dead jobs. Before and after, because the bank forgets everything when it restarts.
    function Get-Captures {
        $today = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTime]::UtcNow, 'UTC', 'India Standard Time').ToString('yyyy-MM-dd')
        $file = (Invoke-WebRequest -UseBasicParsing "http://localhost:8091/bank/statement?day=$today").Content
        ($file.Trim().Split("`n").Count - 1)
        Get-Ours "SELECT count(*) FROM payment_history WHERE from_state = 'CAPTURING' AND to_state = 'CAPTURED'"
        Get-Number ledger-postgres ledger_owner ledger 'SELECT count(*) FROM transfers'
        Get-Ours "SELECT count(*) FROM jobs WHERE status = 'DEAD'"
    }
    $before = Get-Captures

    # By name only, so that no password is in a command line.
    $env:STAFF_USERNAME = $cfg['PAYMENTS_STAFF_USERNAME']
    $env:STAFF_PASSWORD = $cfg['PAYMENTS_STAFF_PASSWORD']
    $env:LEDGER_USER_PASSWORD = $cfg['LEDGER_SEED_USER_PASSWORD']
    docker run --rm --network "${project}_default" -v "${PWD}/bench:/bench" -e "SCENARIO=$Scenario" `
        -e STAFF_USERNAME -e STAFF_PASSWORD -e LEDGER_USER_PASSWORD grafana/k6:2.4.0 run --quiet /bench/payments.js
    if ($LASTEXITCODE -ne 0) { throw "k6 failed (exit $LASTEXITCODE)" }

    $open = "SELECT count(*) FROM jobs WHERE type = 'LEDGER_CAPTURE' AND status IN ('READY', 'RUNNING')"
    $first = Get-Ours $open
    $watch = [Diagnostics.Stopwatch]::StartNew()
    for ($left = $first; $left -gt 0; $left = Get-Ours $open) {
        Write-Host ("  {0,5:n0} s  {1} payments wait for the ledger" -f $watch.Elapsed.TotalSeconds, $left)
        Start-Sleep -Seconds 10
    }
    if ($first) {
        $seconds = $watch.Elapsed.TotalSeconds
        Write-Host ("The ledger caught up: {0} entries in {1:n0} s, {2:n0} a second" -f $first, $seconds, ($first / $seconds))
    }

    $after = Get-Captures
    Write-Host ("Captures in this run. Bank: {0}  Payments: {1}  Ledger: {2}  Dead jobs: {3}" -f `
        ($after[0] - $before[0]), ($after[1] - $before[1]), ($after[2] - $before[2]), ($after[3] - $before[3]))
}
finally {
    Remove-Item Env:STAFF_PASSWORD, Env:LEDGER_USER_PASSWORD -ErrorAction SilentlyContinue
    Pop-Location
}
