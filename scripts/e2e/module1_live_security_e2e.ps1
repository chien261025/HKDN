$ErrorActionPreference = 'Stop'
$baseNginx = 'http://localhost:3000/api'
$baseBackend = 'http://localhost:8080/api/v1'
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$testUser = "e2e_sec_$ts"
$testEmail = "e2e_sec_${ts}@smartwms.vn"
$testPass1 = 'SecPass@123'
$testPass2 = 'SecPass@456'
$testIp = '203.0.113.77'
$testDfp = "DFP-E2E-$ts"
$passed = 0

function Invoke-Api {
    param(
        [string]$Uri,
        [string]$Method = 'GET',
        [string]$Token = $null,
        $Body = $null,
        [hashtable]$ExtraHeaders = @{}
    )
    $headers = @{}
    foreach ($k in $ExtraHeaders.Keys) { $headers[$k] = $ExtraHeaders[$k] }
    if ($Token) { $headers['Authorization'] = "Bearer $Token" }
    $params = @{ Method = $Method; Uri = $Uri; Headers = $headers }
    if ($null -ne $Body) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = ($Body | ConvertTo-Json -Depth 10)
    }
    try {
        $res = Invoke-RestMethod @params
        return [pscustomobject]@{ ok = $true; status = 200; body = $res; errMsg = '' }
    } catch {
        $resp = $_.Exception.Response
        $code = if ($resp) { [int]$resp.StatusCode } else { 0 }
        $errBody = ''
        if ($resp) {
            try {
                $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
                $errBody = $reader.ReadToEnd()
                $reader.Dispose()
            } catch {}
        }
        return [pscustomobject]@{ ok = $false; status = $code; body = $null; errMsg = $errBody }
    }
}

function Assert-Check($cond, [string]$msg) {
    if (-not $cond) { throw "ASSERTION FAILED: $msg" }
    $script:passed++
    Write-Host "[PASS] $msg" -ForegroundColor Green
}

Write-Host "=== MODULE 1 LIVE E2E: IDENTITY, RBAC, FIFO SESSIONS, IDOR, OTP & BRUTE-FORCE ==="

# 0. Log in Admin & Manager
$adm = Invoke-Api -Uri "$baseNginx/auth/login" -Method 'POST' -Body @{ username = 'admin'; password = '123456' }
Assert-Check ($adm.ok -and $adm.body.data.accessToken) "Admin login succeeded"
$admTok = $adm.body.data.accessToken

$mgr = Invoke-Api -Uri "$baseNginx/auth/login" -Method 'POST' -Body @{ username = 'manager01'; password = '1234567' }
Assert-Check ($mgr.ok -and $mgr.body.data.accessToken) "Manager login succeeded"
$mgrTok = $mgr.body.data.accessToken

# 1. Create dedicated test user via Admin POST /users
$createRes = Invoke-Api -Uri "$baseNginx/users" -Method 'POST' -Token $admTok -Body @{
    username = $testUser
    password = $testPass1
    fullName = "E2E Security User"
    email = $testEmail
    phone = "0909999888"
    role = "ROLE_OPERATOR"
    assignedWarehouseIds = @(1)
    primaryWarehouseId = 1
}
Assert-Check ($createRes.ok -and $createRes.body.data.username -eq $testUser) "Admin created isolated test user $testUser (id=$($createRes.body.data.id))"
$testUserId = [long]$createRes.body.data.id
Assert-Check ($null -eq $createRes.body.data.lastLoginIp -and $null -eq $createRes.body.data.lastLoginAt) "Newly created user has null lastLoginIp & lastLoginAt before first login"

