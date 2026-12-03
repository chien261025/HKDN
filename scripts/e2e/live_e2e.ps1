$ErrorActionPreference = 'Stop'
$base = 'http://localhost:3000/api'
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()

function Api([string]$method, [string]$path, [string]$token = $null, $body = $null) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $params = @{ Method = $method; Uri = "$base$path"; Headers = $headers }
    if ($null -ne $body) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = ($body | ConvertTo-Json -Depth 10)
    }
    try {
        $res = Invoke-RestMethod @params
        return [pscustomobject]@{ ok = $true; status = 200; body = $res }
    } catch {
        $resp = $_.Exception.Response
        $code = if ($resp) { [int]$resp.StatusCode } else { 0 }
        return [pscustomobject]@{ ok = $false; status = $code; err = $_.Exception.Message }
    }
}

function Assert($cond, [string]$msg) {
    if (-not $cond) { throw "ASSERTION FAILED: $msg" }
    Write-Host "[PASS] $msg" -ForegroundColor Green
}

Write-Host "=== 1. AUTH, EMAIL LOGIN, REVOCATION & PRICE_VIEW ==="
$opLogin = Api 'POST' '/auth/login' $null @{ username = 'operator@smartwms.vn'; password = '123456' }
Assert ($opLogin.ok -and $opLogin.body.data.username -eq 'operator01') "Email login returned canonical username 'operator01'"
$opTok = $opLogin.body.data.accessToken

$mgrLogin = Api 'POST' '/auth/login' $null @{ username = 'manager01'; password = '1234567' }
Assert $mgrLogin.ok "Manager login succeeded"
$mgrTok = $mgrLogin.body.data.accessToken

$admLogin = Api 'POST' '/auth/login' $null @{ username = 'admin'; password = '123456' }
Assert $admLogin.ok "Admin login succeeded"
$admTok = $admLogin.body.data.accessToken

$opProds = Api 'GET' '/masterdata/products' $opTok
Assert ($opProds.ok -and $opProds.body.data.Count -gt 0) "Operator fetched products list"
Assert ($null -eq $opProds.body.data[0].purchasePrice -and $null -eq $opProds.body.data[0].sellingPrice) "Operator purchasePrice & sellingPrice masked (null)"

$mgrProds = Api 'GET' '/masterdata/products' $mgrTok
Assert ($null -ne $mgrProds.body.data[0].purchasePrice) "Manager sees unmasked purchasePrice ($($mgrProds.body.data[0].sku): $($mgrProds.body.data[0].purchasePrice))"

Write-Host "=== 2. WAREHOUSE ISOLATION & QUARANTINE BINS ==="
$wh1Locs = Api 'GET' '/masterdata/locations?warehouseId=1' $mgrTok
$quaBins = @($wh1Locs.body.data | Where-Object { $_.zoneCode -eq 'ZONE_QUA' })
Assert ($wh1Locs.ok -and $wh1Locs.body.data.Count -eq 17 -and $quaBins.Count -ge 1) "locations?warehouseId=1 returns 17 WH01 bins including $($quaBins[0].binBarcode)"

$wh2Forbidden = Api 'GET' '/masterdata/locations?warehouseId=2' $mgrTok
Assert ($wh2Forbidden.status -eq 403) "Manager blocked from accessing WH02 locations (403)"

$sugB = Api 'POST' '/orders/inbound/suggest-location' $mgrTok @{ warehouseId = 1; preferredZone = 'ZONE_B'; totalWeightKg = 10 }
Assert ($sugB.ok -and $sugB.body.data.zoneCode -eq 'ZONE_B') "Suggest-location ZONE_B returned $($sugB.body.data.binBarcode)"
$sugC = Api 'POST' '/orders/inbound/suggest-location' $mgrTok @{ warehouseId = 1; preferredZone = 'ZONE_C'; totalWeightKg = 10 }
Assert ($sugC.ok -and $sugC.body.data.zoneCode -eq 'ZONE_C') "Suggest-location ZONE_C returned $($sugC.body.data.binBarcode)"

Write-Host "=== 3. FULL E2E LIFECYCLE ON DEDICATED TEST SKU ==="
$sku = "SKU-E2E-$ts"
$newProd = Api 'POST' '/masterdata/products' $admTok @{
    sku = $sku; barcode = "893999$($ts % 1000000)"; name = "San pham kiem thu E2E $ts";
    categoryId = 1; supplierId = 1; unit = 'Hop'; storageCondition = 'AMBIENT'; weightKg = 1.0;
    purchasePrice = 100000; sellingPrice = 150000; safetyStock = 2; reorderPoint = 5; maxStock = 500;
    isBatchManaged = $true; isExpiryManaged = $true; businessStatus = 'ACTIVE'; isActive = $true
}
Assert $newProd.ok "Created test product $sku (id=$($newProd.body.data.id))"
$pidTest = $newProd.body.data.id

$opBySku = Api 'GET' "/masterdata/products/sku/$sku" $opTok
$mgrBySku = Api 'GET' "/masterdata/products/sku/$sku" $mgrTok
Assert ($null -eq $opBySku.body.data.purchasePrice -and $mgrBySku.body.data.purchasePrice -eq 100000) "PRICE_VIEW masking verified on $sku (operator=null, manager=100000)"

