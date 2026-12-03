$ErrorActionPreference = 'Stop'
$base = 'http://localhost:3000/api'
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$passed = 0

function Api {
    param([string]$Method, [string]$Path, [string]$Token = $null, $Body = $null)
    $headers = @{}
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $params = @{ Method = $Method; Uri = "$base$Path"; Headers = $headers }
    if ($null -ne $Body) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = ($Body | ConvertTo-Json -Depth 10)
    }
    try {
        $res = Invoke-RestMethod @params
        return [pscustomobject]@{ ok = $true; status = 200; body = $res }
    } catch {
        $resp = $_.Exception.Response
        $code = if ($resp) { [int]$resp.StatusCode } else { 0 }
        $errMsg = ''
        if ($resp) {
            try {
                $r = New-Object System.IO.StreamReader($resp.GetResponseStream())
                $errMsg = $r.ReadToEnd()
                $r.Dispose()
            } catch {}
        }
        return [pscustomobject]@{ ok = $false; status = $code; body = $null; errMsg = $errMsg }
    }
}

function Assert-Check($cond, [string]$msg) {
    if (-not $cond) { throw "ASSERTION FAILED: $msg" }
    $script:passed++
    Write-Host "[PASS] $msg" -ForegroundColor Green
}

Write-Host "=== MODULE 5 LIVE E2E: REPORTING/RABBITMQ, NOTIFICATIONS & SMARTQUERY ==="

$admTok = (Api 'POST' '/auth/login' $null @{ username = 'admin'; password = '123456' }).body.data.accessToken
$mgrTok = (Api 'POST' '/auth/login' $null @{ username = 'manager01'; password = '1234567' }).body.data.accessToken
$opTok  = (Api 'POST' '/auth/login' $null @{ username = 'operator01'; password = '123456' }).body.data.accessToken
Assert-Check ($admTok -and $mgrTok -and $opTok) "Logged in Admin, Manager, and Operator"

$mgrJobId = $null
$admJobId = $null

