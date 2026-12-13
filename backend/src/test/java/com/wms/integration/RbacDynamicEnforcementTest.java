package com.wms.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wms.module.identity.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Kiểm thử tích hợp toàn diện logic phân quyền động RBAC:
 * Role Ceiling + Dynamic Permission Matrix + Active JWT Session Sync + Warehouse Scope + SoD + Blind Count.
 */
@SpringBootTest
@AutoConfigureMockMvc
class RbacDynamicEnforcementTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private static final List<String> DEFAULT_MANAGER_PERMS = List.of(
            "PO_VIEW", "PO_CREATE",
            "SO_VIEW", "SO_CREATE",
            "INVENTORY_VIEW", "INVENTORY_TRANSFER", "STOCK_LEDGER_VIEW",
            "AUDIT_VIEW", "AUDIT_CREATE", "AUDIT_APPROVE",
            "REPORT_VIEW", "USER_VIEW", "PRICE_VIEW"
    );

    private static final List<String> DEFAULT_OPERATOR_PERMS = List.of(
            "PO_VIEW", "PO_RECEIVE", "PO_PUTAWAY",
            "SO_VIEW", "SO_PICK", "SO_DISPATCH",
            "INVENTORY_VIEW", "INVENTORY_TRANSFER",
            "AUDIT_VIEW", "AUDIT_COUNT"
    );

    private String adminBearer() {
        return "Bearer " + jwtTokenProvider.generateToken("admin", "ROLE_ADMIN");
    }

    private String managerBearer() {
        return "Bearer " + jwtTokenProvider.generateToken("manager01", "ROLE_WAREHOUSE_MANAGER");
    }

    private String operatorBearer() {
        return "Bearer " + jwtTokenProvider.generateToken("operator01", "ROLE_OPERATOR");
    }

    @AfterEach
    void restoreDefaultMatrix() throws Exception {
        updateMatrix("ROLE_WAREHOUSE_MANAGER", DEFAULT_MANAGER_PERMS);
        updateMatrix("ROLE_OPERATOR", DEFAULT_OPERATOR_PERMS);
    }

    private void updateMatrix(String roleName, List<String> codes) throws Exception {
        mvc.perform(post("/users/rbac/matrix")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "roleName", roleName,
                                "permissionCodes", codes
                        ))))
                .andExpect(status().isOk());
    }

    private List<String> getMyPermissions(String bearer) throws Exception {
        MvcResult res = mvc.perform(get("/auth/me/permissions")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode data = mapper.readTree(res.getResponse().getContentAsByteArray()).path("data");
        return mapper.convertValue(data, mapper.getTypeFactory().constructCollectionType(List.class, String.class));
    }

    @Test
    void adminImmutableAndFixedPoliciesEnforced() throws Exception {
        // 1. Không thể chỉnh sửa hoặc tước quyền ADMIN qua ma trận
        mvc.perform(post("/users/rbac/matrix")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "roleName", "ROLE_ADMIN",
                                "permissionCodes", List.of("PO_VIEW")
                        ))))
                .andExpect(status().is4xxClientError());

        // 2. ADMIN luôn giữ đủ 20 quyền & Matrix trả đúng cấu hình mặc định chuẩn SoD (13 Manager, 10 Operator)
        List<String> adminPerms = getMyPermissions(adminBearer());
        assertEquals(20, adminPerms.size());

        MvcResult matrixRes = mvc.perform(get("/users/rbac/matrix")
                        .header("Authorization", adminBearer()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode matrixRows = mapper.readTree(matrixRes.getResponse().getContentAsByteArray()).path("data");
        assertEquals(20, matrixRows.size());
        int defMgrCount = 0;
        int defOpCount = 0;
        for (JsonNode row : matrixRows) {
            if (row.path("defaultManagerAllowed").asBoolean()) defMgrCount++;
            if (row.path("defaultOperatorAllowed").asBoolean()) defOpCount++;
        }
        assertEquals(13, defMgrCount);
        assertEquals(10, defOpCount);

        // 3. Không cho phép cấp quyền cố định ADMIN (USER_MANAGE, SECURITY_AUDIT) cho Manager
        mvc.perform(post("/users/rbac/matrix")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "roleName", "ROLE_WAREHOUSE_MANAGER",
                                "permissionCodes", List.of("PO_VIEW", "USER_MANAGE")
                        ))))
                .andExpect(status().is4xxClientError());

        // 4. Không cho phép cấp quyền cấm (AUDIT_APPROVE, PRICE_VIEW, PO_CREATE) cho Operator
        for (String forbidden : List.of("AUDIT_APPROVE", "PRICE_VIEW", "PO_CREATE", "USER_MANAGE")) {
            mvc.perform(post("/users/rbac/matrix")
                            .header("Authorization", adminBearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsBytes(Map.of(
                                    "roleName", "ROLE_OPERATOR",
                                    "permissionCodes", List.of("PO_VIEW", "AUDIT_VIEW", forbidden)
                            ))))
                    .andExpect(status().is4xxClientError());
        }

        // 5. Ràng buộc phụ thuộc quyền: bật PO_CREATE mà thiếu PO_VIEW phải bị từ chối
        mvc.perform(post("/users/rbac/matrix")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "roleName", "ROLE_WAREHOUSE_MANAGER",
                                "permissionCodes", List.of("PO_CREATE")
                        ))))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void activeManagerSessionReflectsPermissionRevocationAndRestoreImmediately() throws Exception {
        // Dùng CÙNG MỘT JWT Token đang hoạt động của manager01 xuyên suốt kịch bản (không đăng nhập lại)
        String activeManagerJwt = managerBearer();

        // Trước khi thu hồi: đủ 13 quyền quản lý theo V8, và tách mặc định 5 quyền thực địa cho Operator
        List<String> before = getMyPermissions(activeManagerJwt);
        assertTrue(before.containsAll(List.of("PO_CREATE", "SO_CREATE", "AUDIT_APPROVE", "REPORT_VIEW", "PRICE_VIEW")));
        assertFalse(before.contains("PO_RECEIVE"));
        assertFalse(before.contains("PO_PUTAWAY"));
        assertFalse(before.contains("SO_PICK"));
        assertFalse(before.contains("SO_DISPATCH"));
        assertFalse(before.contains("AUDIT_COUNT"));
        assertFalse(before.contains("USER_MANAGE"));
        assertFalse(before.contains("SECURITY_AUDIT"));

        // Mặc định Trưởng kho bị chặn thao tác hiện trường Putaway trực tiếp khi chưa được Admin bật thêm
        mvc.perform(post("/orders/inbound/putaway")
                        .header("Authorization", activeManagerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderId", 1,
                                "orderItemId", 1,
                                "productId", 1,
                                "locationId", 1,
                                "quantity", 1,
                                "expectedStockedQty", 0
                        ))))
                .andExpect(status().isForbidden());

        mvc.perform(get("/reports/jobs").header("Authorization", activeManagerJwt))
                .andExpect(status().isOk());

        // Quản trị viên quản lý tài khoản phải luôn bị chặn với Manager
        mvc.perform(post("/users")
                        .header("Authorization", activeManagerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "username", "rbac_probe_user",
                                "password", "123456",
                                "fullName", "RBAC Probe",
                                "email", "rbac_probe@smartwms.vn",
                                "role", "ROLE_OPERATOR"
                        ))))
                .andExpect(status().isForbidden());

        // Khi còn PRICE_VIEW -> purchasePrice được trả về (không bị mask null hàng loạt)
        MvcResult pricedRes = mvc.perform(get("/masterdata/products").header("Authorization", activeManagerJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pricedItems = mapper.readTree(pricedRes.getResponse().getContentAsByteArray()).path("data");
        boolean hasAnyVisiblePrice = false;
        for (JsonNode p : pricedItems) {
            if (!p.path("purchasePrice").isNull()) {
                hasAnyVisiblePrice = true;
                break;
            }
        }
        assertTrue(hasAnyVisiblePrice, "Trưởng kho có PRICE_VIEW phải xem được giá vốn sản phẩm");

        // Admin thu hồi PO_CREATE, REPORT_VIEW, PRICE_VIEW của Manager
        List<String> restricted = DEFAULT_MANAGER_PERMS.stream()
                .filter(c -> !List.of("PO_CREATE", "REPORT_VIEW", "PRICE_VIEW").contains(c))
                .toList();
        updateMatrix("ROLE_WAREHOUSE_MANAGER", restricted);

        // Ngay lập tức với CÙNG JWT cũ: API đồng bộ quyền, Report, Tạo PO và Giá vốn đều bị chặn!
        List<String> afterRevoke = getMyPermissions(activeManagerJwt);
        assertFalse(afterRevoke.contains("PO_CREATE"));
        assertFalse(afterRevoke.contains("REPORT_VIEW"));
        assertFalse(afterRevoke.contains("PRICE_VIEW"));

        mvc.perform(post("/orders/inbound")
                        .header("Authorization", activeManagerJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderCode", "PO-RBAC-BLOCK",
                                "warehouseId", 1,
                                "supplierId", 1,
                                "items", List.of(Map.of("productId", 1, "expectedQty", 10))
                        ))))
                .andExpect(status().isForbidden());

        mvc.perform(get("/reports/jobs").header("Authorization", activeManagerJwt))
                .andExpect(status().isForbidden());

        MvcResult maskedRes = mvc.perform(get("/masterdata/products").header("Authorization", activeManagerJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode maskedItems = mapper.readTree(maskedRes.getResponse().getContentAsByteArray()).path("data");
        for (JsonNode p : maskedItems) {
            assertTrue(p.path("purchasePrice").isNull(), "Khi thu hồi PRICE_VIEW, purchasePrice phải bị ẩn null");
            assertTrue(p.path("sellingPrice").isNull(), "Khi thu hồi PRICE_VIEW, sellingPrice phải bị ẩn null");
        }

        // Khôi phục lại quyền -> CÙNG JWT cũ hoạt động bình thường trở lại
        updateMatrix("ROLE_WAREHOUSE_MANAGER", DEFAULT_MANAGER_PERMS);
        assertTrue(getMyPermissions(activeManagerJwt).contains("REPORT_VIEW"));
        mvc.perform(get("/reports/jobs").header("Authorization", activeManagerJwt))
                .andExpect(status().isOk());
    }

    @Test
    void operatorDynamicToggleAndSodAndBlindCountAndWarehouseScopeEnforced() throws Exception {
        String activeOpJwt = operatorBearer();
        String activeMgrJwt = managerBearer();

        // 1. Operator mặc định có PDA permissions, KHÔNG bao giờ có quyền quản trị/giá/duyệt kiểm kê
        List<String> opPerms = getMyPermissions(activeOpJwt);
        assertTrue(opPerms.containsAll(List.of("PO_RECEIVE", "PO_PUTAWAY", "SO_PICK", "SO_DISPATCH", "INVENTORY_TRANSFER", "AUDIT_COUNT")));
        assertFalse(opPerms.contains("AUDIT_APPROVE"));
        assertFalse(opPerms.contains("PRICE_VIEW"));
        assertFalse(opPerms.contains("USER_MANAGE"));

        // Operator bị chặn tạo đơn, xuất báo cáo, chỉnh ma trận, duyệt kiểm kê
        mvc.perform(post("/orders/inbound")
                        .header("Authorization", activeOpJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderCode", "PO-OP-BLOCK",
                                "warehouseId", 1,
                                "supplierId", 1,
                                "items", List.of(Map.of("productId", 1, "expectedQty", 5))
                        ))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/inventory/audit/1/reconcile")
                        .header("Authorization", activeOpJwt))
                .andExpect(status().isForbidden());
        mvc.perform(get("/reports/jobs")
                        .header("Authorization", activeOpJwt))
                .andExpect(status().isForbidden());

        // Manager cũng không thể mở hoặc lưu Ma trận phân quyền
        mvc.perform(get("/users/rbac/matrix").header("Authorization", activeMgrJwt))
                .andExpect(status().isForbidden());
        mvc.perform(post("/users/rbac/matrix")
                        .header("Authorization", activeMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "roleName", "ROLE_OPERATOR",
                                "permissionCodes", List.of("PO_VIEW")
                        ))))
                .andExpect(status().isForbidden());

        // 2. Thu hồi PO_PUTAWAY & INVENTORY_TRANSFER khỏi Operator -> chặn ngay trên token đang chạy
        List<String> opRestricted = DEFAULT_OPERATOR_PERMS.stream()
                .filter(c -> !List.of("PO_PUTAWAY", "INVENTORY_TRANSFER").contains(c))
                .toList();
        updateMatrix("ROLE_OPERATOR", opRestricted);

        mvc.perform(post("/orders/inbound/putaway")
                        .header("Authorization", activeOpJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderId", 1,
                                "orderItemId", 1,
                                "productId", 1,
                                "locationId", 1,
                                "quantity", 5,
                                "expectedStockedQty", 0
                        ))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/inventory/transfers")
                        .header("Authorization", activeOpJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "productId", 1,
                                "fromLocationId", 1,
                                "toLocationId", 2,
                                "batchId", 1,
                                "quantity", 1
                        ))))
                .andExpect(status().isForbidden());

        // 3. Warehouse Scope: manager01 chỉ quản lý WH01 & WH04, gọi sang WH02 bị 403; operator01 chỉ WH01, gọi WH02 bị 403
        mvc.perform(post("/orders/inbound")
                        .header("Authorization", activeMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderCode", "PO-SCOPE-BLOCK",
                                "warehouseId", 2,
                                "supplierId", 1,
                                "items", List.of(Map.of("productId", 1, "expectedQty", 5))
                        ))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/inventory").param("warehouseId", "2")
                        .header("Authorization", activeOpJwt))
                .andExpect(status().isForbidden());

        // 4. Blind Count: Operator xem chi tiết đợt kiểm kê của WH01 không bị lộ systemQty
        MvcResult auditCreated = mvc.perform(post("/inventory/audit")
                        .header("Authorization", adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "title", "RBAC Blind Count Test",
                                "warehouseId", 1
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long auditId = mapper.readTree(auditCreated.getResponse().getContentAsByteArray()).path("data").path("id").asLong();

        MvcResult opAuditView = mvc.perform(get("/inventory/audit/" + auditId)
                        .header("Authorization", activeOpJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode opAuditItems = mapper.readTree(opAuditView.getResponse().getContentAsByteArray()).path("data").path("items");
        assertTrue(opAuditItems.size() > 0);
        assertTrue(opAuditItems.get(0).path("systemQty").isNull(), "Operator phải bị che systemQty trong chế độ Kiểm kê mù (Blind Count)");

        // 4. Operator gửi yêu cầu phân bổ cho đơn PENDING ở WH01 -> Manager & Admin nhận thông báo, Operator không bị tự gửi cho mình
        MvcResult pendingSoRes = mvc.perform(post("/orders/outbound")
                        .header("Authorization", activeMgrJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of(
                                "orderCode", "SO-REQ-NOTIF-1",
                                "warehouseId", 1,
                                "partnerId", 1,
                                "items", List.of(Map.of("productId", 1, "requestedQty", 1))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long pendingSoId = mapper.readTree(pendingSoRes.getResponse().getContentAsByteArray())
                .path("data").path("id").asLong();

        mvc.perform(post("/orders/outbound/" + pendingSoId + "/request-allocation")
                        .header("Authorization", activeOpJwt))
                .andExpect(status().isOk());

        MvcResult mgrNotifs = mvc.perform(get("/notifications/recent").header("Authorization", activeMgrJwt))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode mgrNotifRows = mapper.readTree(mgrNotifs.getResponse().getContentAsByteArray()).path("data");
        boolean mgrGotReq = false;
        for (JsonNode n : mgrNotifRows) {
            if ("OUTBOUND_ALLOCATION_REQUESTED".equals(n.path("type").asText())
                    && "SO-REQ-NOTIF-1".equals(n.path("referenceCode").asText())) {
                mgrGotReq = true;
                break;
            }
        }
        assertTrue(mgrGotReq, "Trưởng kho phụ trách WH01 phải nhận được thông báo yêu cầu phân bổ từ Thủ kho");

        MvcResult opNotifs = mvc.perform(get("/notifications/recent").header("Authorization", activeOpJwt))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode n : mapper.readTree(opNotifs.getResponse().getContentAsByteArray()).path("data")) {
            assertNotEquals("OUTBOUND_ALLOCATION_REQUESTED", n.path("type").asText(),
                    "Thủ kho không nhận thông báo yêu cầu phân bổ dành cho Quản lý");
        }

        // 5. Không có token phải bị từ chối
        mvc.perform(get("/auth/me/permissions")).andExpect(status().isUnauthorized());
    }
}

