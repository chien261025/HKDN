package com.wms.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class WarehouseStructureLifecycleTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    JdbcTemplate db;
    @Autowired
    ProductRepository products;

    private JsonNode sendAsAdmin(MockHttpServletRequestBuilder request, Object body) throws Exception {
        var req = request.with(user("admin").roles("ADMIN"))
                .contentType("application/json");
        if (body != null) {
            req = req.content(mapper.writeValueAsBytes(body));
        }
        var response = mvc.perform(req)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        return mapper.readTree(response.getContentAsByteArray()).path("data");
    }

    private void expectClientErrorAsAdmin(MockHttpServletRequestBuilder request, Object body) throws Exception {
        var req = request.with(user("admin").roles("ADMIN"))
                .contentType("application/json");
        if (body != null) {
            req = req.content(mapper.writeValueAsBytes(body));
        }
        mvc.perform(req).andExpect(status().is4xxClientError());
    }

    private JsonNode getStats(long warehouseId) throws Exception {
        var response = mvc.perform(
                        get("/masterdata/locations/warehouse-stats")
                                .param("warehouseId", String.valueOf(warehouseId))
                                .with(user("admin").roles("ADMIN"))
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse();
        JsonNode arr = mapper.readTree(response.getContentAsByteArray()).path("data");
        assertEquals(1, arr.size());
        return arr.get(0);
    }

    @Test
    void dynamicWarehouseStructureSetupAndFullOperationsLifecycle() throws Exception {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        String whCode = "W" + key.substring(0, 4); // VD: W8F3A1

        // 1. Tạo chi nhánh mới (DISTRIBUTION, CENTRAL_VN) -> tự có 1 ô ZONE_QUA, chưa sẵn sàng thương mại
        JsonNode createdWh = sendAsAdmin(post("/masterdata/warehouses"), Map.of(
                "code", whCode,
                "name", "Kho Quy Nhơn - " + whCode,
                "address", "KCN Phú Tài, Quy Nhơn, Bình Định",
                "contactPhone", "0905123456",
                "warehouseType", "DISTRIBUTION",
                "region", "CENTRAL_VN"
        ));
        long whId = createdWh.get("id").asLong();
        assertEquals("DISTRIBUTION", createdWh.get("warehouseType").asText());
        assertEquals("CENTRAL_VN", createdWh.get("region").asText());

        JsonNode initialStats = getStats(whId);
        assertEquals(1, initialStats.get("totalZones").asInt());
        assertEquals(1, initialStats.get("totalBins").asInt());
        assertEquals(1, initialStats.get("quarantineBins").asInt());
        assertEquals(0, initialStats.get("commercialTotalBins").asInt());
        assertEquals(0, initialStats.get("commercialActiveBins").asInt());
        assertFalse(initialStats.get("structureReady").asBoolean());

        // 2. Preview & tạo hàng loạt 3 phân khu thương mại: 48 (ZONE_A) + 12 (ZONE_B) + 8 (ZONE_C) = 68 ô + 1 QUA = 69
        Map<String, Object> previewZoneA = Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_A",
                "aisleCount", 2,
                "startAisleIndex", 1,
                "racksPerAisle", 3,
                "startRackIndex", 1,
                "shelvesPerRack", 4,
                "binsPerShelf", 2,
                "maxWeightKg", 200,
                "skipDuplicates", true
        );
        JsonNode previewA = sendAsAdmin(post("/masterdata/locations/batch/preview"), previewZoneA);
        assertEquals(6, previewA.get("totalRacks").asInt());
        assertEquals(48, previewA.get("totalRequested").asInt());
        assertEquals(48, previewA.get("newCount").asInt());
        assertEquals(0, previewA.get("duplicateCount").asInt());
        assertEquals(whCode + "-ZA-A01-R01-S01-B01", previewA.get("sampleBarcodes").get(0).asText());

        JsonNode batchA = sendAsAdmin(post("/masterdata/locations/batch"), previewZoneA);
        assertEquals(48, batchA.size());

        JsonNode batchB = sendAsAdmin(post("/masterdata/locations/batch"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_B",
                "aisleCount", 1,
                "startAisleIndex", 1,
                "racksPerAisle", 2,
                "startRackIndex", 1,
                "shelvesPerRack", 3,
                "binsPerShelf", 2,
                "maxWeightKg", 200,
                "skipDuplicates", true
        ));
        assertEquals(12, batchB.size());

        JsonNode batchC = sendAsAdmin(post("/masterdata/locations/batch"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_C",
                "aisleCount", 1,
                "startAisleIndex", 1,
                "racksPerAisle", 2,
                "startRackIndex", 1,
                "shelvesPerRack", 2,
                "binsPerShelf", 2,
                "maxWeightKg", 200,
                "skipDuplicates", true
        ));
        assertEquals(8, batchC.size());

        JsonNode configuredStats = getStats(whId);
        assertEquals(4, configuredStats.get("totalZones").asInt());
        assertEquals(69, configuredStats.get("totalBins").asInt());
        assertEquals(1, configuredStats.get("quarantineBins").asInt());
        assertEquals(68, configuredStats.get("commercialTotalBins").asInt());
        assertEquals(68, configuredStats.get("commercialActiveBins").asInt());
        assertEquals(0, configuredStats.get("occupiedCommercialBins").asInt());
        assertEquals(68, configuredStats.get("emptyCommercialBins").asInt());
        assertTrue(configuredStats.get("structureReady").asBoolean());

        // 3. Ràng buộc an toàn cấu trúc: chặn batch ZONE_QUA, quá > 500 ô, tải trọng <= 0, trùng tọa độ
        expectClientErrorAsAdmin(post("/masterdata/locations/batch/preview"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_QUA",
                "aisleCount", 1, "startAisleIndex", 1,
                "racksPerAisle", 1, "startRackIndex", 1,
                "shelvesPerRack", 1, "binsPerShelf", 1,
                "maxWeightKg", 200
        ));
        expectClientErrorAsAdmin(post("/masterdata/locations/batch/preview"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_A",
                "aisleCount", 10, "startAisleIndex", 1,
                "racksPerAisle", 10, "startRackIndex", 1,
                "shelvesPerRack", 3, "binsPerShelf", 2,
                "maxWeightKg", 200
        ));
        expectClientErrorAsAdmin(post("/masterdata/locations"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_A",
                "aisle", "A99", "rack", "R01", "shelf", "S01", "bin", "B01",
                "maxWeightKg", 0
        ));
        expectClientErrorAsAdmin(post("/masterdata/locations"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_A",
                "aisle", "A01", "rack", "R01", "shelf", "S01", "bin", "B01",
                "maxWeightKg", 200
        ));

        // 4. Mở rộng dãy A03 bằng batch (bỏ qua trùng A01, A02), rồi xóa ô chưa dùng
        JsonNode expanded = sendAsAdmin(post("/masterdata/locations/batch"), Map.of(
                "warehouseId", whId,
                "zoneCode", "ZONE_A",
                "aisleCount", 3, "startAisleIndex", 1,
                "racksPerAisle", 1, "startRackIndex", 1,
                "shelvesPerRack", 1, "binsPerShelf", 1,
                "maxWeightKg", 250,
                "skipDuplicates", true
        ));
        assertEquals(1, expanded.size());
        long extraBinId = expanded.get(0).get("id").asLong();
        assertEquals(whCode + "-ZA-A03-R01-S01-B01", expanded.get(0).get("binBarcode").asText());
        sendAsAdmin(delete("/masterdata/locations/" + extraBinId), null);

        // Chặn xóa và khóa ô cách ly ZONE_QUA
        long quaBinId = db.queryForObject(
                "select id from wms_location where warehouse_id=? and zone_code='ZONE_QUA' limit 1",
                Long.class, whId
        );
        expectClientErrorAsAdmin(delete("/masterdata/locations/" + quaBinId), null);
        expectClientErrorAsAdmin(patch("/masterdata/locations/" + quaBinId + "/status").param("isActive", "false"), null);

        // 5. Khóa rồi mở khóa 1 ô trống thương mại -> kiểm tra inactiveBins cập nhật
        long spareBinId = batchA.get(10).get("id").asLong();
        sendAsAdmin(patch("/masterdata/locations/" + spareBinId + "/status").param("isActive", "false"), null);
        assertEquals(1, getStats(whId).get("inactiveBins").asInt());
        assertEquals(67, getStats(whId).get("commercialActiveBins").asInt());
        sendAsAdmin(patch("/masterdata/locations/" + spareBinId + "/status").param("isActive", "true"), null);
        assertEquals(0, getStats(whId).get("inactiveBins").asInt());
        assertEquals(68, getStats(whId).get("commercialActiveBins").asInt());

        // 6. Vận hành khép kín trên kho mới: Inbound PO -> Receive -> Suggest Putaway -> Putaway 2 ô
        Product prodAmbient = products.save(Product.builder()
                .sku("SKU-AMB-" + key)
                .barcode("BC-AMB-" + key)
                .name("Hàng Khô WH05 " + key)
                .supplierId(1L)
                .categoryId(1L)
                .weightKg(new BigDecimal("1.00"))
                .storageCondition("AMBIENT")
                .isActive(true)
                .build());

        Product prodCold = products.save(Product.builder()
                .sku("SKU-CLD-" + key)
                .barcode("BC-CLD-" + key)
                .name("Hàng Lạnh WH05 " + key)
                .supplierId(1L)
                .categoryId(1L)
                .weightKg(new BigDecimal("1.00"))
                .storageCondition("COLD")
                .isActive(true)
                .build());

        JsonNode poA = sendAsAdmin(post("/orders/inbound"), Map.of(
                "orderCode", "PO-A-" + key,
                "warehouseId", whId,
                "supplierId", 1,
                "items", List.of(Map.of("productId", prodAmbient.getId(), "expectedQty", 100))
        ));
        long poAId = poA.get("id").asLong();
        long poALine = poA.at("/items/0/id").asLong();

        sendAsAdmin(put("/orders/inbound/" + poAId + "/receive"), Map.of(
                "items", List.of(Map.of(
                        "id", poALine,
                        "receivedQty", 100,
                        "rejectedQty", 0,
                        "batchNumber", "LOT-A-" + key,
                        "expiryDate", "2040-12-31"
                ))
        ));

        JsonNode suggestedBin = sendAsAdmin(post("/orders/inbound/suggest-location"), Map.of(
                "warehouseId", whId,
                "preferredZone", "ZONE_A",
                "totalWeightKg", 60
        ));
        assertEquals(whId, suggestedBin.get("warehouseId").asLong());
        assertEquals("ZONE_A", suggestedBin.get("zoneCode").asText());

        long bin1Id = suggestedBin.get("id").asLong();
        long bin2Id = -1L;
        for (JsonNode node : batchA) {
            if (node.get("id").asLong() != bin1Id) {
                bin2Id = node.get("id").asLong();
                break;
            }
        }
        assertTrue(bin2Id > 0);

        sendAsAdmin(post("/orders/inbound/putaway"), Map.of(
                "orderId", poAId,
                "orderItemId", poALine,
                "productId", prodAmbient.getId(),
                "locationId", bin1Id,
                "quantity", 60,
                "expectedStockedQty", 0
        ));
        sendAsAdmin(post("/orders/inbound/putaway"), Map.of(
                "orderId", poAId,
                "orderItemId", poALine,
                "productId", prodAmbient.getId(),
                "locationId", bin2Id,
                "quantity", 40,
                "expectedStockedQty", 60
        ));

        JsonNode afterAmbientStats = getStats(whId);
        assertEquals(2, afterAmbientStats.get("occupiedCommercialBins").asInt());
        assertEquals(66, afterAmbientStats.get("emptyCommercialBins").asInt());
        assertEquals(2.9, afterAmbientStats.get("utilizationRatePct").asDouble(), 0.15);
        assertEquals(100.0, afterAmbientStats.get("currentStoredWeightKg").asDouble(), 0.01);

        // 7. Hàng lạnh bị chặn cất vào ZONE_A, cất thành công vào ZONE_B
        JsonNode poB = sendAsAdmin(post("/orders/inbound"), Map.of(
                "orderCode", "PO-B-" + key,
                "warehouseId", whId,
                "supplierId", 1,
                "items", List.of(Map.of("productId", prodCold.getId(), "expectedQty", 10))
        ));
        long poBId = poB.get("id").asLong();
        long poBLine = poB.at("/items/0/id").asLong();
        sendAsAdmin(put("/orders/inbound/" + poBId + "/receive"), Map.of(
                "items", List.of(Map.of(
                        "id", poBLine,
                        "receivedQty", 10,
                        "rejectedQty", 0,
                        "batchNumber", "LOT-B-" + key,
                        "expiryDate", "2040-12-31"
                ))
        ));
        expectClientErrorAsAdmin(post("/orders/inbound/putaway"), Map.of(
                "orderId", poBId,
                "orderItemId", poBLine,
                "productId", prodCold.getId(),
                "locationId", bin1Id,
                "quantity", 10,
                "expectedStockedQty", 0
        ));
        long coldBin1Id = batchB.get(0).get("id").asLong();
        long coldBin2Id = batchB.get(1).get("id").asLong();
        sendAsAdmin(post("/orders/inbound/putaway"), Map.of(
                "orderId", poBId,
                "orderItemId", poBLine,
                "productId", prodCold.getId(),
                "locationId", coldBin1Id,
                "quantity", 10,
                "expectedStockedQty", 0
        ));
        assertEquals(3, getStats(whId).get("occupiedCommercialBins").asInt());

        // 8. Chặn hạ tải trọng dưới hàng đang chứa; cho nâng tải trọng; chặn xóa ô có hàng/lịch sử
        expectClientErrorAsAdmin(put("/masterdata/locations/" + bin1Id), Map.of("maxWeightKg", 50));
        sendAsAdmin(put("/masterdata/locations/" + bin1Id), Map.of("maxWeightKg", 300));
        expectClientErrorAsAdmin(delete("/masterdata/locations/" + bin1Id), null);

        // 9. Điều chuyển nội bộ hàng lạnh từ coldBin1 -> coldBin2 & Kiểm kê (Audit) trên WH05
        long batchBId = db.queryForObject(
                "select batch_id from wms_inventory where product_id=? and location_id=?",
                Long.class, prodCold.getId(), coldBin1Id
        );
        sendAsAdmin(post("/inventory/transfers"), Map.of(
                "productId", prodCold.getId(),
                "fromLocationId", coldBin1Id,
                "toLocationId", coldBin2Id,
                "batchId", batchBId,
                "quantity", 10,
                "notes", "Dồn lô lạnh " + key
        ));
        JsonNode audit = sendAsAdmin(post("/inventory/audit"), Map.of(
                "warehouseId", whId,
                "auditCode", "AUD-" + key
        ));
        assertTrue(audit.get("items").size() > 0);

        // 10. Xuất kho hết hàng (FEFO -> Pick -> Dispatch) -> tỷ lệ sử dụng ô trở về 0% & ô có lịch sử vẫn không thể xóa cứng
        JsonNode so = sendAsAdmin(post("/orders/outbound"), Map.of(
                "orderCode", "SO-" + key,
                "warehouseId", whId,
                "partnerId", 1,
                "items", List.of(
                        Map.of("productId", prodAmbient.getId(), "requestedQty", 100),
                        Map.of("productId", prodCold.getId(), "requestedQty", 10)
                )
        ));
        long soId = so.get("id").asLong();
        sendAsAdmin(put("/orders/outbound/" + soId + "/allocate-fefo"), Map.of());
        sendAsAdmin(put("/orders/outbound/" + soId + "/confirm-picking"), Map.of());
        sendAsAdmin(put("/orders/outbound/" + soId + "/dispatch"), Map.of());

        JsonNode finalStats = getStats(whId);
        assertEquals(0, finalStats.get("occupiedCommercialBins").asInt());
        assertEquals(68, finalStats.get("emptyCommercialBins").asInt());
        assertEquals(0.0, finalStats.get("utilizationRatePct").asDouble(), 0.01);
        assertEquals(0.0, finalStats.get("currentStoredWeightKg").asDouble(), 0.01);

        // Không được xóa ô kệ đã từng phát sinh lịch sử dù hiện tại tồn về 0
        expectClientErrorAsAdmin(delete("/masterdata/locations/" + bin1Id), null);
    }

    @Test
    void rbacAndWarehouseScopeEnforcedOnLocationStructureEndpoints() throws Exception {
        String key = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        String whCode = "R" + key.substring(0, 4);

        JsonNode unassignedWh = sendAsAdmin(post("/masterdata/warehouses"), Map.of(
                "code", whCode,
                "name", "Kho Scope Test " + whCode,
                "address", "Đà Nẵng",
                "warehouseType", "HUB",
                "region", "CENTRAL_VN"
        ));
        long unassignedWhId = unassignedWh.get("id").asLong();

        // Operator bị chặn hoàn toàn mọi thao tác cấu trúc
        mvc.perform(post("/masterdata/locations")
                        .with(user("operator01").roles("OPERATOR"))
                        .contentType("application/json")
                        .content(mapper.writeValueAsBytes(Map.of(
                                "warehouseId", 1, "zoneCode", "ZONE_A",
                                "aisle", "A98", "rack", "R01", "shelf", "S01", "bin", "B01",
                                "maxWeightKg", 200
                        ))))
                .andExpect(status().isForbidden());

        mvc.perform(post("/masterdata/locations/batch/preview")
                        .with(user("operator01").roles("OPERATOR"))
                        .contentType("application/json")
                        .content(mapper.writeValueAsBytes(Map.of(
                                "warehouseId", 1, "zoneCode", "ZONE_A",
                                "aisleCount", 1, "startAisleIndex", 1,
                                "racksPerAisle", 1, "startRackIndex", 1,
                                "shelvesPerRack", 1, "binsPerShelf", 1,
                                "maxWeightKg", 200
                        ))))
                .andExpect(status().isForbidden());

        mvc.perform(delete("/masterdata/locations/1")
                        .with(user("operator01").roles("OPERATOR")))
                .andExpect(status().isForbidden());

        // Warehouse Manager: hợp lệ với kho được phân quyền, bị chặn (403) ở kho chưa phân quyền
        Long assignedWhId = db.queryForObject(
                "select uw.warehouse_id from wms_user_warehouse_access uw " +
                        "join wms_user u on uw.user_id = u.id " +
                        "where u.username = 'manager01' order by uw.warehouse_id limit 1",
                Long.class
        );
        assertNotNull(assignedWhId);

        mvc.perform(post("/masterdata/locations/batch/preview")
                        .with(user("manager01").roles("WAREHOUSE_MANAGER"))
                        .contentType("application/json")
                        .content(mapper.writeValueAsBytes(Map.of(
                                "warehouseId", assignedWhId, "zoneCode", "ZONE_A",
                                "aisleCount", 1, "startAisleIndex", 9,
                                "racksPerAisle", 1, "startRackIndex", 1,
                                "shelvesPerRack", 1, "binsPerShelf", 1,
                                "maxWeightKg", 200
                        ))))
                .andExpect(status().isOk());

        mvc.perform(post("/masterdata/locations/batch/preview")
                        .with(user("manager01").roles("WAREHOUSE_MANAGER"))
                        .contentType("application/json")
                        .content(mapper.writeValueAsBytes(Map.of(
                                "warehouseId", unassignedWhId, "zoneCode", "ZONE_A",
                                "aisleCount", 1, "startAisleIndex", 1,
                                "racksPerAisle", 1, "startRackIndex", 1,
                                "shelvesPerRack", 1, "binsPerShelf", 1,
                                "maxWeightKg", 200
                        ))))
                .andExpect(status().isForbidden());
    }
}