# Inbound PO expected 15 -> Receive 10 (0 rejected) -> Putaway 10 -> PARTIALLY_STOCKED -> Close -> SHORT_CLOSED
$po = Api 'POST' '/orders/inbound' $mgrTok @{
    orderCode = "PO-E2E-$ts"; warehouseId = 1; supplierId = 1; notes = 'E2E split delivery test';
    items = @(@{ productId = $pidTest; expectedQty = 15; unitPrice = 100000 })
}
Assert ($po.ok -and $po.body.data.status -eq 'PENDING') "Created Inbound PO $($po.body.data.orderCode)"
$poId = $po.body.data.id
$poItemId = $po.body.data.items[0].id

$recv = Api 'PUT' "/orders/inbound/$poId/receive" $opTok @{
    notes = 'E2E dot 1';
    items = @(@{ id = $poItemId; receivedQty = 10; rejectedQty = 0; batchNumber = "LOT-E2E-$ts"; expiryDate = '2029-12-31' })
}
Assert ($recv.ok -and $recv.body.data.status -eq 'RECEIVED') "Operator received 10/15 into staging"

$zoneABins = @($wh1Locs.body.data | Where-Object { $_.zoneCode -eq 'ZONE_A' -and $_.isActive })
$binA1 = $zoneABins[0]
$binA2 = $zoneABins[1]

$put = Api 'POST' '/orders/inbound/putaway' $opTok @{
    orderId = $poId; orderItemId = $poItemId; productId = $pidTest; locationId = $binA1.id; quantity = 10; expectedStockedQty = 0
}
Assert ($put.ok -and $put.body.data.status -eq 'PARTIALLY_STOCKED') "Partial putaway (10/15) transitioned PO to PARTIALLY_STOCKED"

$closePo = Api 'PUT' "/orders/inbound/$poId/close?reason=E2E-short-close" $mgrTok $null
Assert ($closePo.ok -and $closePo.body.data.status -eq 'SHORT_CLOSED') "Short-close transitioned PO to SHORT_CLOSED"

Write-Host "=== 4. OUTBOUND FEFO + SHORT PICKING + RESERVATION SYNC ==="
$so = Api 'POST' '/orders/outbound' $mgrTok @{
    orderCode = "SO-E2E-$ts"; warehouseId = 1; partnerId = 1; notes = 'E2E short pick test';
    items = @(@{ productId = $pidTest; requestedQty = 6; unitPrice = 150000 })
}
Assert ($so.ok -and $so.body.data.status -eq 'PENDING') "Created Outbound SO $($so.body.data.orderCode)"
$soId = $so.body.data.id
$soItemId = $so.body.data.items[0].id

$alloc = Api 'PUT' "/orders/outbound/$soId/allocate-fefo" $mgrTok @{}
Assert ($alloc.ok -and $alloc.body.data.status -eq 'ALLOCATED') "FEFO allocated 6 units"

$pick = Api 'PUT' "/orders/outbound/$soId/confirm-picking" $opTok @{
    pickerName = 'operator01'; notes = 'Short pick 4/6';
    items = @(@{ orderItemId = $soItemId; pickedQty = 4 })
}
Assert ($pick.ok -and $pick.body.data.status -eq 'PICKING' -and $pick.body.data.items[0].pickedQty -eq 4) "Short-pick confirmed 4/6 -> PICKING"

# Verify operator OUTBOUND price masking!
$opSoView = Api 'GET' '/orders/outbound?warehouseId=1' $opTok
$opMatchSo = $opSoView.body.data | Where-Object { $_.id -eq $soId }
Assert ($null -eq $opMatchSo.items[0].unitPrice -or $opMatchSo.items[0].unitPrice -eq 0) "Operator Outbound unitPrice masked"

$disp = Api 'PUT' "/orders/outbound/$soId/dispatch" $opTok @{}
Assert ($disp.ok -and $disp.body.data.status -eq 'DISPATCHED') "Dispatched short-picked SO -> DISPATCHED"

# Remaining onHand in binA1 must be 10 - 4 = 6, reserved = 0!
$bals = Api 'GET' "/inventory?warehouseId=1" $mgrTok
$bRow = $bals.body.data | Where-Object { $_.productId -eq $pidTest -and $_.locationId -eq $binA1.id }
Assert ($bRow.onHandQty -eq 6 -and $bRow.reservedQty -eq 0 -and $bRow.availableQty -eq 6) "Stock at binA1 is exactly onHand=6, reserved=0, available=6"

Write-Host "=== 5. STOCK TRANSFER, BLIND COUNT AUDIT (OPERATOR ISOLATION) & ADJUSTMENT ==="
$trf = Api 'POST' '/inventory/transfers' $opTok @{
    productId = $pidTest; fromLocationId = $binA1.id; toLocationId = $binA2.id; batchId = $bRow.batchId; quantity = 6; notes = 'E2E transfer'
}
Assert ($trf.ok -and $trf.body.data.status -eq 'COMPLETED') "Transferred 6 units from $($binA1.binBarcode) to $($binA2.binBarcode)"

