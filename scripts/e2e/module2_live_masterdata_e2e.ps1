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
        return [pscustomobject]@{ ok = $false; status = $code; body = $null }
    }
}

function Assert-Check($cond, [string]$msg) {
    if (-not $cond) { throw "ASSERTION FAILED: $msg" }
    $script:passed++
    Write-Host "[PASS] $msg" -ForegroundColor Green
}

Write-Host "=== MODULE 2 LIVE E2E: CATEGORIES, SUPPLIERS, PRODUCTS, WAREHOUSES & LOCATIONS ==="

$admTok = (Api 'POST' '/auth/login' $null @{ username = 'admin'; password = '123456' }).body.data.accessToken
$mgrTok = (Api 'POST' '/auth/login' $null @{ username = 'manager01'; password = '1234567' }).body.data.accessToken
$opTok  = (Api 'POST' '/auth/login' $null @{ username = 'operator01'; password = '123456' }).body.data.accessToken
Assert-Check ($admTok -and $mgrTok -and $opTok) "Logged in Admin, Manager, and Operator"

$parentCatId = $null; $childCatId = $null; $supId = $null; $prodId = $null; $tempSoId = $null
try {
    # 1. Categories: hierarchy, cycle detection, soft-delete & restore guards
    $opCat = Api 'POST' '/masterdata/categories' $opTok @{ code = "CATOP-$ts"; name = 'Denied' }
    Assert-Check ($opCat.status -eq 403) "Operator blocked from POST /masterdata/categories (403)"

    $pCat = Api 'POST' '/masterdata/categories' $admTok @{ code = "CAT-P-$ts"; name = "Nhóm Cha E2E $ts" }
    $parentCatId = [long]$pCat.body.data.id
    $cCat = Api 'POST' '/masterdata/categories' $admTok @{ code = "CAT-C-$ts"; name = "Nhóm Con E2E $ts"; parentId = $parentCatId }
    $childCatId = [long]$cCat.body.data.id
    Assert-Check ($pCat.ok -and $cCat.ok) "Created hierarchical categories $parentCatId -> $childCatId"

    $delParentWithChild = Api 'DELETE' "/masterdata/categories/$parentCatId" $admTok
    Assert-Check ($delParentWithChild.status -eq 400) "Soft-delete parent category with active child rejected (400)"

    $cycleCat = Api 'PUT' "/masterdata/categories/$parentCatId" $admTok @{ code = "CAT-P-$ts"; name = "Nhóm Cha E2E $ts"; parentId = $childCatId }
    Assert-Check ($cycleCat.status -eq 400) "Category hierarchy cycle rejected (400)"

    Assert-Check (Api 'DELETE' "/masterdata/categories/$childCatId" $admTok).ok "Soft-deleted child category"
    Assert-Check (Api 'DELETE' "/masterdata/categories/$parentCatId" $admTok).ok "Soft-deleted parent category after child removed"

    $restoreChildEarly = Api 'POST' "/masterdata/categories/$childCatId/restore" $admTok
    Assert-Check ($restoreChildEarly.status -eq 400) "Restore child category while parent is deleted rejected (400)"

    Assert-Check (Api 'POST' "/masterdata/categories/$parentCatId/restore" $admTok).ok "Restored parent category"
    Assert-Check (Api 'POST' "/masterdata/categories/$childCatId/restore" $admTok).ok "Restored child category"

    # 2. Suppliers: RBAC, empty fields stay clean, immutable code
    $opSup = Api 'POST' '/masterdata/suppliers' $opTok @{ code = "SUPOP-$ts"; name = 'Denied' }
    Assert-Check ($opSup.status -eq 403) "Operator blocked from POST /masterdata/suppliers (403)"

    $supRes = Api 'POST' '/masterdata/suppliers' $admTok @{
        code = "SUP-E2E-$ts"
        name = "NCC Kiểm Thử $ts"
        categories = @(@{ id = $childCatId })
    }
    Assert-Check ($supRes.ok) "Created scoped supplier SUP-E2E-$ts linked to child category"
    $supId = [long]$supRes.body.data.id

    $chgSupCode = Api 'PUT' "/masterdata/suppliers/$supId" $admTok @{ code = "SUP-CHANGED-$ts"; name = "NCC Kiểm Thử $ts" }
    Assert-Check ($chgSupCode.status -eq 400) "Changing immutable supplier code rejected (400)"

    # 3. Products: AI SKU suggest, stock bounds, wms_supplier_category, EAN-13 auto-gen, PRICE_VIEW, hard-delete
    $aiSku = Api 'POST' '/masterdata/products/ai-suggest-sku' $mgrTok @{ name = "Sữa tươi thanh trùng E2E $ts" }
    Assert-Check ($aiSku.ok -and $aiSku.body.data.sku -and $aiSku.body.data.storageZone) "AI SKU suggestion returned valid SKU ($($aiSku.body.data.sku), zone=$($aiSku.body.data.storageZone))"

    $badBounds1 = Api 'POST' '/masterdata/products' $admTok @{
        sku = "SKU-BAD1-$ts"; name = 'Bad Bounds 1'; unit = 'Hộp'; categoryId = $childCatId; supplierId = $supId
        safetyStock = 50; reorderPoint = 20; maxStock = 500
    }
    Assert-Check ($badBounds1.status -eq 400) "Product rejected when safetyStock > reorderPoint (400)"

    $badBounds2 = Api 'POST' '/masterdata/products' $admTok @{
        sku = "SKU-BAD2-$ts"; name = 'Bad Bounds 2'; unit = 'Hộp'; categoryId = $childCatId; supplierId = $supId
        safetyStock = 10; reorderPoint = 600; maxStock = 500
    }
    Assert-Check ($badBounds2.status -eq 400) "Product rejected when reorderPoint > maxStock (400)"

    $allCats = (Api 'GET' '/masterdata/categories' $admTok).body.data
    $otherCat = $allCats | Where-Object { $_.id -ne $childCatId -and $_.id -ne $parentCatId -and $_.isActive -eq $true } | Select-Object -First 1
    if ($otherCat) {
        $mismatchSupCat = Api 'POST' '/masterdata/products' $admTok @{
            sku = "SKU-MISMATCH-$ts"; name = 'Mismatch Scope'; unit = 'Hộp'; categoryId = $otherCat.id; supplierId = $supId
        }
        Assert-Check ($mismatchSupCat.status -eq 400) "Product rejected when supplier does not supply chosen category (400)"
    }

    $prodCreate = Api 'POST' '/masterdata/products' $admTok @{
        sku = "SKU-M2-$ts"; name = "Sản phẩm E2E Module 2 ($ts)"; unit = 'Hộp'
        categoryId = $childCatId; supplierId = $supId
        purchasePrice = 15000; sellingPrice = 22000
        safetyStock = 5; reorderPoint = 15; maxStock = 100
    }
    Assert-Check ($prodCreate.ok -and $prodCreate.body.data.barcode -match '^893\d{10}$') "Created product with auto EAN-13 barcode ($($prodCreate.body.data.barcode))"
    $prodId = [long]$prodCreate.body.data.id
    $barcode = $prodCreate.body.data.barcode

    $opScanBc = Api 'GET' "/masterdata/products/barcode/$barcode" $opTok
    $opScanSku = Api 'GET' "/masterdata/products/sku/SKU-M2-$ts" $opTok
    Assert-Check ($opScanBc.ok -and $null -eq $opScanBc.body.data.purchasePrice -and $opScanSku.ok -and $null -eq $opScanSku.body.data.sellingPrice) "Operator barcode/SKU lookup masks purchasePrice & sellingPrice"

    $opEditPrice = Api 'PUT' "/masterdata/products/$prodId" $opTok @{ purchasePrice = 99999; sellingPrice = 99999 }
    Assert-Check ($opEditPrice.status -eq 403) "Operator blocked from modifying product prices via PUT /products/{id} (403)"

    $mgrHardDel = Api 'DELETE' "/masterdata/products/$prodId/hard" $mgrTok
    Assert-Check ($mgrHardDel.status -eq 403) "Manager blocked from Admin-only hard delete (403)"

    $hardDelSeed = Api 'DELETE' '/masterdata/products/1/hard' $admTok
    Assert-Check ($hardDelSeed.status -eq 400) "Hard delete blocked on product with existing batches/stock (400)"

    $hardDelClean = Api 'DELETE' "/masterdata/products/$prodId/hard" $admTok
    Assert-Check ($hardDelClean.ok) "Hard delete succeeded on clean unused E2E product"
    $prodId = $null

    # 4. Warehouses & Locations: non-admin trustedIps guard, warehouse active-stock guard, reserved bin lock guard
    $mgrCreateWhIp = Api 'POST' '/masterdata/warehouses' $mgrTok @{
        code = "WHMGR$($ts % 1000)"; name = 'Kho Test Manager'; trustedIps = '10.0.0.0/8'
    }
    Assert-Check ($mgrCreateWhIp.status -eq 403) "Manager blocked from setting trustedIps on POST /warehouses (403)"

    $mgrUpdateWhIp = Api 'PUT' '/masterdata/warehouses/1' $mgrTok @{ trustedIps = '10.0.0.0/8' }
    Assert-Check ($mgrUpdateWhIp.status -eq 403) "Manager blocked from modifying trustedIps on PUT /warehouses/1 (403)"

    $deactWhWithStock = Api 'PATCH' '/masterdata/warehouses/1/status' $admTok @{ isActive = $false }
    Assert-Check ($deactWhWithStock.status -eq 400) "Deactivating WH01 with active stock rejected (400)"

    $occ = (Api 'GET' '/masterdata/locations/occupancy' $mgrTok).body.data
    $emptyBin = $occ | Where-Object { $_.warehouseId -eq 1 -and $_.status -eq 'EMPTY' -and $_.isActive -eq $true } | Select-Object -First 1
    if ($emptyBin) {
        Assert-Check (Api 'PATCH' "/masterdata/locations/$($emptyBin.id)/status?isActive=false" $mgrTok).ok "Locked empty bin $($emptyBin.barcode) for maintenance"
        Assert-Check (Api 'PATCH' "/masterdata/locations/$($emptyBin.id)/status?isActive=true" $mgrTok).ok "Unlocked empty bin $($emptyBin.barcode)"
    }

    # Test reserved bin lock guard using temporary 1-qty SO allocated FEFO then cancelled cleanly
    $avail = (Api 'GET' '/orders/outbound/available-products' $admTok).body.data | Where-Object { $_.warehouseId -eq 1 -and $_.availableQty -ge 1 } | Select-Object -First 1
    $partner = (Api 'GET' '/orders/outbound/partners?warehouseId=1' $admTok).body.data | Where-Object { $_.code -like 'CUST-*' } | Select-Object -First 1
    $so = Api 'POST' '/orders/outbound' $admTok @{
        orderCode = "SO-M2BIN-$ts"; warehouseId = 1; partnerId = $partner.id
        items = @(@{ productId = $avail.productId; requestedQty = 1 })
    }
    $tempSoId = [long]$so.body.data.id
    $allocRes = Api 'PUT' "/orders/outbound/$tempSoId/allocate-fefo" $admTok
    if ($allocRes.ok) {
        $occAfter = (Api 'GET' '/masterdata/locations/occupancy' $admTok).body.data
        $reservedBin = $occAfter | Where-Object { $_.warehouseId -eq 1 -and $_.reservedQty -gt 0 } | Select-Object -First 1
        Assert-Check ($null -ne $reservedBin) "Confirmed bin $($reservedBin.barcode) shows reservedQty=$($reservedBin.reservedQty) in /locations/occupancy"
        $lockReserved = Api 'PATCH' "/masterdata/locations/$($reservedBin.id)/status?isActive=false" $mgrTok
        Assert-Check ($lockReserved.status -eq 400) "Locking bin $($reservedBin.barcode) while reservedQty > 0 rejected (400)"
    }

    $wh2LocsMgr = Api 'GET' '/masterdata/locations?warehouseId=2' $mgrTok
    Assert-Check ($wh2LocsMgr.status -eq 403) "WH01 Manager blocked from WH02 locations (403)"

    # 5. Enterprise MasterData & Bin Protection Guards
    $quaBin = $occ | Where-Object { $_.warehouseId -eq 1 -and $_.zone -eq 'ZONE_QUA' } | Select-Object -First 1
    if ($quaBin) {
        $lockQua = Api 'PATCH' "/masterdata/locations/$($quaBin.id)/status?isActive=false" $admTok
        Assert-Check ($lockQua.status -eq 400) "Locking system quarantine bin ZONE_QUA ($($quaBin.barcode)) rejected (400)"
    }

    $occupiedBin = $occ | Where-Object { $_.warehouseId -eq 1 -and $_.onHandQty -gt 0 -and $_.reservedQty -eq 0 } | Select-Object -First 1
    if ($occupiedBin) {
        $lockOcc = Api 'PATCH' "/masterdata/locations/$($occupiedBin.id)/status?isActive=false" $mgrTok
        Assert-Check ($lockOcc.status -eq 400) "Locking occupied bin $($occupiedBin.barcode) with onHandQty=$($occupiedBin.onHandQty) rejected (400)"
    }

    $mutateStockedProd = Api 'PUT' '/masterdata/products/1' $admTok @{ storageCondition = 'COLD' }
    Assert-Check ($mutateStockedProd.status -eq 400) "Mutating storageCondition on stocked seed product rejected (400)"

    $badCidr = Api 'PUT' '/masterdata/warehouses/1' $admTok @{ trustedIps = '999.999.1.0/99' }
    Assert-Check ($badCidr.status -eq 400) "Malformed CIDR in warehouse trustedIps rejected (400)"

    Write-Host "ALL $passed MODULE 2 LIVE MASTERDATA & LABELS ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
} finally {
    if ($tempSoId) { try { Api 'PUT' "/orders/outbound/$tempSoId/cancel" $admTok | Out-Null } catch {} }
    if ($prodId) { try { Api 'DELETE' "/masterdata/products/$prodId/hard" $admTok | Out-Null } catch {} }
    docker exec wms-mysql mysql -u root -ppassword123 -D wms_db -e "DELETE FROM wms_supplier_category WHERE supplier_id = $(if ($supId) { $supId } else { -1 }); DELETE FROM wms_supplier WHERE id = $(if ($supId) { $supId } else { -1 }); DELETE FROM wms_category WHERE id = $(if ($childCatId) { $childCatId } else { -1 }); DELETE FROM wms_category WHERE id = $(if ($parentCatId) { $parentCatId } else { -1 });" | Out-Null
    Write-Host "Module 2 E2E cleanup complete."
}