try {
    # 2. RBAC checks on Operator & Manager
    $login1 = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp; 'User-Agent' = 'Chrome/120 Device1' } -Body @{ username = $testUser; password = $testPass1 }
    Assert-Check ($login1.ok) "Test operator Device 1 logged in"
    $tok1 = $login1.body.data.accessToken

    $opGetUsers = Invoke-Api -Uri "$baseNginx/users" -Method 'GET' -Token $tok1
    Assert-Check ($opGetUsers.status -eq 403) "Operator blocked from GET /users (403)"

    $opRbac = Invoke-Api -Uri "$baseNginx/users/rbac/matrix" -Method 'GET' -Token $tok1
    Assert-Check ($opRbac.status -eq 403) "Operator blocked from GET /users/rbac/matrix (403)"

    $opCreate = Invoke-Api -Uri "$baseNginx/users" -Method 'POST' -Token $tok1 -Body @{ username = "x_$ts"; password = $testPass1; fullName = "X"; email = "x_$ts@a.com"; role = "ROLE_OPERATOR" }
    Assert-Check ($opCreate.status -eq 403) "Operator blocked from POST /users (403)"

    $mgrForce = Invoke-Api -Uri "$baseNginx/users/$testUserId/force-logout" -Method 'POST' -Token $mgrTok
    Assert-Check ($mgrForce.status -eq 403) "Manager blocked from Admin-only POST /users/{id}/force-logout (403)"

    # 3. IDOR checks on UserSessionController
    $idorRead = Invoke-Api -Uri "$baseNginx/users/1/sessions" -Method 'GET' -Token $tok1
    Assert-Check ($idorRead.status -eq 403) "Operator blocked from IDOR GET /users/1/sessions (403)"

    $idorDel = Invoke-Api -Uri "$baseNginx/users/1/sessions/fake-session-id" -Method 'DELETE' -Token $tok1
    Assert-Check ($idorDel.status -eq 403) "Operator blocked from IDOR DELETE /users/1/sessions/* (403)"

    $mySess1 = Invoke-Api -Uri "$baseNginx/users/me/sessions" -Method 'GET' -Token $tok1
    Assert-Check ($mySess1.ok -and $mySess1.body.data.Count -eq 1 -and $mySess1.body.data[0].ipAddress -eq $testIp) "Self sessions returned 1 active session with IP $testIp"

    # 4. Concurrent session FIFO limit (MAX = 2)
    $login2 = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = '203.0.113.78'; 'User-Agent' = 'Chrome/120 Device2' } -Body @{ username = $testUser; password = $testPass1 }
    Assert-Check ($login2.ok) "Test operator Device 2 logged in"
    $tok2 = $login2.body.data.accessToken

    $me1Before = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok1
    $me2Before = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok2
    Assert-Check ($me1Before.ok -and $me2Before.ok) "Both Device 1 and Device 2 tokens are active simultaneously"

    Start-Sleep -Milliseconds 150
    $login3 = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = '203.0.113.79'; 'User-Agent' = 'Chrome/120 Device3' } -Body @{ username = $testUser; password = $testPass1 }
    Assert-Check ($login3.ok) "Test operator Device 3 logged in (exceeds limit 2)"
    $tok3 = $login3.body.data.accessToken

    $me1After = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok1
    $stat1After = Invoke-Api -Uri "$baseNginx/auth/session-status" -Method 'GET' -Token $tok1
    Assert-Check ($me1After.status -eq 401 -and ($stat1After.status -eq 401 -or ($stat1After.ok -and $stat1After.body.data.active -eq $false))) "FIFO kicked oldest Device 1 -> /auth/me=401 & /auth/session-status rejected ($($stat1After.status))"

    $me2After = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok2
    $me3After = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok3
    Assert-Check ($me2After.ok -and $me3After.ok) "Device 2 and Device 3 remain active after FIFO kick of Device 1"

    # Revoke other sessions from Device 3
    $revOthers = Invoke-Api -Uri "$baseNginx/users/me/sessions/others" -Method 'DELETE' -Token $tok3
    Assert-Check ($revOthers.ok) "DELETE /users/me/sessions/others succeeded from Device 3"
    $me2Revoked = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok2
    $me3StillOk = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok3
    Assert-Check ($me2Revoked.status -eq 401 -and $me3StillOk.ok) "Device 2 kicked (401) while Device 3 remained active (200)"

    # Verify Admin GET /users reflects latest login IP (Device 3 IP 203.0.113.79)
    $usersAfter = (Invoke-Api -Uri "$baseNginx/users" -Method 'GET' -Token $admTok).body.data
    $foundU = $usersAfter | Where-Object { $_.id -eq $testUserId } | Select-Object -First 1
    Assert-Check ($foundU.lastLoginIp -eq '203.0.113.79' -and $null -ne $foundU.lastLoginAt) "GET /users shows latest session IP=203.0.113.79 and non-null lastLoginAt"

    # 5. Force Logout + Lock/Unlock + Root Admin Guard
    $forceOut = Invoke-Api -Uri "$baseNginx/users/$testUserId/force-logout" -Method 'POST' -Token $admTok
    Assert-Check ($forceOut.ok) "Admin Force Logout succeeded on user $testUser"
    $me3Forced = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok3
    Assert-Check ($me3Forced.status -eq 401) "Device 3 immediately rejected (401) after Admin Force Logout"

    $login4 = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp } -Body @{ username = $testUser; password = $testPass1 }
    $tok4 = $login4.body.data.accessToken
    $lockRes = Invoke-Api -Uri "$baseNginx/users/$testUserId/status" -Method 'PUT' -Token $admTok -Body @{ isActive = $false }
    Assert-Check ($lockRes.ok) "Admin locked test user $testUser"
    $me4Locked = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok4
    Assert-Check ($me4Locked.status -eq 401) "Locked user's existing JWT immediately rejected (401)"
    $loginWhileLocked = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp } -Body @{ username = $testUser; password = $testPass1 }
    Assert-Check ($loginWhileLocked.status -eq 403) "Locked user blocked from logging in (403)"

    $lockRoot = Invoke-Api -Uri "$baseNginx/users/1/status" -Method 'PUT' -Token $admTok -Body @{ isActive = $false }
    Assert-Check ($lockRoot.status -eq 400) "Root admin cannot be locked (400)"

    $unlockRes = Invoke-Api -Uri "$baseNginx/users/$testUserId/status" -Method 'PUT' -Token $admTok -Body @{ isActive = $true }
    Assert-Check ($unlockRes.ok) "Admin unlocked test user $testUser"

    # 6. Change Password & Session Revocation
    $tok5 = (Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp } -Body @{ username = $testUser; password = $testPass1 }).body.data.accessToken

    $badCur = Invoke-Api -Uri "$baseNginx/users/change-password" -Method 'PUT' -Token $tok5 -Body @{ username = $testUser; currentPassword = 'WrongOldPassword'; newPassword = $testPass2 }
    Assert-Check ($badCur.status -eq 400) "Change password rejects wrong current password (400)"

    $otherUserPwd = Invoke-Api -Uri "$baseNginx/users/change-password" -Method 'PUT' -Token $tok5 -Body @{ username = 'manager01'; currentPassword = $testPass1; newPassword = $testPass2 }
    Assert-Check ($otherUserPwd.status -eq 403) "Change password blocks changing another user's password (403)"

    $chgOk = Invoke-Api -Uri "$baseNginx/users/change-password" -Method 'PUT' -Token $tok5 -Body @{ username = $testUser; currentPassword = $testPass1; newPassword = $testPass2 }
    Assert-Check ($chgOk.ok) "Change password succeeded with valid credentials"
    $me5Revoked = Invoke-Api -Uri "$baseNginx/auth/me" -Method 'GET' -Token $tok5
    Assert-Check ($me5Revoked.status -eq 401) "Previous JWT revoked (401) after user changed password"

    $loginNewPass = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp } -Body @{ username = $testUser; password = $testPass2 }
    Assert-Check ($loginNewPass.ok) "Login succeeded with new password"

    # 7. Forgot Password Anti-Enumeration & Invalid OTP Checks
    $sendGhost = Invoke-Api -Uri "$baseNginx/auth/forgot-password/send-otp" -Method 'POST' -Body @{ identifier = "ghost_user_$ts" }
    Assert-Check ($sendGhost.ok -and $sendGhost.body.data.emailSent -eq $true) "Forgot password send-otp returns neutral 200 response for non-existent user (Anti-Enumeration)"

    $badVerify = Invoke-Api -Uri "$baseNginx/auth/forgot-password/verify-otp" -Method 'POST' -Body @{ identifier = $testUser; otpCode = '000000' }
    Assert-Check ($badVerify.status -eq 400) "Forgot password verify-otp rejects wrong OTP (400)"

    $badReset = Invoke-Api -Uri "$baseNginx/auth/forgot-password/reset" -Method 'POST' -Body @{ identifier = $testUser; otpCode = '000000'; newPassword = 'ResetPassword@789' }
    Assert-Check ($badReset.status -eq 400) "Forgot password reset rejects unverified/wrong OTP (400)"

    # 8. Brute-Force Lockout 5 Attempts (isolated X-Forwarded-For 203.0.113.77 & DFP-E2E)
    for ($attempt = 1; $attempt -le 4; $attempt++) {
        $f = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp; 'X-Device-Fingerprint' = $testDfp } -Body @{ username = $testUser; password = 'WrongPassword123' }
        Assert-Check ($f.status -eq 401) "Failed login attempt $attempt/5 returned 401"
    }
    $f5 = Invoke-Api -Uri "$baseBackend/auth/login" -Method 'POST' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp; 'X-Device-Fingerprint' = $testDfp } -Body @{ username = $testUser; password = 'WrongPassword123' }
    Assert-Check ($f5.status -eq 400) "5th failed login triggered Brute-Force Level 1 lockout (400)"

    $lockStatus = Invoke-Api -Uri "$baseBackend/auth/lockout-status?username=$testUser&deviceFingerprint=$testDfp" -Method 'GET' -ExtraHeaders @{ 'X-Forwarded-For' = $testIp }
    Assert-Check ($lockStatus.ok -and $lockStatus.body.data.blocked -eq $true -and $lockStatus.body.data.lockLevel -eq 1 -and $lockStatus.body.data.remainingSeconds -gt 0) "GET /auth/lockout-status confirms blocked=true, lockLevel=1 ($($lockStatus.body.data.remainingSeconds)s remaining)"

    # Verify Audit Logs recorded all actions for test user
    $userAudits = (Invoke-Api -Uri "$baseNginx/users/$testUserId/audit-logs" -Method 'GET' -Token $admTok).body.data
    $actions = $userAudits | ForEach-Object { $_.action }
    Assert-Check (($actions -contains 'USER_CREATE') -and ($actions -contains 'FORCE_LOGOUT') -and ($actions -contains 'USER_LOCK') -and ($actions -contains 'USER_UNLOCK') -and ($actions -contains 'USER_CHANGE_PASSWORD')) "Audit Log recorded complete trail: $($actions -join ', ')"

    Write-Host "ALL $passed MODULE 1 LIVE SECURITY & SESSION ASSERTIONS PASSED 100%!" -ForegroundColor Cyan
} finally {
    Write-Host "--- CLEANING UP SYNTHETIC TEST USER & REDIS BRUTE-FORCE KEYS ---"
    docker exec wms-mysql mysql -u root -ppassword123 -D wms_db -e "DELETE FROM wms_user_session WHERE user_id = $testUserId; DELETE FROM wms_user_warehouse_access WHERE user_id = $testUserId; DELETE FROM wms_user_role WHERE user_id = $testUserId; DELETE FROM wms_audit_log WHERE target_name = '$testUser'; DELETE FROM wms_user WHERE id = $testUserId;" | Out-Null
    docker exec wms-redis redis-cli DEL "wms:ratelimit:attempts:$testUser" "wms:ratelimit:lockout:$testUser" "wms:ratelimit:level:$testUser" "wms:ratelimit:attempts:ip:$testIp" "wms:ratelimit:lockout:ip:$testIp" "wms:ratelimit:level:ip:$testIp" "wms:ratelimit:attempts:dev:$testDfp" "wms:ratelimit:lockout:dev:$testDfp" "wms:ratelimit:level:dev:$testDfp" | Out-Null
    Write-Host "Cleanup complete."
}
