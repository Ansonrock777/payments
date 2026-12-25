# The 3 minute demo, against `docker compose --profile app up -d`. What to say: docs/demo-script.md
# Really stops and kills containers, and stops with an error if a step does not go as it should.
#   scripts/demo.ps1          waits for Enter between the steps
#   scripts/demo.ps1 -Auto    runs through
param([switch]$Auto)
$ErrorActionPreference = 'Stop'
Push-Location "$PSScriptRoot\.."
try {
    . "$PSScriptRoot\_env.ps1"
    $cfg = Read-DotEnv
    Add-Type -AssemblyName System.Net.Http
    $http = New-Object System.Net.Http.HttpClient
    $api = 'http://localhost:8090'; $bank = 'http://localhost:8091'; $ledger = 'http://localhost:8093'

    function Get-Basic($user, $password) {
        'Basic ' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes("${user}:$password"))
    }
    # Does not wait for the answer, so that we can kill the app in the meantime.
    function Send-Request($method, $url, $login, $body, $key) {
        $request = New-Object System.Net.Http.HttpRequestMessage $method, $url
        if ($login) { [void]$request.Headers.TryAddWithoutValidation('Authorization', $login) }
        if ($key) { [void]$request.Headers.TryAddWithoutValidation('Idempotency-Key', $key) }
        if ($body) { $request.Content = New-Object System.Net.Http.StringContent ($body | ConvertTo-Json), ([Text.Encoding]::UTF8), 'application/json' }
        $http.SendAsync($request)
    }
    function Invoke-Api {
        $response = (Send-Request @args).GetAwaiter().GetResult()
        $text = $response.Content.ReadAsStringAsync().Result
        if (-not $response.IsSuccessStatusCode) { throw "$($args[1]): $([int]$response.StatusCode) $text" }
        [pscustomobject]@{
            Status   = [int]$response.StatusCode
            Replayed = $response.Headers.Contains('Idempotent-Replayed')
            Body     = $(if ($text) { $text | ConvertFrom-Json })
        }
    }
    function New-Payment($reference, $paise) {
        (Invoke-Api POST "$api/payments" $shop @{ amountPaise = $paise; customerToken = 'tok_ok'; reference = $reference } ([guid]::NewGuid())).Body
    }
    function Get-Taken($id) { (Invoke-Api GET "$bank/test/counts/$id").Body.charged }
    function Get-Database($sql) {
        docker compose exec -T postgres psql -U $cfg['POSTGRES_USER'] -d $cfg['POSTGRES_DB'] -tAc $sql
    }
    function Assert-That($ok, $what) {
        if (-not $ok) { throw "This should not happen: $what" }
    }
    function Wait-Until($what, [scriptblock]$done, $seconds = 90) {
        $watch = [Diagnostics.Stopwatch]::StartNew()
        while ($true) {
            try { if (& $done) { break } } catch { } # the app may still be starting
            if ($watch.Elapsed.TotalSeconds -gt $seconds) { throw "Waited $seconds s for: $what" }
            Start-Sleep -Milliseconds 500
        }
        Write-Host ("  {0:n0} s later: {1}" -f $watch.Elapsed.TotalSeconds, $what)
    }
    function Invoke-Compose {
        $ErrorActionPreference = 'Continue' # Compose reports its progress as errors
        docker compose --profile app @args 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "docker compose $args failed" }
    }
    function Show-Step($title) {
        if (-not $Auto -and $script:started) { [void](Read-Host "`n  Enter") }
        $script:started = $true
        Write-Host "`n$title" -ForegroundColor Cyan
    }

    # Normally the bank also sends us a signed message, and that would repair steps 2 and 3 at once. Without it
    # we have to find out by ourselves. The bank forgets everything here, because it only has a memory.
    $env:BANK_CALLBACK_URL = ' '
    Invoke-Compose up -d bank
    Wait-Until 'the bank runs without its own messages' { (Invoke-Api GET "$bank/actuator/health").Body.status -eq 'UP' }

    # A new shop with an empty account in the ledger.
    $staff = Get-Basic $cfg['PAYMENTS_STAFF_USERNAME'] $cfg['PAYMENTS_STAFF_PASSWORD']
    $ledgerStaff = Get-Basic 'staff' $cfg['PAYMENTS_LEDGER_PASSWORD']
    $owner = Get-Basic 'asha' $cfg['LEDGER_SEED_USER_PASSWORD']
    $account = (Invoke-Api POST "$ledger/accounts" $owner @{}).Body.id
    $made = (Invoke-Api POST "$api/admin/merchants" $staff @{ name = 'Demo shop'; ledgerAccountId = $account }).Body
    $shop = 'Bearer ' + $made.apiKey
    $ids = @()

    Show-Step '1. The shop sends the same capture twice'
    $p = New-Payment 'order-1' 49900; $ids += $p.id
    $first = Invoke-Api POST "$api/payments/$($p.id)/capture" $shop $null 'demo-key-1'
    $second = Invoke-Api POST "$api/payments/$($p.id)/capture" $shop $null 'demo-key-1'
    Write-Host "  First:  $($first.Status) $($first.Body.state)"
    Write-Host "  Second: $($second.Status) $($second.Body.state), Idempotent-Replayed: $($second.Replayed)"
    Write-Host "  Charged at the bank: $(Get-Taken $p.id) time"
    Assert-That ($second.Replayed -and (Get-Taken $p.id) -eq 1) 'charged twice'

    Show-Step '2. The bank takes the money and then does not answer'
    $p = New-Payment 'order-2' 129900; $ids += $p.id; $timeline = $p.id
    [void](Invoke-Api POST "$bank/test/faults/$($p.id):capture/DO_THEN_TIMEOUT")
    $reply = Invoke-Api POST "$api/payments/$($p.id)/capture" $shop $null 'demo-key-2'
    Write-Host "  After 5 s we stop waiting: $($reply.Status) $($reply.Body.state). Not failed, because we do not know."
    Assert-That ($reply.Body.state -eq 'CAPTURING') $reply.Body.state
    Wait-Until 'we asked the bank. CAPTURED' { (Invoke-Api GET "$api/payments/$($p.id)" $shop).Body.state -eq 'CAPTURED' }
    Write-Host "  Charged at the bank: $(Get-Taken $p.id) time"
    Assert-That ((Get-Taken $p.id) -eq 1) 'charged twice'

    Show-Step '3. We kill the app in the middle of a capture'
    $p = New-Payment 'order-3' 75000; $ids += $p.id
    [void](Invoke-Api POST "$bank/test/faults/$($p.id):capture/DO_THEN_TIMEOUT")
    $lost = Send-Request POST "$api/payments/$($p.id)/capture" $shop $null 'demo-key-3'
    Wait-Until 'the bank has taken the money' { (Get-Taken $p.id) -eq 1 }
    Invoke-Compose kill api
    try { [void]$lost.GetAwaiter().GetResult(); throw 'The app answered before it was killed' }
    catch [System.Net.Http.HttpRequestException] { Write-Host '  The app is dead. The shop got no answer.' }
    $state = Get-Database "SELECT state FROM payments WHERE public_id = '$($p.id)'"
    Write-Host "  In our database: $state"
    Assert-That ($state -eq 'CAPTURING') $state
    Invoke-Compose up -d api
    Wait-Until 'started again, and it finished the payment by itself. CAPTURED' { (Invoke-Api GET "$api/payments/$($p.id)" $shop).Body.state -eq 'CAPTURED' }
    $again = Invoke-Api POST "$api/payments/$($p.id)/capture" $shop $null 'demo-key-3'
    Write-Host "  The shop asks again with the same key: $($again.Status) $($again.Body.state), Idempotent-Replayed: $($again.Replayed)"
    Write-Host "  Charged at the bank: $(Get-Taken $p.id) time"
    Assert-That ($again.Replayed -and (Get-Taken $p.id) -eq 1) 'charged twice'

    Show-Step '4. The ledger is off, and customers still pay'
    Invoke-Compose stop ledger
    4..8 | ForEach-Object {
        $p = New-Payment "order-$_" (10000 * $_); $ids += $p.id
        $reply = Invoke-Api POST "$api/payments/$($p.id)/capture" $shop $null "demo-key-$_"
        Write-Host "  order-${_}: $($reply.Status) $($reply.Body.state)"
        Assert-That ($reply.Body.state -eq 'CAPTURED') $reply.Body.state
    }
    $list = "'" + ($ids -join "','") + "'"
    $open = "SELECT count(*) FROM jobs j JOIN payments p ON p.id = j.payment_id WHERE p.public_id IN ($list) AND j.type = 'LEDGER_CAPTURE' AND j.status <> 'DONE'"
    Write-Host "  Waiting for the ledger: $(Get-Database $open) entries. We start it again."
    Invoke-Compose start ledger
    Wait-Until 'the ledger has caught up' { [int](Get-Database $open) -eq 0 }

    Show-Step '5. What happened to order-2?'
    Write-Host "  Console: http://localhost:3001/payments/$timeline"
    (Invoke-Api GET "$api/admin/payments/$timeline" $staff).Body.history | ForEach-Object {
        Write-Host ("  {0}  {1,-12} {2}" -f ([DateTimeOffset]$_.at).ToLocalTime().ToString('HH:mm:ss'), $_.state, $_.cause)
    }

    Show-Step '6. Does the money agree?'
    $atBank = 0
    foreach ($id in $ids) { $atBank += (Get-Taken $id) * (Invoke-Api GET "$api/payments/$id" $shop).Body.amountPaise }
    $ours = [long](Get-Database "SELECT sum(amount_paise) FROM payments WHERE public_id IN ($list) AND state = 'CAPTURED'")
    $inLedger = (Invoke-Api GET "$ledger/accounts/$account" $ledgerStaff).Body.balancePaise
    $books = (Invoke-Api GET "$ledger/admin/integrity" $ledgerStaff).Body.ok
    Write-Host ("  Bank: Rs {0:n2}   Payments: Rs {1:n2}   Ledger: Rs {2:n2}" -f ($atBank / 100), ($ours / 100), ($inLedger / 100))
    Write-Host "  The ledger checks its own books: ok = $books"
    Assert-That ($atBank -eq $ours -and $ours -eq $inLedger -and $books) 'the money does not agree'
    Write-Host "`nAll $($ids.Count) payments charged exactly once." -ForegroundColor Green
}
finally {
    if ($env:BANK_CALLBACK_URL) {
        Remove-Item Env:BANK_CALLBACK_URL
        Invoke-Compose up -d bank
    }
    Pop-Location
}
