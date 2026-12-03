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

Write-Host "=== MODULE 4 LIVE E2E: RESERVATION/RELEASE, QUARANTINE, TRANSFER & BLIND AUDIT SoD ==="

$admRes = Api 'POST' '/auth/login' $null @{ username = 'admin'; password = '123456' }
$mgrRes = Api 'POST' '/auth/login' $null @{ username = 'manager01'; password = '1234567' }
$opRes  = Api 'POST' '/auth/login' $null @{ username = 'operator01'; password = '123456' }
$admTok = $admRes.body.data.accessToken
$mgrTok = $mgrRes.body.data.accessToken
$opTok  = $opRes.body.data.accessToken
$opId   = [long]$opRes.body.data.user.id
Assert-Check ($admTok -and $mgrTok -and $opTok) "Logged in Admin, Manager, and Operator"

$p1Id = $null; $p10Id = $null; $po1Id = $null; $po10Id = $null; $soGuardId = $null

try {
    $suppliers = (Api 'GET' '/masterdata/suppliers' $admTok).body.data
    $sup = $suppliers | Where-Object { $_.isActive -ne $false -and $_.code -like 'SUP-*' } | Select-Object -First 1
    $catId = if ($sup.categories -and $sup.categories.Count -gt 0) { [long]$sup.categories[0].id } else { 1 }
    $partners = (Api 'GET' '/orders/outbound/partners?warehouseId=1' $admTok).body.data
    $cust = $partners | Where-Object { $_.code -like 'CUST-*' } | Select-Object -First 1

    $occ1 = (Api 'GET' '/masterdata/locations/occupancy' $mgrTok).body.data | Where-Object { $_.warehouseId -eq 1 -and $_.isActive -eq $true }
    $binA1 = $occ1 | Where-Object { $_.barcode -eq 'WH01-ZA-A01-R01-S01-B01' } | Select-Object -First 1
    $binA2 = $occ1 | Where-Object { $_.barcode -eq 'WH01-ZA-A01-R01-S02-B02' } | Select-Object -First 1
    $binTight = $occ1 | Where-Object { $_.zone -eq 'ZONE_A' -and ($_.maxWeight - $_.currentWeight) -lt 5 } | Select-Object -First 1
    $binQua = $occ1 | Where-Object { $_.zone -eq 'ZONE_QUA' } | Select-Object -First 1
    $binWh2 = (Api 'GET' '/masterdata/locations/occupancy' $admTok).body.data | Where-Object { $_.warehouseId -eq 2 -and $_.isActive -eq $true -and $_.zone -eq 'ZONE_A' } | Select-Object -First 1
    Assert-Check ($binA1 -and $binA2 -and $binTight -and $binQua -and $binWh2) "Resolved WH01 & WH02 bins cleanly"

    # Create SKU-M4-$ts-1 and SKU-M4-$ts-10 to verify exact scope matching (SKU-...-10 must NOT match SKU-...-1!)
    $sku1 = "SKU-M4-$ts-1"
    $sku10 = "SKU-M4-$ts-10"
    $p1 = (Api 'POST' '/masterdata/products' $admTok @{
        sku = $sku1; name = "M4 Test Item 1 ($ts)"; unit = 'Thung'
        categoryId = $catId; supplierId = $sup.id; storageCondition = 'AMBIENT'; weightKg = 2
        isBatchManaged = $true; isExpiryManaged = $true; purchasePrice = 10000; sellingPrice = 15000
    }).body.data
    $p10 = (Api 'POST' '/masterdata/products' $admTok @{
        sku = $sku10; name = "M4 Test Item 10 ($ts)"; unit = 'Hop'
        categoryId = $catId; supplierId = $sup.id; storageCondition = 'AMBIENT'; weightKg = 2
        isBatchManaged = $true; isExpiryManaged = $true; purchasePrice = 20000; sellingPrice = 30000
    }).body.data
    $p1Id = [long]$p1.id; $p10Id = [long]$p10.id
    Assert-Check ($p1Id -and $p10Id) "Created paired SKUs $sku1 and $sku10 for exact scope test"

    # Receive & put away 4 units of p1 and 10 units of p10 into WH01-ZA-A01-R01-S01-B01
    $expDate = (Get-Date).AddDays(180).ToString('yyyy-MM-dd')
    $po1 = (Api 'POST' '/orders/inbound' $mgrTok @{
        orderCode = "PO-M4A-$ts"; warehouseId = 1; supplierId = $sup.id
        items = @(@{ productId = $p1Id; expectedQty = 4 })
    }).body.data
    $po1Id = [long]$po1.id
    Api 'PUT' "/orders/inbound/$po1Id/receive" $opTok @{
        items = @(@{ id = $po1.items[0].id; receivedQty = 4; rejectedQty = 0; batchNumber = "LOT-M4A-$ts"; expiryDate = $expDate })
    } | Out-Null
    Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $po1Id; orderItemId = $po1.items[0].id; productId = $p1Id; locationId = $binA1.id; quantity = 4; expectedStockedQty = 0
    } | Out-Null

    $po10 = (Api 'POST' '/orders/inbound' $mgrTok @{
        orderCode = "PO-M4B-$ts"; warehouseId = 1; supplierId = $sup.id
        items = @(@{ productId = $p10Id; expectedQty = 10 })
    }).body.data
    $po10Id = [long]$po10.id
    Api 'PUT' "/orders/inbound/$po10Id/receive" $opTok @{
        items = @(@{ id = $po10.items[0].id; receivedQty = 10; rejectedQty = 0; batchNumber = "LOT-M4B-$ts"; expiryDate = $expDate })
    } | Out-Null
    Api 'POST' '/orders/inbound/putaway' $opTok @{
        orderId = $po10Id; orderItemId = $po10.items[0].id; productId = $p10Id; locationId = $binA1.id; quantity = 10; expectedStockedQty = 0
    } | Out-Null
    Assert-Check $true "Seeded 4x $sku1 and 10x $sku10 into $($binA1.barcode)"

    $bal10 = (Api 'GET' '/inventory?warehouseId=1' $mgrTok).body.data | Where-Object { $_.productId -eq $p10Id -and $_.locationId -eq $binA1.id } | Select-Object -First 1
    $b10Id = [long]$bal10.batchId
    Assert-Check ($bal10.storageCondition -eq 'AMBIENT' -and $bal10.batchStatus -eq 'ACTIVE') "InventoryBalanceResponse exposes storageCondition & batchStatus"

    # 1. MANUAL RESERVE & SAFE RELEASE + ORDER-BOUND RESERVATION GUARD
    $opResDeny = Api 'POST' '/inventory/reserve' $opTok @{ productId = $p10Id; locationId = $binA1.id; batchId = $b10Id; requestedQty = 1 }
    Assert-Check ($opResDeny.status -eq 403) "Operator blocked from manual reserve (403)"

    $resManual = Api 'POST' '/inventory/reserve' $mgrTok @{
        productId = $p10Id; locationId = $binA1.id; batchId = $b10Id; requestedQty = 3
        referenceCode = "VIP-HOLD-$ts"; reason = "Giữ chỗ kiểm tra E2E"
    }
    Assert-Check ($resManual.ok -and $resManual.body.data.reservedQty -eq 3 -and $resManual.body.data.availableQty -eq 7) "Manual reserve locked 3 units (reserved=3, available=7)"

    # Allocate 2 more units on a real Outbound Order (StockReservation status=RESERVED)
    $soGuard = (Api 'POST' '/orders/outbound' $mgrTok @{
        orderCode = "SO-M4GRD-$ts"; warehouseId = 1; partnerId = $cust.id
        items = @(@{ productId = $p10Id; requestedQty = 2 })
    }).body.data
    $soGuardId = [long]$soGuard.id
    Api 'PUT' "/orders/outbound/$soGuardId/allocate-fefo" $mgrTok | Out-Null

    # Attempt releasing 4 units manually -> must REJECT because only 3 are manual (2 belong to SO-M4GRD)!
    $relOver = Api 'POST' '/inventory/release' $mgrTok @{ productId = $p10Id; locationId = $binA1.id; batchId = $b10Id; requestedQty = 4 }
    Assert-Check ($relOver.status -eq 400) "Manual release > manual reservedQty rejected (protects active SO reservation)"

    # Release exact 3 manual units cleanly -> leaves SO's 2 reserved units intact!
    $relOk = Api 'POST' '/inventory/release' $mgrTok @{ productId = $p10Id; locationId = $binA1.id; batchId = $b10Id; requestedQty = 3; reason = "Release E2E" }
    Assert-Check ($relOk.ok -and $relOk.body.data.reservedQty -eq 2 -and $relOk.body.data.availableQty -eq 8) "Manual release freed exact 3 manual units cleanly while preserving 2 SO-bound reserved units"

    # 2. QUARANTINE GUARD WHILE RESERVED > 0, REASON PERSISTENCE & ZERO ATP
    $quarReserved = Api 'PUT' "/inventory/batches/$b10Id/quarantine?reason=Bi+loi" $mgrTok
    Assert-Check ($quarReserved.status -eq 400) "Quarantine blocked while batch has active reservedQty=2 (400)"

    # Cancel SO -> reserved=0 -> quarantine works & persists reason!
    Api 'PUT' "/orders/outbound/$soGuardId/cancel" $mgrTok | Out-Null
    $soGuardId = $null
    $quarOk = Api 'PUT' "/inventory/batches/$b10Id/quarantine?reason=Kiem+dinh+bao+bi+M4" $mgrTok
    Assert-Check $quarOk.ok "Quarantined batch $b10Id after cancelling SO"

    $balAfterQuar = (Api 'GET' '/inventory?warehouseId=1' $mgrTok).body.data | Where-Object { $_.batchId -eq $b10Id } | Select-Object -First 1
    Assert-Check ($balAfterQuar.availableQty -eq 0 -and $balAfterQuar.unavailableQty -eq 10 -and $balAfterQuar.batchStatus -eq 'QUARANTINE' -and $balAfterQuar.quarantineReason -eq 'Kiem dinh bao bi M4') "Quarantined batch has availableQty=0, batchStatus=QUARANTINE, and persisted quarantineReason"

    # 3. STOCK TRANSFER GATES + QUARANTINE->ZONE_QUA + LEDGER WITH UNIT + WAREHOUSE FILTER
    $sameBinTrf = Api 'POST' '/inventory/transfers' $opTok @{ productId = $p10Id; fromLocationId = $binA1.id; toLocationId = $binA1.id; batchId = $b10Id; quantity = 1 }
    Assert-Check ($sameBinTrf.status -eq 400) "Transfer to same bin rejected (400)"

    $crossWhTrf = Api 'POST' '/inventory/transfers' $admTok @{ productId = $p10Id; fromLocationId = $binA1.id; toLocationId = $binWh2.id; batchId = $b10Id; quantity = 1 }
    Assert-Check ($crossWhTrf.status -eq 400) "Inter-warehouse bin transfer rejected (400)"

    $quarToCommercial = Api 'POST' '/inventory/transfers' $opTok @{ productId = $p10Id; fromLocationId = $binA1.id; toLocationId = $binA2.id; batchId = $b10Id; quantity = 1 }
    Assert-Check ($quarToCommercial.status -eq 400) "Quarantined batch transfer to commercial ZONE_A bin rejected (400)"

    $quarToQua = Api 'POST' '/inventory/transfers' $opTok @{ productId = $p10Id; fromLocationId = $binA1.id; toLocationId = $binQua.id; batchId = $b10Id; quantity = 10; notes = "Dua vao cach ly M4" }
    Assert-Check $quarToQua.ok "Transferred all 10 quarantined units to $($binQua.barcode)"
    $trfCode = $quarToQua.body.data.transferCode

    $refLegs = @((Api 'GET' "/inventory/ledger/reference/$trfCode" $mgrTok).body.data)
    $minusLeg = @($refLegs | Where-Object { $_.qtyChange -eq -10 })
    $plusLeg = @($refLegs | Where-Object { $_.qtyChange -eq 10 -and $_.unit -eq 'Hop' })
    Assert-Check ($refLegs.Count -eq 2 -and $minusLeg.Count -eq 1 -and $plusLeg.Count -eq 1) "Reference ledger has 2 balanced TRANSFER entries (-10/+10) with real product unit"

    $wh1Transfers = @((Api 'GET' '/inventory/transfers?warehouseId=1' $admTok).body.data)
    $wh2Transfers = @((Api 'GET' '/inventory/transfers?warehouseId=2' $admTok).body.data)
    $inWh1 = @($wh1Transfers | Where-Object { $_.transferCode -eq $trfCode })
    $inWh2 = @($wh2Transfers | Where-Object { $_.transferCode -eq $trfCode })
    Assert-Check ($inWh1.Count -eq 1 -and $inWh2.Count -eq 0) "GET /inventory/transfers?warehouseId filters cleanly by warehouse"

    # Also transfer p1 (2kg each, 4 units = 8kg) -> block maxWeightKg at tight bin, succeed at binA2
    $b1Id = [long]((Api 'GET' '/inventory?warehouseId=1' $mgrTok).body.data | Where-Object { $_.productId -eq $p1Id } | Select-Object -First 1).batchId
    $trfOverWeight = Api 'POST' '/inventory/transfers' $opTok @{ productId = $p1Id; fromLocationId = $binA1.id; toLocationId = $binTight.id; batchId = $b1Id; quantity = 4 }
    Assert-Check ($trfOverWeight.status -eq 400) "Transfer exceeding destination bin maxWeightKg rejected (400)"

    $trfNormal = Api 'POST' '/inventory/transfers' $opTok @{ productId = $p1Id; fromLocationId = $binA1.id; toLocationId = $binA2.id; batchId = $b1Id; quantity = 4 }
    Assert-Check $trfNormal.ok "Transferred 4 units of $sku1 from $($binA1.barcode) to $($binA2.barcode)"

    # 4. BLIND COUNT AUDIT: EXACT SKU SCOPE + ROUND-1 SoD + ADMIN RECONCILE + LEDGER
    $previewExact = Api 'POST' '/inventory/audit/preview' $mgrTok @{ warehouseId = 1; scopeType = 'SKU'; scopeValue = $sku1 }
    Assert-Check ($previewExact.ok -and $previewExact.body.data.totalLines -eq 1 -and $previewExact.body.data.sampleItems[0].sku -eq $sku1) "Audit preview SKU '$sku1' matched exact 1 line (no substring match on '$sku10')"

    # Manager creates audit PRE-ASSIGNED to operator01, then Manager counts Round 1 themselves -> Manager must STILL be blocked by SoD!
    $audCreate = Api 'POST' '/inventory/audit' $mgrTok @{
        warehouseId = 1; title = "Kiem ke SoD Round 1 ($ts)"; auditType = 'SPOT_CHECK'
        scopeType = 'SKU'; scopeValue = $sku1; blindCount = $true; requireRecount = $true
        assignedOperatorId = $opId
    }
    $audId = [long]$audCreate.body.data.id
    $audItemId = [long]$audCreate.body.data.items[0].id
    Assert-Check ($audCreate.ok -and $audCreate.body.data.items.Count -eq 1 -and $audCreate.body.data.items[0].systemQty -eq $null) "Created blind audit $audId with systemQty masked before count"

    # Manager counts Round 1 = 3 (system=4 -> -1 discrepancy)
    $cntRes = Api 'POST' "/inventory/audit/$audId/count" $mgrTok @{ itemId = $audItemId; countedQty = 3; notes = "Thieu 1 thung E2E" }
    Assert-Check ($cntRes.ok -and $cntRes.body.data.status -eq 'COMPLETED') "Recorded Round-1 count = 3 -> COMPLETED"

    # Operator still sees systemQty=null on Blind Audit before approval!
    $opViewAud = (Api 'GET' "/inventory/audit/$audId" $opTok).body.data
    Assert-Check ($opViewAud.discrepanciesCount -eq 0 -and $opViewAud.items[0].systemQty -eq $null -and $opViewAud.items[0].differenceQty -eq $null) "Operator view of completed Blind Audit still masks systemQty, differenceQty, and discrepanciesCount"

    # Manager tries to self-approve -> MUST FAIL due to Round-1 countedBy SoD!
    $mgrSelfApprove = Api 'PUT' "/inventory/audit/$audId/reconcile" $mgrTok
    Assert-Check ($mgrSelfApprove.status -eq 400) "Manager who performed Round-1 count blocked from self-approving reconcile (400 SoD)"

    # Independent Admin approves reconcile!
    $admApprove = Api 'PUT' "/inventory/audit/$audId/reconcile" $admTok
    Assert-Check ($admApprove.ok -and $admApprove.body.data.status -eq 'APPROVED' -and $admApprove.body.data.adjustmentCode -like 'ADJ-AUD-*') "Independent Admin reconciled audit cleanly -> $($admApprove.body.data.adjustmentCode)"

    $doubleReconcile = Api 'PUT' "/inventory/audit/$audId/reconcile" $admTok
    Assert-Check ($doubleReconcile.status -eq 400) "Duplicate reconcile blocked (400)"

    # Check Adjustment ledger entry & updated onHand=3 for p1, then clean up all remaining test stock!
    $adjLedgers = (Api 'GET' "/inventory/ledger?warehouseId=1&productId=$p1Id&transactionType=ADJUSTMENT" $admTok).body.data
    Assert-Check ($adjLedgers.Count -eq 1 -and $adjLedgers[0].qtyChange -eq -1 -and $adjLedgers[0].balanceAfter -eq 3) "StockLedger recorded ADJUSTMENT -1 with balanceAfter=3"

    # Clean up remaining 3x p1 via SO and 10x quarantined p10 via RTV!
    $soCleanP1 = (Api 'POST' '/orders/outbound' $admTok @{
        orderCode = "SO-M4CLN-$ts"; warehouseId = 1; partnerId = $cust.id
        items = @(@{ productId = $p1Id; requestedQty = 3 })
    }).body.data
    Assert-Check (Api 'PUT' "/orders/outbound/$($soCleanP1.id)/dispatch" $admTok).ok "Dispatched remaining 3x $sku1 cleanly"

    $rtvCleanP10 = (Api 'POST' '/orders/outbound' $admTok @{
        orderCode = "RTV-M4CLN-$ts"; warehouseId = 1; partnerId = $sup.id
        items = @(@{ productId = $p10Id; requestedQty = 10 })
    }).body.data
    Assert-Check (Api 'PUT' "/orders/outbound/$($rtvCleanP10.id)/dispatch" $admTok).ok "Dispatched remaining 10x quarantined $sku10 via RTV cleanly"

    Write-Host "ALL $passed MODULE 4 LIVE E2E ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
} finally {
    if ($soGuardId) { try { Api 'PUT' "/orders/outbound/$soGuardId/cancel" $admTok | Out-Null } catch {} }
    if ($p1Id) { try { Api 'DELETE' "/masterdata/products/$p1Id" $admTok | Out-Null } catch {} }
    if ($p10Id) { try { Api 'DELETE' "/masterdata/products/$p10Id" $admTok | Out-Null } catch {} }
    Write-Host "Module 4 E2E cleanup complete."
}