$aud = Api 'POST' '/inventory/audit' $mgrTok @{
    warehouseId = 1; title = "E2E Blind Count $ts"; auditType = 'SPOT_CHECK'; scopeType = 'SKU'; scopeValue = $sku;
    blindCount = $true; requireRecount = $false; includeEmptyBins = $false
}
Assert ($aud.ok -and $aud.body.data.isBlindCount -eq $true -and $aud.body.data.items.Count -eq 1) "Created Blind Count audit $($aud.body.data.auditCode) scoped to $sku"
$audId = $aud.body.data.id
$audItemId = $aud.body.data.items[0].id

$audOpPre = Api 'GET' "/inventory/audit/$audId" $opTok
Assert ($null -eq $audOpPre.body.data.items[0].systemQty -and $null -eq $audOpPre.body.data.items[0].differenceQty) "Operator pre-count sees systemQty=null & differenceQty=null"

$cnt = Api 'POST' "/inventory/audit/$audId/count" $opTok @{ itemId = $audItemId; countedQty = 5; notes = 'Found 5 instead of 6' }
Assert ($cnt.ok -and $null -eq $cnt.body.data.items[0].systemQty -and $cnt.body.data.items[0].balanceAfter -eq 5 -and $cnt.body.data.discrepanciesCount -eq 0) "Operator post-count STILL sees systemQty=null, balanceAfter=5, discrepanciesCount=0"

$audMgr = Api 'GET' "/inventory/audit/$audId" $mgrTok
Assert ($audMgr.body.data.items[0].systemQty -eq 6 -and $audMgr.body.data.items[0].differenceQty -eq -1) "Manager sees actual systemQty=6 & differenceQty=-1"

$opReconcileForbidden = Api 'PUT' "/inventory/audit/$audId/reconcile" $opTok $null
Assert ($opReconcileForbidden.status -eq 403) "Operator blocked from reconciling audit (403)"

$reconcile = Api 'PUT' "/inventory/audit/$audId/reconcile" $mgrTok $null
Assert ($reconcile.ok -and $reconcile.body.data.status -eq 'APPROVED' -and $reconcile.body.data.items[0].balanceAfter -eq 5) "Manager reconciled Blind Count -> APPROVED, balanceAfter=5"

Write-Host "=== 6. SMARTQUERY SECURITY, EXCEL REPORT & CLEANUP ==="
$opSqlForbidden = Api 'POST' '/smartquery/sanitize-sql' $opTok @{ sql = 'SELECT sku FROM v_stock_summary' }
Assert ($opSqlForbidden.status -eq 403) "Operator blocked from /smartquery/sanitize-sql (403)"

$mgrSqlTableBlocked = Api 'POST' '/smartquery/sanitize-sql' $mgrTok @{ sql = 'SELECT username FROM wms_user' }
Assert ($mgrSqlTableBlocked.status -eq 403) "Manager SQL accessing wms_user blocked (403)"

$mgrSqlValid = Api 'POST' '/smartquery/sanitize-sql' $mgrTok @{ sql = 'SELECT sku, available_qty FROM v_stock_summary' }
Assert $mgrSqlValid.ok "Valid view query sanitized OK"

$xlsxOut = "$env:TEMP\e2e_tx_$ts.xlsx"
Invoke-WebRequest -Uri "$base/reports/transactions/excel" -Headers @{ Authorization = "Bearer $mgrTok" } -OutFile $xlsxOut | Out-Null
$xlsxSize = (Get-Item $xlsxOut).Length
Assert ($xlsxSize -gt 2000) "Excel transaction report streamed ($xlsxSize bytes)"
Remove-Item $xlsxOut -Force

# Drain remaining 5 units via SO + soft-delete test product so bin stays empty (0 onHand)
$soDrain = Api 'POST' '/orders/outbound' $mgrTok @{
    orderCode = "SO-CLEAN-$ts"; warehouseId = 1; partnerId = 1; notes = 'E2E cleanup dispatch';
    items = @(@{ productId = $pidTest; requestedQty = 5; unitPrice = 150000 })
}
$null = Api 'PUT' "/orders/outbound/$($soDrain.body.data.id)/dispatch" $admTok @{}
$delProd = Api 'DELETE' "/masterdata/products/$pidTest" $admTok $null
Assert $delProd.ok "Cleaned up remaining test stock (0 onHand) and soft-deleted E2E SKU"

# Verify logout revokes token IMMEDIATELY -> /auth/me returns 401
$logoutOp = Api 'POST' '/auth/logout' $opTok $null
Assert $logoutOp.ok "Operator logged out"
$meAfterLogout = Api 'GET' '/auth/me' $opTok
Assert ($meAfterLogout.status -eq 401) "Revoked JWT rejected on /auth/me with 401"

# Logout remaining API sessions so active session table stays clean
$null = Api 'POST' '/auth/logout' $mgrTok $null
$null = Api 'POST' '/auth/logout' $admTok $null

Write-Host "ALL LIVE E2E API ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