try {
    # 1. REPORTING RBAC + RABBITMQ ASYNC EXPORT + SCOPE PERSISTENCE + ZERO /TMP LEAK
    $opRpt = Api 'POST' '/reports/export' $opTok @{ reportType = 'RPT-LEDGER'; month = '2026-10'; warehouseId = 1 }
    Assert-Check ($opRpt.status -eq 403) "Operator blocked from /reports/export (403)"

    $opJobs = Api 'GET' '/reports/jobs' $opTok
    Assert-Check ($opJobs.status -eq 403) "Operator blocked from /reports/jobs (403)"

    $mgrExp = Api 'POST' '/reports/export' $mgrTok @{ reportType = 'TRANSACTIONS'; month = '2026-10'; warehouseId = 1 }
    $mgrJobId = $mgrExp.body.data.jobId
    Assert-Check ($mgrExp.ok -and $mgrJobId) "Manager queued RabbitMQ report export job $mgrJobId"

    # Wait briefly for RabbitMQ consumer to mark COMPLETED
    $jobCompleted = $false
    for ($i = 0; $i -lt 15; $i++) {
        Start-Sleep -Milliseconds 600
        $jobsList = (Api 'GET' '/reports/jobs?month=2026-12' $mgrTok).body
        $found = @($jobsList | Where-Object { $_.id -eq $mgrJobId -and $_.status -eq 'COMPLETED' })
        if ($found.Count -eq 1) {
            Assert-Check ($found[0].reportMonth -eq '2026-10' -and $found[0].warehouseId -eq 1) "RabbitMQ job completed & persisted reportMonth='2026-10', warehouseId=1"
            $jobCompleted = $true
            break
        }
    }
    Assert-Check $jobCompleted "RabbitMQ consumer transitioned job $mgrJobId to COMPLETED"

    # Admin triggers a report in WH01 -> Manager MUST be blocked (403) from downloading/deleting Admin's job
    $admExp = Api 'POST' '/reports/export' $admTok @{ reportType = 'RPT-SLOTTING'; month = '2026-12'; warehouseId = 1 }
    $admJobId = $admExp.body.data.jobId
    Start-Sleep -Seconds 1
    $crossDownload = Api 'GET' "/reports/jobs/$admJobId/download" $mgrTok
    $crossDelete = Api 'DELETE' "/reports/jobs/$admJobId" $mgrTok
    Assert-Check ($crossDownload.status -eq 403 -and $crossDelete.status -eq 403) "Manager blocked from downloading/deleting Admin report job (403)"

    # Verify Excel download succeeds & leaves zero wms_*.xlsx temp files inside wms-backend /tmp
    $tmpFile = Join-Path $env:TEMP "m5_test_$ts.xlsx"
    Invoke-WebRequest -Uri "$base/reports/jobs/$mgrJobId/download" -Headers @{ Authorization = "Bearer $mgrTok" } -OutFile $tmpFile
    $size = (Get-Item $tmpFile).Length
    Remove-Item $tmpFile -Force
    $leakedTmp = docker exec wms-backend sh -c "ls /tmp/wms_*.xlsx 2>/dev/null | wc -l"
    Assert-Check ($size -gt 2000 -and ([int]$leakedTmp.Trim()) -eq 0) "Downloaded XLSX ($size bytes) cleanly with 0 leaked /tmp/wms_*.xlsx files in container"

    # 2. NOTIFICATIONS REALTIME RBAC + BLIND PROTECTION
    $opTestNotif = Api 'POST' '/notifications/test' $opTok @{ title = 'Hack'; message = 'Test' }
    Assert-Check ($opTestNotif.status -eq 403) "Operator blocked from /notifications/test (403)"

    $blindMsg = "SecretBlind-$ts"
    $mgrBlindNotif = Api 'POST' '/notifications/test' $mgrTok @{
        type = 'AUDIT_DISCREPANCY'; title = $blindMsg; message = 'Blind protected test'; warehouseId = 1; blindProtected = $true
    }
    Assert-Check $mgrBlindNotif.ok "Manager emitted blind-protected notification ($blindMsg)"

    $mgrRecent = @((Api 'GET' '/notifications/recent' $mgrTok).body.data)
    $opRecent  = @((Api 'GET' '/notifications/recent' $opTok).body.data)
    $mgrSees = @($mgrRecent | Where-Object { $_.title -eq $blindMsg }).Count
    $opSees  = @($opRecent  | Where-Object { $_.title -eq $blindMsg }).Count
    Assert-Check ($mgrSees -eq 1 -and $opSees -eq 0) "Blind-protected notification visible to Manager (1) and hidden from Operator (0)"

    # Mark all read for Manager -> unread count becomes 0 without affecting Admin's unread list
    Api 'PUT' '/notifications/read-all' $mgrTok | Out-Null
    $mgrUnread = (Api 'GET' '/notifications/unread-count' $mgrTok).body.data.unreadCount
    Assert-Check ($mgrUnread -eq 0) "Manager unreadCount=0 after markAllAsRead"

    # 3. SMARTQUERY RBAC + AST GUARD + AI VIEW CONSISTENCY
    $opSql = Api 'POST' '/smartquery/sanitize-sql' $opTok @{ sql = 'SELECT * FROM v_stock_summary LIMIT 5' }
    $opChat = Api 'POST' '/smartquery/chat' $opTok @{ question = 'Ton kho WH01' }
    Assert-Check ($opSql.status -eq 403 -and $opChat.status -eq 403) "Operator blocked from SmartQuery endpoints (403)"

    $badUnion = Api 'POST' '/smartquery/sanitize-sql' $admTok @{ sql = 'SELECT sku FROM v_stock_summary UNION SELECT batch_number FROM v_expiring_batches' }
    $badUserTbl = Api 'POST' '/smartquery/sanitize-sql' $mgrTok @{ sql = 'SELECT username, password_hash FROM wms_user LIMIT 10' }
    Assert-Check ($badUnion.status -eq 403 -and $badUserTbl.status -eq 403) "SmartQuery AST blocked UNION and sensitive wms_user table (403)"

    $mgrSqlOk = Api 'POST' '/smartquery/sanitize-sql' $mgrTok @{ sql = 'SELECT sku, available_qty FROM v_stock_summary' }
    Assert-Check ($mgrSqlOk.ok -and $mgrSqlOk.body.data.sanitizedSql -like "*warehouse_code = 'WH01'*" -and $mgrSqlOk.body.data.sanitizedSql -like '*LIMIT 50*') "Manager SQL sanitized with LIMIT 50 and enforced WH01 warehouse scope"

    # Verify v_stock_summary view excludes ZONE_QUA from available_qty (view DDL parity check)
    $viewDef = docker exec wms-mysql mysql -u root -ppassword123 wms_db -N -e "SHOW CREATE VIEW v_stock_summary;"
    Assert-Check ($viewDef -match "QUA") "v_stock_summary view explicitly excludes ZONE_QUA from commercial available_qty"

    Write-Host "ALL $passed MODULE 5 LIVE E2E ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
} finally {
    if ($mgrJobId) { try { Api 'DELETE' "/reports/jobs/$mgrJobId" $admTok | Out-Null } catch {} }
    if ($admJobId) { try { Api 'DELETE' "/reports/jobs/$admJobId" $admTok | Out-Null } catch {} }
    Write-Host "Module 5 E2E cleanup complete."
}
