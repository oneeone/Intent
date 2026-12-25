#requires -Version 7
param([switch]$Unavailable)
$ErrorActionPreference = 'Stop'
$jar = Join-Path $PSScriptRoot 'target/intent-local-demo.jar'
if (!(Test-Path $jar)) { throw 'Build first: ./mvnw -Plocal-demo verify' }
$log = Join-Path $PSScriptRoot ("target/demo-" + [guid]::NewGuid() + ".log")
$mock = (!$Unavailable).ToString().ToLowerInvariant()
$arguments = @('-jar', ('"'+$jar+'"'), '--spring.profiles.active=local-demo',
    '--server.address=127.0.0.1', '--server.port=0', "--intent.mock-mode=$mock",
    '--spring.datasource.url=jdbc:h2:mem:intent_demo;MODE=PostgreSQL;DB_CLOSE_DELAY=-1',
    '--intent.rate-limit.capacity=2', '--intent.rate-limit.refill-per-second=0.1')
$process = Start-Process java -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput $log
try {
    $port = $null
    for ($i = 0; $i -lt 180; $i++) {
        if ($process.HasExited) { throw "Startup failed. See $log" }
        if ((Get-Content $log -Raw) -match 'Tomcat started on port (\d+)') {
            $port = $Matches[1]
            break
        }
        Start-Sleep -Milliseconds 500
    }
    if (!$port) { throw "Startup timeout. See $log" }
    $base = "http://127.0.0.1:$port/api/v1"
    $headers = @{}
    function Invoke-IntentCheck($path, $body, $status, $code) {
        $reply = Invoke-WebRequest -NoProxy -TimeoutSec 8 -MaximumRedirection 0 -SkipHttpErrorCheck -Uri "$base/$path" -Method Post -Headers $headers -ContentType 'application/json; charset=utf-8' -Body ($body | ConvertTo-Json -Compress)
        $json = $reply.Content | ConvertFrom-Json
        if ($reply.StatusCode -ne $status -or $json.code -ne $code -or !$json.requestId -or $json.requestId -ne $reply.Headers['X-Request-Id'][0]) {
            throw "$path status=$($reply.StatusCode) code=$($json.code)"
        }
        if ($status -ge 429 -and ($json.retryable -ne $true -or $null -ne $json.data)) { throw "$path invalid fallback" }
        if ($status -eq 429 -and [int]$reply.Headers['Retry-After'][0] -lt 1) { throw 'Missing retry budget' }
        return $json.data
    }
    $health = Invoke-RestMethod -NoProxy -TimeoutSec 8 "$base/health"
    $expected = if ($Unavailable) { 'DEGRADED' } else { 'UP' }
    if ($health.data.status -ne $expected -or $health.data.mockMode -ne (!$Unavailable)) { throw 'Wrong model mode' }
    $auth = Invoke-IntentCheck 'auth/register' @{username='demo-check';password=[guid]::NewGuid().ToString()} 200 OK
    $headers.Authorization = "Bearer $($auth.token)"
    $rule = @{text='验证码请提醒我';locale='zh-CN'}
    $event = @{eventId='synthetic-01';packageName='example.demo';title='促销';content='一次性密码 synthetic-marker'}
    if ($Unavailable) {
        $null = Invoke-IntentCheck 'rules/compile' $rule 503 SERVICE_UNAVAILABLE
        $null = Invoke-IntentCheck 'notifications/classify' $event 503 SERVICE_UNAVAILABLE
        Write-Output 'PASS DEGRADED, both routes returned retryable 503 without data'
    } else {
        $draft = Invoke-IntentCheck 'rules/compile' $rule 200 OK
        $repeat = Invoke-IntentCheck 'rules/compile' $rule 200 OK
        if (!$draft.draft.requiresConfirmation -or $repeat.draft.action -ne 'ALERT') { throw 'Unsafe draft' }
        $null = Invoke-IntentCheck 'rules/compile' $rule 429 RATE_LIMITED
        $result = Invoke-IntentCheck 'notifications/classify' $event 200 OK
        if ($result.reasonCode -ne 'OTP_PROTECTED' -or $result.suggestedAction -ne 'PROTECT') { throw 'OTP not protected' }
        foreach ($item in @($draft,$repeat,$result)) {
            $p = $item.modelProfile
            if ("$($p.provider)/$($p.modelId)/$($p.promptVersion)/$($p.schemaVersion)" -cne 'mock/intent-mock-1/prompt-v1/1.0') { throw 'Unexpected model profile' }
        }
        $card = Invoke-IntentCheck 'notifications/classify' @{eventId='synthetic-02';packageName='example.demo';title='限时优惠';content='尾号 [BANK_CARD] 请核对'} 200 OK
        if ($card.reasonCode -ne 'FINANCE_PROTECTED' -or $card.suggestedAction -ne 'PROTECT') { throw 'Card not protected' }
        Write-Output 'PASS UP, version, confirmation, 429 Retry-After, isolated classification, OTP and card protection'
    }
    $lines = Get-Content $log -Raw
    if ($lines.Contains('synthetic-marker') -or $lines.Contains($auth.token) -or !$lines.Contains('operation=classify status=')) { throw 'Log check failed' }
    Write-Output 'PASS request IDs and log checks'
} finally {
    if (!$process.HasExited) { $process.Kill(); $process.WaitForExit() }
    $process.Dispose()
}

# Only probe the loopback listener we just stopped. Never change host networking.
try {
    $null = Invoke-WebRequest -NoProxy -MaximumRedirection 0 -TimeoutSec 3 "$base/health"
    throw 'The demo listener is still reachable'
} catch [System.Net.Http.HttpRequestException] {
    if ($_.Exception.GetBaseException() -isnot [System.Net.Sockets.SocketException]) { throw }
    Write-Output 'PASS local transport unavailable after shutdown (no HTTP error code)'
}
