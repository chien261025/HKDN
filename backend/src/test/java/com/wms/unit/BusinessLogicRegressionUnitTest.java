package com.wms.unit;

import com.wms.common.exception.BusinessException;
import com.wms.common.util.StorageConditionUtil;
import com.wms.module.identity.repository.UserRepository;
import com.wms.module.identity.service.WarehouseAccessService;
import com.wms.module.inventory.entity.Inventory;
import com.wms.module.inventory.entity.InventoryAudit;
import com.wms.module.inventory.entity.InventoryAuditItem;
import com.wms.module.inventory.entity.ProductBatch;
import com.wms.module.inventory.repository.*;
import com.wms.module.inventory.service.InventoryLockService;
import com.wms.module.inventory.service.WarehouseStockService;
import com.wms.module.inventory.service.impl.InventoryAuditServiceImpl;
import com.wms.module.masterdata.entity.Location;
import com.wms.module.masterdata.entity.Product;
import com.wms.module.masterdata.entity.Warehouse;
import com.wms.module.masterdata.repository.*;
import com.wms.module.notification.service.NotificationService;
import com.wms.module.order.dto.request.CreateOutboundOrderRequest;
import com.wms.module.order.entity.OutboundOrder;
import com.wms.module.order.repository.OutboundOrderRepository;
import com.wms.module.order.repository.PickAllocationRepository;
import com.wms.module.order.service.OutboundService;
import com.wms.module.reporting.dto.message.ReportTaskMessage;
import com.wms.module.reporting.entity.ReportJob;
import com.wms.module.reporting.mq.ReportTaskConsumer;
import com.wms.module.reporting.repository.ReportJobRepository;
import com.wms.module.reporting.service.ExcelStreamingWorker;
import com.wms.module.smartquery.text2sql.SqlAstSanitizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusinessLogicRegressionUnitTest {

    @Mock InventoryAuditRepository auditRepo;
    @Mock InventoryRepository inventoryRepo;
    @Mock StockAdjustmentRepository adjRepo;
    @Mock StockLedgerRepository ledgerRepo;
    @Mock NotificationService notifService;
    @Mock ProductRepository productRepo;
    @Mock LocationRepository locationRepo;
    @Mock ProductBatchRepository batchRepo;
    @Mock CategoryRepository categoryRepo;
    @Mock UserRepository userRepo;
    @Mock WarehouseRepository warehouseRepo;
    @Mock WarehouseAccessService warehouseAccessService;

    @Test
    @DisplayName("StorageConditionUtil maps COLD->ZONE_B, SECURE->ZONE_C, QUARANTINE->ZONE_QUA")
    void storageConditionMappingMatchesSeedZones() {
        assertEquals("ZONE_A", StorageConditionUtil.resolvePreferredZone("AMBIENT"));
        assertEquals("ZONE_B", StorageConditionUtil.resolvePreferredZone("COOL"));
        assertEquals("ZONE_B", StorageConditionUtil.resolvePreferredZone("COLD"));
        assertEquals("ZONE_C", StorageConditionUtil.resolvePreferredZone("SECURE"));
        assertEquals("ZONE_QUA", StorageConditionUtil.resolvePreferredZone("QUARANTINE"));
        assertEquals("ZONE_QUA", StorageConditionUtil.resolvePreferredZone("EXPIRED"));
        assertThrows(BusinessException.class, () ->
                StorageConditionUtil.validateBinCompatibility("Vaccine", "VAC01", "COLD", "ZONE_A", "WH01-ZA-01"));
        assertThrows(BusinessException.class, () ->
                StorageConditionUtil.validateBinCompatibility("Phone", "S24", "SECURE", "ZONE_B", "WH01-ZB-01"));
        assertThrows(BusinessException.class, () ->
                StorageConditionUtil.validateBinCompatibility("Milk", "MILK01", "AMBIENT", "ZONE_QUA", "WH01-ZQ-01"));
    }

    @Test
    @DisplayName("Blind Count masks systemQty, differenceQty, balanceAfter, and discrepanciesCount for ROLE_OPERATOR")
    void blindCountHidesSystemQtyFromOperatorBeforeApproval() {
        InventoryAuditServiceImpl service = new InventoryAuditServiceImpl(
                auditRepo, inventoryRepo, adjRepo, ledgerRepo, notifService,
                productRepo, locationRepo, batchRepo, categoryRepo, userRepo, warehouseRepo);
        ReflectionTestUtils.setField(service, "warehouseAccessService", warehouseAccessService);

        InventoryAuditItem item = InventoryAuditItem.builder()
                .id(10L).locationId(1L).productId(2L).batchId(3L)
                .systemQty(80).countedQty(75).status("DISCREPANCY").build();
        InventoryAudit audit = InventoryAudit.builder()
                .id(5L).auditCode("AUD-BLIND-01").warehouseId(1L)
                .isBlindCount(true).status("IN_PROGRESS").items(List.of(item)).build();

        when(auditRepo.findById(5L)).thenReturn(Optional.of(audit));
        when(warehouseAccessService.isOperatorOnly()).thenReturn(true);
        when(productRepo.findAll()).thenReturn(List.of(Product.builder().id(2L).sku("SKU2").name("Prod2").unit("Hop").build()));
        when(locationRepo.findAll()).thenReturn(List.of(Location.builder().id(1L).warehouseId(1L).binBarcode("WH01-ZA-01").zoneCode("ZONE_A").build()));
        when(warehouseRepo.findAll()).thenReturn(List.of(Warehouse.builder().id(1L).name("WH01").build()));

        var res = service.getAuditById(5L);
        assertEquals(0, res.getDiscrepanciesCount());
        assertEquals(1, res.getItems().size());
        var itemDto = res.getItems().get(0);
        assertNull(itemDto.getSystemQty());
        assertNull(itemDto.getDifferenceQty());
        assertEquals(0, itemDto.getAdjustmentQty());
        assertEquals(75, itemDto.getBalanceAfter());
        assertEquals("COUNTED", itemDto.getStatus());
    }

    @Test
    @DisplayName("SqlAstSanitizer enforces view allowlist, LIMIT<=100, and warehouse_code isolation")
    void sqlSanitizerBlocksSensitiveTablesAndScopesWarehouse() {
        SqlAstSanitizer sanitizer = new SqlAstSanitizer();
        assertThrows(BusinessException.class, () ->
                sanitizer.sanitizeAndValidateTables("SELECT * FROM wms_user", SqlAstSanitizer.defaultAllowedViews()));
        assertThrows(BusinessException.class, () ->
                sanitizer.sanitizeAndValidateTables("SELECT sku FROM v_stock_summary UNION SELECT username FROM wms_user",
                        SqlAstSanitizer.defaultAllowedViews()));

        String safe = sanitizer.sanitizeAndValidateTables(
                "SELECT sku, available_qty FROM v_stock_summary LIMIT 999",
                SqlAstSanitizer.defaultAllowedViews());
        String scoped = sanitizer.enforceWarehouseScope(safe, "WH01");
        assertTrue(scoped.contains("warehouse_code = 'WH01'"));
        assertTrue(scoped.contains("LIMIT 100"));

        String orSql = sanitizer.sanitizeAndValidateTables(
                "SELECT sku FROM v_stock_summary WHERE sku = 'A' OR sku = 'B'",
                SqlAstSanitizer.defaultAllowedViews());
        String scopedOr = sanitizer.enforceWarehouseScope(orSql, "WH02");
        assertTrue(scopedOr.contains("(sku = 'A' OR sku = 'B') AND warehouse_code = 'WH02'"),
                "OR expression must be parenthesized before appending warehouse_code scope: " + scopedOr);
    }

    @Test
    @DisplayName("WarehouseStockService excludes ZONE_QUA from availableQty while exposing rtvEligibleQty")
    void warehouseStockExcludesZoneQuaFromCommercialAvailable() {
        var ws = new com.wms.module.inventory.service.WarehouseStockService(productRepo, inventoryRepo, locationRepo, batchRepo);
        Product prod = Product.builder().id(10L).sku("SKU-10").name("Sua tuoi").unit("Hop").build();
        Location quaLoc = Location.builder().id(99L).warehouseId(1L).zoneCode("ZONE_QUA").binBarcode("WH01-ZQ-01").isActive(true).build();
        ProductBatch activeBatch = ProductBatch.builder().id(50L).productId(10L).batchNumber("LOT-50").status("ACTIVE").expiryDate(java.time.LocalDate.now().plusDays(30)).build();
        Inventory quaStock = Inventory.builder().id(1L).productId(10L).locationId(99L).batchId(50L).onHandQty(15).reservedQty(0).build();

        when(productRepo.findAll()).thenReturn(List.of(prod));
        when(locationRepo.findAll()).thenReturn(List.of(quaLoc));
        when(batchRepo.findActiveBatchesOrderByExpiryAsc(eq(10L), any())).thenReturn(List.of(activeBatch));
        when(inventoryRepo.findAll()).thenReturn(List.of(quaStock));

        var rows = ws.getClosingBalances(1L, true);
        assertEquals(1, rows.size());
        assertEquals(15, rows.get(0).getOnHandQty());
        assertEquals(0, rows.get(0).getAvailableQty());
        assertEquals(15, rows.get(0).getUnavailableQty());
        assertEquals(15, rows.get(0).getRtvEligibleQty());
    }

    @Test
    @DisplayName("Blind Count discrepancy broadcast hides diff and Reconcile blocks recounter self-approval")
    void blindCountBroadcastHidesDiffAndReconcileEnforcesRecounterSoD() {
        InventoryAuditServiceImpl service = new InventoryAuditServiceImpl(
                auditRepo, inventoryRepo, adjRepo, ledgerRepo, notifService,
                productRepo, locationRepo, batchRepo, categoryRepo, userRepo, warehouseRepo);
        ReflectionTestUtils.setField(service, "warehouseAccessService", warehouseAccessService);

        InventoryAuditItem item = InventoryAuditItem.builder()
                .id(10L).locationId(1L).productId(2L).batchId(3L)
                .systemQty(80).status("PENDING").build();
        InventoryAudit audit = InventoryAudit.builder()
                .id(5L).auditCode("AUD-BLIND-02").warehouseId(1L)
                .isBlindCount(true).isIndependentVerificationRequired(true)
                .assignedOperatorId(99L).createdBy(88L)
                .status("IN_PROGRESS").items(List.of(item)).build();

        Location loc1 = Location.builder().id(1L).warehouseId(1L).binBarcode("WH01-ZA-01").zoneCode("ZONE_A").build();
        when(auditRepo.findForUpdate(5L)).thenReturn(Optional.of(audit));
        when(locationRepo.findById(1L)).thenReturn(Optional.of(loc1));
        when(locationRepo.findAll()).thenReturn(List.of(loc1));
        when(productRepo.findAll()).thenReturn(List.of(Product.builder().id(2L).sku("SKU2").name("Prod2").unit("Hop").build()));
        when(warehouseRepo.findAll()).thenReturn(List.of(Warehouse.builder().id(1L).name("WH01").build()));
        when(auditRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service.recordCount(5L, 10L, null, null, 72, "Lech 8");
        var captor = org.mockito.ArgumentCaptor.forClass(com.wms.module.notification.dto.NotificationMessage.class);
        verify(notifService, org.mockito.Mockito.atLeastOnce()).broadcast(captor.capture());
        var discNotif = captor.getAllValues().stream()
                .filter(n -> "AUDIT_DISCREPANCY".equals(n.getType()))
                .findFirst()
                .orElseThrow();
        assertTrue(Boolean.TRUE.equals(discNotif.getBlindProtected()));
        assertFalse(discNotif.getMessage().contains("-8"));

        item.setRecountedBy(1L);
        BusinessException sodEx = assertThrows(BusinessException.class, () -> service.reconcileAudit(5L));
        assertTrue(sodEx.getMessage().contains("Separation of Duties"));
    }

    @Test
    @DisplayName("OutboundService parses and formats requiredDate cleanly and rejects invalid format")
    void outboundRequiredDateParseAndResponseFormat() {
        OutboundOrderRepository orderRepo = org.mockito.Mockito.mock(OutboundOrderRepository.class);
        PickAllocationRepository pickRepo = org.mockito.Mockito.mock(PickAllocationRepository.class);
        InventoryLockService lockService = org.mockito.Mockito.mock(InventoryLockService.class);
        com.wms.module.masterdata.repository.SupplierRepository supRepo = org.mockito.Mockito.mock(com.wms.module.masterdata.repository.SupplierRepository.class);
        com.wms.module.inventory.service.WarehouseStockService stockService = org.mockito.Mockito.mock(com.wms.module.inventory.service.WarehouseStockService.class);

        OutboundService service = new OutboundService(
                productRepo, batchRepo, inventoryRepo, locationRepo, categoryRepo,
                lockService, orderRepo, pickRepo, ledgerRepo, notifService,
                userRepo, supRepo, stockService);

        Product p = Product.builder().id(10L).sku("SKU10").name("Prod10").unit("Hop").isActive(true)
                .sellingPrice(java.math.BigDecimal.valueOf(100000)).build();
        com.wms.module.masterdata.entity.Supplier cust = com.wms.module.masterdata.entity.Supplier.builder()
                .id(5L).code("CUST-01").name("WinMart").isActive(true).build();
        when(supRepo.findAll()).thenReturn(List.of(cust));
        when(stockService.getClosingBalances(false)).thenReturn(List.of(
                com.wms.module.order.dto.response.OutboundStockResponse.builder()
                        .productId(10L).warehouseId(1L).availableQty(10).build()));
        when(productRepo.findById(10L)).thenReturn(Optional.of(p));
        when(productRepo.findAll()).thenReturn(List.of(p));
        when(orderRepo.save(any())).thenAnswer(inv -> {
            OutboundOrder o = inv.getArgument(0);
            o.setId(99L);
            return o;
        });

        CreateOutboundOrderRequest req = CreateOutboundOrderRequest.builder()
                .warehouseId(1L).partnerId(5L).requiredDate("2026-12-15 14:30")
                .items(List.of(CreateOutboundOrderRequest.ItemRequest.builder().productId(10L).requestedQty(2).build()))
                .build();
        var res = service.createOutboundOrder(req);
        assertEquals("2026-12-15 14:30", res.getRequiredDate());

        CreateOutboundOrderRequest badReq = CreateOutboundOrderRequest.builder()
                .warehouseId(1L).partnerId(5L).requiredDate("not-a-date")
                .items(List.of(CreateOutboundOrderRequest.ItemRequest.builder().productId(10L).requestedQty(2).build()))
                .build();
        assertThrows(BusinessException.class, () -> service.createOutboundOrder(badReq));
    }

    @Test
    @DisplayName("ReportTaskConsumer normalizes report type and updates queued ReportJob to COMPLETED")
    void reportTaskConsumerTransitionsJobToCompleted() throws Exception {
        assertEquals("RPT-LEDGER", ExcelStreamingWorker.normalizeReportName("TRANSACTIONS"));
        assertEquals("RPT-EXPIRY", ExcelStreamingWorker.normalizeReportName("RPT-EXPIRY"));
        assertEquals("RPT-INBOUND", ExcelStreamingWorker.normalizeReportName("inbound"));

        ExcelStreamingWorker worker = org.mockito.Mockito.mock(ExcelStreamingWorker.class);
        ReportJobRepository jobRepo = org.mockito.Mockito.mock(ReportJobRepository.class);
        ReportTaskConsumer consumer = new ReportTaskConsumer(worker, jobRepo);

        java.util.UUID jobId = java.util.UUID.randomUUID();
        ReportJob queued = new ReportJob();
        queued.setId(jobId.toString());
        queued.setReportName("RPT-LEDGER");
        queued.setStatus("QUEUED");
        when(jobRepo.findById(jobId.toString())).thenReturn(Optional.of(queued));

        java.io.File tempFile = java.io.File.createTempFile("test-rpt-", ".xlsx");
        when(worker.generateByReportType(eq(jobId), eq("RPT-LEDGER"), eq(java.time.YearMonth.of(2026, 12)), any(), eq(true)))
                .thenReturn(tempFile);

        ReportTaskMessage msg = ReportTaskMessage.builder()
                .jobId(jobId).reportType("TRANSACTIONS").month("2026-12")
                .allowedWarehouseIds(java.util.Set.of(1L)).build();
        consumer.consumeReportTask(msg);

        assertEquals("COMPLETED", queued.getStatus());
        assertNotNull(queued.getCompletedAt());
        assertFalse(tempFile.exists());
    }

    @Test
    @DisplayName("UserMapper populates lastLoginAt and lastLoginIp from latest UserSession")
    void userMapperIncludesLastLoginIpAndTimeFromSession() {
        var mapper = new com.wms.module.identity.mapper.UserMapper();
        var user = com.wms.module.identity.entity.User.builder()
                .id(1L).username("admin").fullName("Admin").email("admin@smartwms.vn").isActive(true).build();
        var activeAt = java.time.Instant.parse("2026-12-02T12:03:09Z");
        var session = com.wms.module.identity.entity.UserSession.builder()
                .id("sess-1").user(user).ipAddress("171.243.49.196").lastActiveAt(activeAt).build();

        var withSession = mapper.toResponse(user, List.of(), session);
        assertEquals("171.243.49.196", withSession.getLastLoginIp());
        assertEquals(activeAt, withSession.getLastLoginAt());

        var noSession = mapper.toResponse(user, List.of(), null);
        assertNull(noSession.getLastLoginIp());
        assertNull(noSession.getLastLoginAt());
    }

    @Test
    @DisplayName("InventoryLockService blocks QUARANTINE/EXPIRED batches for normal SO but allows them for RTV")
    void inventoryLockServiceSupportsRtvQuarantinedBatchesOnly() {
        var lockSvc = new InventoryLockService(inventoryRepo, batchRepo);
        var loc = Location.builder().id(1L).binBarcode("WH01-ZQ-01").isActive(true).build();
        var quarBatch = ProductBatch.builder().id(88L).batchNumber("LOT-Q-88").status("QUARANTINE")
                .expiryDate(java.time.LocalDate.now().minusDays(2)).build();
        var inv = Inventory.builder().id(1L).productId(10L).locationId(1L).batchId(88L)
                .onHandQty(5).reservedQty(0).build();

        ReflectionTestUtils.setField(lockSvc, "locationRepository", locationRepo);
        when(locationRepo.findById(1L)).thenReturn(Optional.of(loc));
        when(batchRepo.findById(88L)).thenReturn(Optional.of(quarBatch));
        when(inventoryRepo.findByProductLocationAndBatchForUpdate(10L, 1L, 88L)).thenReturn(Optional.of(inv));

        assertThrows(BusinessException.class, () -> lockSvc.reserveStock(10L, 1L, 88L, 3));
        lockSvc.reserveStock(10L, 1L, 88L, 3, true);
        assertEquals(3, inv.getReservedQty());
    }

    @Test
    @DisplayName("Round-1 countedBy enforces SoD even when assignedOperatorId differs and scope avoids SKU substring match")
    void auditRoundOneCountedByEnforcesSoDAndExactScope() {
        InventoryAuditServiceImpl service = new InventoryAuditServiceImpl(
                auditRepo, inventoryRepo, adjRepo, ledgerRepo, notifService,
                productRepo, locationRepo, batchRepo, categoryRepo, userRepo, warehouseRepo);
        ReflectionTestUtils.setField(service, "warehouseAccessService", warehouseAccessService);

        Location loc1 = Location.builder().id(1L).warehouseId(1L).binBarcode("WH01-ZA-01").zoneCode("ZONE_A").build();
        Product p1 = Product.builder().id(1L).sku("SKU-1").name("Item 1").unit("Hop").build();
        Product p10 = Product.builder().id(10L).sku("SKU-10").name("Item 10").unit("Hop").build();
        Inventory inv1 = Inventory.builder().id(101L).productId(1L).locationId(1L).batchId(1L).onHandQty(5).build();
        Inventory inv10 = Inventory.builder().id(102L).productId(10L).locationId(1L).batchId(2L).onHandQty(7).build();

        when(warehouseRepo.findById(1L)).thenReturn(Optional.of(Warehouse.builder().id(1L).name("WH01").build()));
        when(locationRepo.findAll()).thenReturn(List.of(loc1));
        when(inventoryRepo.findAuditStock(1L)).thenReturn(List.of(inv1, inv10));
        when(productRepo.findAll()).thenReturn(List.of(p1, p10));

        var preview = service.previewScope(com.wms.module.inventory.dto.request.AuditScopePreviewRequest.builder()
                .warehouseId(1L).scopeType("SKU").scopeValue("SKU-10").build());
        assertEquals(1, preview.getTotalLines(), "SKU-10 must NOT match SKU-1");
        assertEquals("SKU-10", preview.getSampleItems().get(0).getSku());

        InventoryAuditItem item = InventoryAuditItem.builder()
                .id(10L).locationId(1L).productId(10L).batchId(2L)
                .systemQty(7).countedQty(7).countedBy(1L).status("MATCHED").build();
        InventoryAudit audit = InventoryAudit.builder()
                .id(9L).auditCode("AUD-SOD-R1").warehouseId(1L)
                .isIndependentVerificationRequired(true).assignedOperatorId(99L).createdBy(88L)
                .status("COMPLETED").items(List.of(item)).build();
        when(auditRepo.findForUpdate(9L)).thenReturn(Optional.of(audit));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.reconcileAudit(9L));
        assertTrue(ex.getMessage().contains("Separation of Duties"));
    }

    @Test
    @DisplayName("quarantineBatch blocks batches with active reservedQty and persists reason when clear")
    void quarantineBatchBlocksReservedStockAndPersistsReason() {
        var qs = new com.wms.module.inventory.service.impl.InventoryQueryServiceImpl(
                inventoryRepo, ledgerRepo, productRepo, locationRepo, batchRepo,
                categoryRepo, warehouseRepo, userRepo,
                new com.wms.module.inventory.service.WarehouseStockService(productRepo, inventoryRepo, locationRepo, batchRepo));

        ProductBatch batch = ProductBatch.builder().id(55L).productId(1L).batchNumber("LOT-55").status("ACTIVE").build();
        Inventory reservedInv = Inventory.builder().id(1L).productId(1L).locationId(1L).batchId(55L).onHandQty(10).reservedQty(4).build();

        when(batchRepo.findByIdForUpdate(55L)).thenReturn(Optional.of(batch));
        when(inventoryRepo.findAll()).thenReturn(List.of(reservedInv));
        when(inventoryRepo.findByProductLocationAndBatchForUpdate(1L, 1L, 55L)).thenReturn(Optional.of(reservedInv));
        assertThrows(BusinessException.class, () -> qs.quarantineBatch(55L, "Nghi ngờ hỏng"));

        reservedInv.setReservedQty(0);
        qs.quarantineBatch(55L, "Rách bao bì khi kiểm tra");
        assertEquals("QUARANTINE", batch.getStatus());
        assertEquals("Rách bao bì khi kiểm tra", batch.getNotes());
    }

    @Test
    @DisplayName("WmsDiagnosticTools excludes ACTIVE stock in ZONE_QUA from availableQty consistently with WarehouseStockService")
    void diagnosticToolsExcludesZoneQuaFromAvailableQty() {
        var accessGuard = org.mockito.Mockito.mock(com.wms.module.smartquery.ai.WmsWarehouseAccessGuard.class);
        var inboundRepo = org.mockito.Mockito.mock(com.wms.module.order.repository.InboundOrderRepository.class);
        var outboundRepo = org.mockito.Mockito.mock(OutboundOrderRepository.class);
        var pickAllocRepo = org.mockito.Mockito.mock(PickAllocationRepository.class);
        var reservationRepo = org.mockito.Mockito.mock(StockReservationRepository.class);

        var tools = new com.wms.module.smartquery.ai.WmsDiagnosticTools(
                accessGuard, outboundRepo, inboundRepo, inventoryRepo, batchRepo,
                locationRepo, productRepo, pickAllocRepo, reservationRepo);

        Warehouse wh1 = Warehouse.builder().id(1L).code("WH01").name("Kho Tong").build();
        Product prod = Product.builder().id(10L).sku("SKU-QUA-AI").name("Sua Tuoi").unit("Hop").build();
        Location quaLoc = Location.builder().id(99L).warehouseId(1L).zoneCode("ZONE_QUA").binBarcode("WH01-ZQ-01").isActive(true).build();
        ProductBatch activeBatch = ProductBatch.builder().id(50L).productId(10L).batchNumber("LOT-50").status("ACTIVE")
                .expiryDate(java.time.LocalDate.now().plusDays(30)).build();
        Inventory quaStock = Inventory.builder().id(1L).productId(10L).locationId(99L).batchId(50L).onHandQty(12).reservedQty(0).build();

        when(accessGuard.resolveAndRequireAccess("WH01")).thenReturn(wh1);
        when(productRepo.findBySkuAndDeletedAtIsNull("SKU-QUA-AI")).thenReturn(Optional.of(prod));
        when(locationRepo.findByWarehouseId(1L)).thenReturn(List.of(quaLoc));
        when(batchRepo.findByProductId(10L)).thenReturn(List.of(activeBatch));
        when(batchRepo.findActiveBatchesOrderByExpiryAsc(eq(10L), any())).thenReturn(List.of(activeBatch));
        when(inventoryRepo.findByProductId(10L)).thenReturn(List.of(quaStock));

        var result = tools.getSkuStockBreakdown("WH01", "SKU-QUA-AI", 5);
        assertEquals(12, result.breakdown().onHandQty());
        assertEquals(0, result.breakdown().availableQty());
        assertEquals(12, result.breakdown().unavailableQty());
    }

    @Test
    @DisplayName("WarehouseAccessService denies PRICE_VIEW when Manager role in DB lacks PRICE_VIEW (no fail-open)")
    void warehouseAccessPriceViewFailsClosedWhenManagerLacksPermission() {
        var uwaRepo = org.mockito.Mockito.mock(com.wms.module.identity.repository.UserWarehouseAccessRepository.class);
        var accessSvc = new WarehouseAccessService(userRepo, uwaRepo);
        var roleNoPerm = com.wms.module.identity.entity.Role.builder()
                .id(2).name("ROLE_WAREHOUSE_MANAGER").permissions(java.util.Set.of()).build();
        var mgr = com.wms.module.identity.entity.User.builder()
                .id(2L).username("manager01").roles(java.util.Set.of(roleNoPerm)).build();
        when(userRepo.findByUsername("manager01")).thenReturn(Optional.of(mgr));

        var prevAuth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        try {
            var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                    "manager01", null, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_WAREHOUSE_MANAGER")));
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
            assertFalse(accessSvc.canViewPrices(), "Manager without PRICE_VIEW must NOT fail open to true");
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(prevAuth);
        }
    }

    @Test
    @DisplayName("UserMapper rejects arbitrary unknown roles outside allowlist")
    void userMapperRejectsUnknownRoleName() {
        var mapper = new com.wms.module.identity.mapper.UserMapper();
        assertEquals("ROLE_WAREHOUSE_MANAGER", mapper.normalizeRoleName("manager"));
        assertThrows(BusinessException.class, () -> mapper.normalizeRoleName("ROLE_SUPER_HACKER"));
    }

    @Test
    @DisplayName("LocationService aggregates multi-batch occupancy and protects ZONE_QUA from maintenance lock")
    void locationOccupancyAggregatesMultiBatchAndProtectsZoneQua() {
        var locRepo = mock(com.wms.module.masterdata.repository.LocationRepository.class);
        var invRepo = mock(InventoryRepository.class);
        var prodRepo = mock(ProductRepository.class);
        var batchRepo = mock(ProductBatchRepository.class);
        var accessSvc = mock(com.wms.module.identity.service.WarehouseAccessService.class);
        var whRepo = mock(com.wms.module.masterdata.repository.WarehouseRepository.class);

        when(accessSvc.getAllowedWarehouseIds()).thenReturn(Optional.empty());

        var binA = com.wms.module.masterdata.entity.Location.builder()
                .id(10L).warehouseId(1L).zoneCode("ZONE_A").aisle("A01").rack("R01").shelf("S01").bin("B01")
                .binBarcode("WH01-ZA-A01-R01-S01-B01").maxWeightKg(BigDecimal.valueOf(500)).isActive(true).build();
        var binQua = com.wms.module.masterdata.entity.Location.builder()
                .id(99L).warehouseId(1L).zoneCode("ZONE_QUA").aisle("QUA").rack("R99").shelf("S01").bin("B99")
                .binBarcode("WH01-ZQ-QUA-R99-S01-B99").maxWeightKg(BigDecimal.valueOf(5000)).isActive(true).build();

        when(locRepo.findAll()).thenReturn(List.of(binA, binQua));
        when(locRepo.findById(99L)).thenReturn(Optional.of(binQua));
        when(whRepo.findAll()).thenReturn(List.of(Warehouse.builder().id(1L).code("WH01").build()));

        var b1 = ProductBatch.builder().id(1L).productId(1L).batchNumber("L1").expiryDate(LocalDate.now().plusDays(20)).build();
        var b2 = ProductBatch.builder().id(2L).productId(1L).batchNumber("L2").expiryDate(LocalDate.now().plusDays(90)).build();
        when(batchRepo.findAll()).thenReturn(List.of(b1, b2));
        when(prodRepo.findAll()).thenReturn(List.of(
                Product.builder().id(1L).sku("SKU-1").name("SP Test").unit("Thùng").weightKg(BigDecimal.valueOf(2)).build()));

        var inv1 = Inventory.builder().id(1L).locationId(10L).productId(1L).batchId(1L).onHandQty(10).reservedQty(0).build();
        var inv2 = Inventory.builder().id(2L).locationId(10L).productId(1L).batchId(2L).onHandQty(15).reservedQty(5).build();
        when(invRepo.findAll()).thenReturn(List.of(inv1, inv2));

        var svc = new com.wms.module.masterdata.service.impl.LocationServiceImpl(
                locRepo, invRepo, prodRepo, batchRepo, accessSvc, whRepo);

        var occ = svc.getLocationOccupancy();
        var binAOcc = occ.stream().filter(o -> o.getId().equals(10L)).findFirst().orElseThrow();
        assertEquals(25, binAOcc.getOnHandQty());
        assertEquals(5, binAOcc.getReservedQty());
        assertEquals(20, binAOcc.getAvailableQty());
        assertEquals(2, binAOcc.getBatchCount());
        assertEquals("Thùng", binAOcc.getUnit());

        assertThrows(BusinessException.class, () -> svc.updateLocationStatus(99L, false));
    }

    @Test
    @DisplayName("ProductService blocks changing storageCondition or unit when physical stock exists")
    void productUpdateBlocksCriticalMutationWhenActiveStockExists() {
        var prodRepo = mock(ProductRepository.class);
        var supRepo = mock(com.wms.module.masterdata.repository.SupplierRepository.class);
        var catRepo = mock(com.wms.module.masterdata.repository.CategoryRepository.class);
        var invRepo = mock(InventoryRepository.class);
        var batchRepo = mock(ProductBatchRepository.class);
        var stockSvc = mock(WarehouseStockService.class);

        var existing = Product.builder()
                .id(1L).sku("SKU-LOCKED").name("Milk").unit("Hộp").storageCondition("COOL")
                .safetyStock(5).reorderPoint(10).maxStock(100).build();
        when(prodRepo.findById(1L)).thenReturn(Optional.of(existing));
        when(invRepo.findByProductId(1L)).thenReturn(List.of(
                Inventory.builder().id(1L).productId(1L).onHandQty(20).reservedQty(0).build()));

        var svc = new com.wms.module.masterdata.service.impl.ProductServiceImpl(
                prodRepo, supRepo, catRepo, invRepo, batchRepo, stockSvc);

        assertThrows(BusinessException.class, () ->
                svc.updateProduct(1L, Product.builder().storageCondition("AMBIENT").build()));
        assertThrows(BusinessException.class, () ->
                svc.updateProduct(1L, Product.builder().unit("Thùng").build()));
        assertThrows(BusinessException.class, () ->
                svc.updateProduct(1L, Product.builder().sku("SKU-OTHER").build()));
    }

    @Test
    @DisplayName("DeviceDetectorUtil validates IPv4/CIDR trustedIps and rejects malformed values")
    void trustedIpValidatorRejectsMalformedCidrAndNormalizesValidEntries() {
        assertEquals("192.168.1.0/24, 10.0.0.1",
                com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps(" 192.168.1.0/24 , 10.0.0.1 "));
        assertThrows(BusinessException.class, () ->
                com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps("999.168.1.0/24"));
        assertThrows(BusinessException.class, () ->
                com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps("10.0.0.1/33"));
        assertThrows(BusinessException.class, () ->
                com.wms.module.identity.util.DeviceDetectorUtil.validateTrustedIps("not-an-ip"));
    }

    @Test
    @DisplayName("Independent recount gate blocks approval before Round-2 verification and allows approval even if discrepancy persists")
    void independentRecountGateBlocksBeforeRound2AndAllowsPersistentDiscrepancyAfterVerified() {
        InventoryAuditServiceImpl service = new InventoryAuditServiceImpl(
                auditRepo, inventoryRepo, adjRepo, ledgerRepo, notifService,
                productRepo, locationRepo, batchRepo, categoryRepo, userRepo, warehouseRepo);
        ReflectionTestUtils.setField(service, "warehouseAccessService", warehouseAccessService);

        Location loc1 = Location.builder().id(1L).warehouseId(1L).binBarcode("WH01-ZA-01").zoneCode("ZONE_A").build();
        Product prod = Product.builder().id(2L).sku("SKU2").name("Prod2").unit("Hop").build();
        Inventory inv = Inventory.builder().id(50L).productId(2L).locationId(1L).batchId(3L).onHandQty(5).reservedQty(0).build();
        InventoryAuditItem item = InventoryAuditItem.builder()
                .id(10L).locationId(1L).productId(2L).batchId(3L)
                .systemQty(5).firstCountQty(10).countedQty(10).countedBy(3L)
                .status("DISCREPANCY").isVerified(false).build();
        InventoryAudit audit = InventoryAudit.builder()
                .id(12L).auditCode("AUD-VERIFY-01").warehouseId(1L)
                .isBlindCount(true).isIndependentVerificationRequired(true)
                .assignedOperatorId(3L).createdBy(88L)
                .status("COMPLETED").items(List.of(item)).build();

        when(auditRepo.findForUpdate(12L)).thenReturn(Optional.of(audit));
        when(auditRepo.findById(12L)).thenReturn(Optional.of(audit));
        when(locationRepo.findById(1L)).thenReturn(Optional.of(loc1));
        when(locationRepo.findAll()).thenReturn(List.of(loc1));
        when(productRepo.findAll()).thenReturn(List.of(prod));
        when(warehouseRepo.findAll()).thenReturn(List.of(Warehouse.builder().id(1L).name("WH01").build()));
        when(auditRepo.save(any())).thenAnswer(invArg -> invArg.getArgument(0));
        when(inventoryRepo.findByProductLocationAndBatchForUpdate(2L, 1L, 3L)).thenReturn(Optional.of(inv));

        // 1. Khi chưa đếm lại Vòng 2 -> chặn phê duyệt cân đối
        BusinessException gateEx = assertThrows(BusinessException.class, () -> service.reconcileAudit(12L));
        assertTrue(gateEx.getMessage().contains("Vòng 2"), gateEx.getMessage());

        // 2. Blind Count cho Operator ở trạng thái COMPLETED phải báo recountRequired=true nhưng vẫn che systemQty
        when(warehouseAccessService.isOperatorOnly()).thenReturn(true);
        var opDto = service.getAuditById(12L);
        assertNull(opDto.getItems().get(0).getSystemQty());
        assertEquals("COUNTED", opDto.getItems().get(0).getStatus());
        assertTrue(Boolean.TRUE.equals(opDto.getItems().get(0).getRecountRequired()));
        when(warehouseAccessService.isOperatorOnly()).thenReturn(false);

        // 3. Sau khi người khác (ID khác 3) đếm lại Vòng 2 mà thực tế VẪN lệch (10 != 5) -> isVerified=true -> duyệt thành công!
        item.setRecountedBy(2L);
        item.setSecondCountQty(10);
        item.setIsVerified(true);

        var approved = service.reconcileAudit(12L);
        assertEquals("APPROVED", approved.getStatus());
        assertEquals(10, inv.getOnHandQty());
        assertFalse(Boolean.TRUE.equals(approved.getItems().get(0).getRecountRequired()));
    }

    @Test
    @DisplayName("getAllAudits returns audits ordered newest first (createdAt DESC, id DESC)")
    void getAllAuditsOrdersNewestFirst() {
        InventoryAuditServiceImpl service = new InventoryAuditServiceImpl(
                auditRepo, inventoryRepo, adjRepo, ledgerRepo, notifService,
                productRepo, locationRepo, batchRepo, categoryRepo, userRepo, warehouseRepo);
        ReflectionTestUtils.setField(service, "warehouseAccessService", warehouseAccessService);

        InventoryAudit older = InventoryAudit.builder()
                .id(1L).auditCode("AUD-OLD").warehouseId(1L)
                .createdAt(java.time.Instant.parse("2026-09-01T10:00:00Z"))
                .status("APPROVED").items(List.of()).build();
        InventoryAudit newer = InventoryAudit.builder()
                .id(33L).auditCode("AUD-NEW").warehouseId(1L)
                .createdAt(java.time.Instant.parse("2026-12-12T16:00:00Z"))
                .status("IN_PROGRESS").items(List.of()).build();

        when(auditRepo.findAll()).thenReturn(List.of(older, newer));
        when(warehouseRepo.findAll()).thenReturn(List.of(Warehouse.builder().id(1L).name("WH01").build()));

        var list = service.getAllAudits(null);
        assertEquals(2, list.size());
        assertEquals("AUD-NEW", list.get(0).getAuditCode());
        assertEquals("AUD-OLD", list.get(1).getAuditCode());
    }
}

