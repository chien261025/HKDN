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

Write-Host "=== MODULE 3 LIVE E2E: INBOUND QC, PUT-AWAY GATES, CANCEL-WHILE-PICKING & RTV ==="

$admTok = (Api 'POST' '/auth/login' $null @{ username = 'admin'; password = '123456' }).body.data.accessToken
$mgrTok = (Api 'POST' '/auth/login' $null @{ username = 'manager01'; password = '1234567' }).body.data.accessToken
$opTok  = (Api 'POST' '/auth/login' $null @{ username = 'operator01'; password = '123456' }).body.data.accessToken
Assert-Check ($admTok -and $mgrTok -and $opTok) "Logged in Admin, Manager, and Operator"

$coldProdId = $null; $ambProdId = $null
$poColdId = $null; $poRejId = $null; $poAmbId = $null
$soCancelId = $null; $rtvId = $null

try {
    # Find Supplier & matching Category + Customer + WH01 Bins
    $suppliers = (Api 'GET' '/masterdata/suppliers' $admTok).body.data
    $sup = $suppliers | Where-Object { $_.isActive -ne $false -and $_.code -like 'SUP-*' } | Select-Object -First 1
    $catId = if ($sup.categories -and $sup.categories.Count -gt 0) { [long]$sup.categories[0].id } else { 1 }
    $partners = (Api 'GET' '/orders/outbound/partners?warehouseId=1' $admTok).body.data
    $cust = $partners | Where-Object { $_.code -like 'CUST-*' } | Select-Object -First 1

    $occ = (Api 'GET' '/masterdata/locations/occupancy' $mgrTok).body.data | Where-Object { $_.warehouseId -eq 1 -and $_.isActive -eq $true }
    $zoneABin = $occ | Where-Object { $_.zone -eq 'ZONE_A' -and ($_.maxWeight - $_.currentWeight) -ge 150 } | Select-Object -First 1
    $zoneATightBin = $occ | Where-Object { $_.zone -eq 'ZONE_A' -and ($_.maxWeight - $_.currentWeight) -lt 5 } | Select-Object -First 1
    $zoneBBin = $occ | Where-Object { $_.zone -eq 'ZONE_B' } | Sort-Object { $_.maxWeight - $_.currentWeight } -Descending | Select-Object -First 1
    $zoneQuaBin = $occ | Where-Object { $_.zone -eq 'ZONE_QUA' } | Select-Object -First 1
    Assert-Check ($zoneABin -and $zoneATightBin -and $zoneBBin -and $zoneQuaBin) "Resolved active WH01 bins: ZA=$($zoneABin.barcode), ZA_TIGHT=$($zoneATightBin.barcode) (free=$([math]::Round($zoneATightBin.maxWeight - $zoneATightBin.currentWeight,2))kg), ZB=$($zoneBBin.barcode) (free=$([math]::Round($zoneBBin.maxWeight - $zoneBBin.currentWeight,1))kg), ZQ=$($zoneQuaBin.barcode)"

    $coldUnitWeight = 105

    $coldRes = Api 'POST' '/masterdata/products' $admTok @{
        sku = "SKU-M3C-$ts"; name = "Hàng Lạnh E2E ($ts)"; unit = 'Thùng'
        categoryId = $catId; supplierId = $sup.id
        storageCondition = 'COLD'; weightKg = $coldUnitWeight
        isBatchManaged = $true; isExpiryManaged = $true
        purchasePrice = 50000; sellingPrice = 75000
    }
    $coldProdId = [long]$coldRes.body.data.id

    $ambRes = Api 'POST' '/masterdata/products' $admTok @{
        sku = "SKU-M3A-$ts"; name = "Hàng Thường E2E ($ts)"; unit = 'Hộp'
        categoryId = $catId; supplierId = $sup.id
        storageCondition = 'AMBIENT'; weightKg = 5
        isBatchManaged = $true; isExpiryManaged = $true
        purchasePrice = 30000; sellingPrice = 45000
    }
    $ambProdId = [long]$ambRes.body.data.id
    Assert-Check ($coldProdId -and $ambProdId) "Created dedicated M3 COLD ($coldUnitWeight kg) and AMBIENT (5 kg) E2E SKUs"

    # 1. RBAC + Inbound Tolerance + Expired Batch Rejection
    $opCreatePo = Api 'POST' '/orders/inbound' $opTok @{
        orderCode = "PO-OPDENY-$ts"; warehouseId = 1; supplierId = $sup.id
        items = @(@{ productId = $coldProdId; expectedQty = 2; unitPrice = 50000 })
    }
    Assert-Check ($opCreatePo.status -eq 403) "Operator blocked from creating PO (403)"

    $poCold = Api 'POST' '/orders/inbound' $mgrTok @{
        orderCode = "PO-M3C-$ts"; warehouseId = 1; supplierId = $sup.id; expectedDate = '2026-12-28'
        items = @(@{ productId = $coldProdId; expectedQty = 10; unitPrice = 50000 })
    }
    $poColdId = [long]$poCold.body.data.id
    $poColdItemId = [long]$poCold.body.data.items[0].id
    Assert-Check ($poCold.ok -and $poCold.body.data.expectedDate -eq '2026-12-28') "Manager created COLD PO $poColdId with expectedDate=2026-12-28"

    $rxExpired = Api 'PUT' "/orders/inbound/$poColdId/receive" $opTok @{
        items = @(@{ id = $poColdItemId; receivedQty = 2; rejectedQty = 0; batchNumber = "LOT-EXP-$ts"; expiryDate = '2020-01-01' })
    }
    Assert-Check ($rxExpired.status -eq 400) "Inbound receive rejected already-expired batch (400)"

    # Expected 10, default tolerance 10% => max net 11; send net 12 -> 400
    $rxOver = Api 'PUT' "/orders/inbound/$poColdId/receive" $opTok @{
        items = @(@{ id = $poColdItemId; receivedQty = 12; rejectedQty = 0; batchNumber = "LOT-OVR-$ts"; expiryDate = '2027-06-01' })
    }
    Assert-Check ($rxOver.status -eq 400) "Inbound receive rejected over-delivery tolerance >110% (400)"

    $rxOk = Api 'PUT' "/orders/inbound/$poColdId/receive" $opTok @{
        items = @(@{ id = $poColdItemId; receivedQty = 2; rejectedQty = 1; batchNumber = "LOT-C-$ts"; expiryDate = '2027-06-01' })
    }
    Assert-Check ($rxOk.ok -and $rxOk.body.data.status -eq 'RECEIVED') "Operator received 2/10 (rejected=1, remaining=1 in Staging)"

    # 2. Put-away Gates: Close-while-staging, StorageCondition, Concurrency Conflict, MaxWeightKg, Heavy-S01 Suggest
    $closeWhileStaging = Api 'PUT' "/orders/inbound/$poColdId/close?reason=Early" $mgrTok
    Assert-Check ($closeWhileStaging.status -eq 400) "Close PO while goods remain in Staging rejected (400)"

    $putWrongZone = Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $poColdId; orderItemId = $poColdItemId; productId = $coldProdId
        locationId = $zoneABin.id; quantity = 1; expectedStockedQty = 0
    }
    Assert-Check ($putWrongZone.status -eq 400) "Put-away of COLD SKU into ZONE_A bin rejected (400)"

    $putAmbientIntoQua = Api 'POST' '/orders/inbound/suggest-location' $opTok @{
        warehouseId = 1; preferredZone = 'ZONE_B'; totalWeightKg = $coldUnitWeight
    }
    Assert-Check ($putAmbientIntoQua.ok -and $putAmbientIntoQua.body.data.shelf -eq 'S01') "Suggest-location for heavy ($coldUnitWeight kg > 100kg) COLD item selected ground shelf S01 ($($putAmbientIntoQua.body.data.binBarcode))"

    $putStaleVersion = Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $poColdId; orderItemId = $poColdItemId; productId = $coldProdId
        locationId = $zoneBBin.id; quantity = 1; expectedStockedQty = 99
    }
    Assert-Check ($putStaleVersion.status -eq 409) "Put-away with stale expectedStockedQty rejected with CONCURRENCY_CONFLICT (409)"

    # Putaway 1 valid COLD unit into ZB bin -> PARTIALLY_STOCKED -> SHORT_CLOSED
    $putOne = Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $poColdId; orderItemId = $poColdItemId; productId = $coldProdId
        locationId = $zoneBBin.id; quantity = 1; expectedStockedQty = 0
    }
    Assert-Check ($putOne.ok -and $putOne.body.data.status -eq 'PARTIALLY_STOCKED') "Put-away 1 valid COLD unit ($coldUnitWeight kg) into $($zoneBBin.barcode) emptied Staging -> PARTIALLY_STOCKED"

    $shortClosedCold = Api 'PUT' "/orders/inbound/$poColdId/close?reason=E2E_Complete" $mgrTok
    Assert-Check ($shortClosedCold.ok -and $shortClosedCold.body.data.status -eq 'SHORT_CLOSED') "Closed partial COLD PO cleanly -> SHORT_CLOSED"

    # 3. Full Rejection -> CLOSED_NO_STOCK & Zero Stock Added
    $poRej = Api 'POST' '/orders/inbound' $mgrTok @{
        orderCode = "PO-M3REJ-$ts"; warehouseId = 1; supplierId = $sup.id
        items = @(@{ productId = $ambProdId; expectedQty = 5; unitPrice = 30000 })
    }
    $poRejId = [long]$poRej.body.data.id
    $poRejItemId = [long]$poRej.body.data.items[0].id
    $rxAllRej = Api 'PUT' "/orders/inbound/$poRejId/receive" $opTok @{
        items = @(@{ id = $poRejItemId; receivedQty = 5; rejectedQty = 5; batchNumber = "LOT-REJ-$ts"; expiryDate = '2027-06-01' })
    }
    Assert-Check ($rxAllRej.ok -and $rxAllRej.body.data.status -eq 'CLOSED_NO_STOCK') "100% QC-rejected PO transitioned to CLOSED_NO_STOCK"
    $availAfterRej = (Api 'GET' '/orders/outbound/available-products?warehouseId=1' $admTok).body.data | Where-Object { $_.productId -eq $ambProdId }
    Assert-Check ($null -eq $availAfterRej -or $availAfterRej.onHandQty -eq 0) "CLOSED_NO_STOCK created zero sellable stock"

    # 4. Outbound Cancel While PICKING -> Releases ReservedQty + Adds PUTBACK Warning
    $poAmb = Api 'POST' '/orders/inbound' $mgrTok @{
        orderCode = "PO-M3AMB-$ts"; warehouseId = 1; supplierId = $sup.id
        items = @(@{ productId = $ambProdId; expectedQty = 5; unitPrice = 30000 })
    }
    $poAmbId = [long]$poAmb.body.data.id
    $poAmbItemId = [long]$poAmb.body.data.items[0].id
    Api 'PUT' "/orders/inbound/$poAmbId/receive" $opTok @{
        items = @(@{ id = $poAmbItemId; receivedQty = 5; rejectedQty = 0; batchNumber = "LOT-AMB-$ts"; expiryDate = '2027-08-01' })
    } | Out-Null
    $putOverWeight = Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $poAmbId; orderItemId = $poAmbItemId; productId = $ambProdId
        locationId = $zoneATightBin.id; quantity = 1; expectedStockedQty = 0
    }
    Assert-Check ($putOverWeight.status -eq 400) "Put-away exceeding bin maxWeightKg at $($zoneATightBin.barcode) rejected (400)"

    $putAmb = Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $poAmbId; orderItemId = $poAmbItemId; productId = $ambProdId
        locationId = $zoneABin.id; quantity = 5; expectedStockedQty = 0
    }
    Assert-Check ($putAmb.ok -and $putAmb.body.data.status -eq 'STOCKED') "Put-away 5 AMBIENT units into $($zoneABin.barcode) -> STOCKED"
    $ambBatchId = [long]$putAmb.body.data.items[0].productBatchId

    $soCancel = Api 'POST' '/orders/outbound' $mgrTok @{
        orderCode = "SO-M3CXL-$ts"; warehouseId = 1; partnerId = $cust.id; requiredDate = '2026-12-29 10:00'
        items = @(@{ productId = $ambProdId; requestedQty = 3 })
    }
    $soCancelId = [long]$soCancel.body.data.id
    $soAlloc = Api 'PUT' "/orders/outbound/$soCancelId/allocate-fefo" $mgrTok
    $soAllocId = [long]$soAlloc.body.data.items[0].allocations[0].id
    $soItemId  = [long]$soAlloc.body.data.items[0].id
    Assert-Check ($soAlloc.ok -and $soAlloc.body.data.status -eq 'ALLOCATED') "FEFO allocated 3 AMBIENT units -> ALLOCATED"

    $soPick = Api 'PUT' "/orders/outbound/$soCancelId/confirm-picking" $opTok @{
        pickerName = 'Lê Thủ Kho'; items = @(@{ orderItemId = $soItemId; pickAllocationId = $soAllocId; pickedQty = 3 })
    }
    Assert-Check ($soPick.ok -and $soPick.body.data.status -eq 'PICKING') "Operator confirmed picking -> PICKING"

    $doCancel = Api 'PUT' "/orders/outbound/$soCancelId/cancel" $mgrTok
    Assert-Check ($doCancel.ok -and $doCancel.body.data.status -eq 'CANCELLED' -and $doCancel.body.data.notes -like '*PUTBACK*') "Cancelled SO while PICKING -> CANCELLED with PUTBACK warning in notes"

    $ambAfterCancel = (Api 'GET' '/orders/outbound/available-products?warehouseId=1' $admTok).body.data | Where-Object { $_.productId -eq $ambProdId } | Select-Object -First 1
    Assert-Check ($ambAfterCancel.reservedQty -eq 0 -and $ambAfterCancel.availableQty -eq 5) "ReservedQty released cleanly back to 0 (availableQty=5)"

    # 5. RTV Rules: Reject CUST-* Partner, Quarantine Batch -> RTV Dispatch Cleans Stock
    $rtvBadPartner = Api 'POST' '/orders/outbound' $mgrTok @{
        orderCode = "RTV-BAD-$ts"; warehouseId = 1; partnerId = $cust.id
        items = @(@{ productId = $ambProdId; requestedQty = 1 })
    }
    Assert-Check ($rtvBadPartner.status -eq 400) "RTV order choosing CUST-* customer rejected (400)"

    # Quarantine the AMBIENT batch -> moves eligibility into rtvEligibleQty!
    $quarRes = Api 'PUT' "/inventory/batches/$ambBatchId/quarantine" $mgrTok @{ reason = 'Hàng lỗi vỏ E2E' }
    Assert-Check ($quarRes.ok) "Quarantined AMBIENT batch $ambBatchId -> QUARANTINE"

    $stockWithQuar = (Api 'GET' '/orders/outbound/available-products?warehouseId=1&includeUnavailable=true' $admTok).body.data | Where-Object { $_.productId -eq $ambProdId } | Select-Object -First 1
    Assert-Check ($stockWithQuar.availableQty -eq 0 -and $stockWithQuar.rtvEligibleQty -eq 5) "Quarantined stock excluded from sellable availableQty (0) and exposed as rtvEligibleQty (5)"

    $rtvOk = Api 'POST' '/orders/outbound' $mgrTok @{
        orderCode = "RTV-OK-$ts"; warehouseId = 1; partnerId = $sup.id
        items = @(@{ productId = $ambProdId; requestedQty = 5 })
    }
    $rtvId = [long]$rtvOk.body.data.id
    Assert-Check ($rtvOk.ok) "Created RTV order $rtvId to supplier $($sup.code)"
    $rtvDisp = Api 'PUT' "/orders/outbound/$rtvId/dispatch" $mgrTok
    Assert-Check ($rtvDisp.ok -and $rtvDisp.body.data.status -eq 'DISPATCHED') "Dispatched RTV-OK order cleanly (5 quarantined units returned to supplier)"

    # Clean up remaining 1 COLD unit via SO dispatch so 0 test stock remains!
    $soColdClean = Api 'POST' '/orders/outbound' $admTok @{
        orderCode = "SO-M3CLN-$ts"; warehouseId = 1; partnerId = $cust.id
        items = @(@{ productId = $coldProdId; requestedQty = 1 })
    }
    $coldSoId = [long]$soColdClean.body.data.id
    Assert-Check (Api 'PUT' "/orders/outbound/$coldSoId/dispatch" $admTok).ok "Dispatched remaining 1 COLD test unit cleanly"

    Write-Host "ALL $passed MODULE 3 LIVE EDGE-CASE ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
} finally {
    if ($ambProdId) { try { Api 'DELETE' "/masterdata/products/$ambProdId" $admTok | Out-Null } catch {} }
    if ($coldProdId) { try { Api 'DELETE' "/masterdata/products/$coldProdId" $admTok | Out-Null } catch {} }
    Write-Host "Module 3 E2E cleanup complete."
}
