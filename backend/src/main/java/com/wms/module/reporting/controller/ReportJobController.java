package com.wms.module.reporting.controller;

import com.wms.common.response.ApiResponse;
import com.wms.module.reporting.dto.ExportReportRequest;
import com.wms.module.reporting.dto.message.ReportTaskMessage;
import com.wms.module.reporting.mq.ReportTaskProducer;
import com.wms.module.reporting.service.ExcelStreamingWorker;
import com.wms.module.reporting.entity.ReportJob;
import com.wms.module.reporting.repository.ReportJobRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.io.File;
import java.util.Map;
import java.util.UUID;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Slf4j
@RestController
@RequestMapping("/reports")
@RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN') or (hasRole('WAREHOUSE_MANAGER') and @rbac.has(authentication, 'REPORT_VIEW'))")
@Tag(name = "7. Báo Cáo & Kết Xuất Excel (RabbitMQ Async)", description = "APIs đẩy tác vụ xuất file ngầm vào RabbitMQ và stream Excel SXSSFWorkbook")
public class ReportJobController {

    private final ReportTaskProducer reportTaskProducer;
    private final ExcelStreamingWorker excelStreamingWorker;
    private final ReportJobRepository reportJobRepository;
    private final com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;
    private final com.wms.module.identity.repository.UserRepository userRepository;

    @GetMapping("/jobs")
    @Operation(summary = "Lấy lịch sử xuất báo cáo thực tế")
    public List<ReportJob> getReportJobs(@RequestParam(required = false) String month) {
        YearMonth selectedMonth = parseMonth(month);
        boolean isAdmin = warehouseAccessService.isAdmin();
        Long currentUserId = resolveCurrentUserId();
        return reportJobRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(job -> isAdmin || (currentUserId != null && currentUserId.equals(job.getCreatedBy())))
                .filter(job -> selectedMonth == null
                        || selectedMonth.toString().equals(job.getReportMonth())
                        || (job.getCreatedAt() != null && YearMonth.from(job.getCreatedAt().atZone(java.time.ZoneId.systemDefault())).equals(selectedMonth)))
                .toList();
    }

    @GetMapping("/transactions/excel")
    @Operation(summary = "Xuất toàn bộ giao dịch nhập, xuất, điều chuyển ra Excel")
    public ResponseEntity<Resource> exportTransactionsExcel(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        UUID jobId = UUID.randomUUID();
        YearMonth selectedMonth = parseMonth(month);
        java.util.Set<Long> scope = resolveWarehouseScope(warehouseId);
        File file = generateAndRecord(jobId, "RPT-LEDGER", month, warehouseId, () -> excelStreamingWorker.generateTransactionReport(jobId, selectedMonth, scope));
        return excel(file, "bao-cao-giao-dich-kho-" + jobId + ".xlsx");
    }

    @GetMapping("/inbound/excel")
    @Operation(summary = "Xuất báo cáo nhập kho ra Excel")
    public ResponseEntity<Resource> exportInboundExcel(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        UUID jobId = UUID.randomUUID();
        YearMonth selectedMonth = parseMonth(month);
        java.util.Set<Long> scope = resolveWarehouseScope(warehouseId);
        File file = generateAndRecord(jobId, "RPT-INBOUND", month, warehouseId, () -> excelStreamingWorker.generateInboundReport(jobId, selectedMonth, scope));
        return excel(file, "bao-cao-nhap-kho-" + jobId + ".xlsx");
    }

    @GetMapping("/expiry/excel")
    @Operation(summary = "Xuất báo cáo cân đối tồn và hạn dùng FEFO/FIFO")
    public ResponseEntity<Resource> exportExpiryExcel(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        UUID jobId = UUID.randomUUID();
        YearMonth selectedMonth = parseMonth(month);
        java.util.Set<Long> scope = resolveWarehouseScope(warehouseId);
        File file = generateAndRecord(jobId, "RPT-EXPIRY", month, warehouseId, () -> excelStreamingWorker.generateExpiryReport(jobId, selectedMonth, scope));
        return excel(file, "bao-cao-can-doi-ton-han-dung-" + jobId + ".xlsx");
    }

    @GetMapping("/slotting/excel")
    @Operation(summary = "Xuất báo cáo lấp đầy và dung tích ô kệ")
    public ResponseEntity<Resource> exportSlottingExcel(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        UUID jobId = UUID.randomUUID();
        YearMonth selectedMonth = parseMonth(month);
        java.util.Set<Long> scope = resolveWarehouseScope(warehouseId);
        File file = generateAndRecord(jobId, "RPT-SLOTTING", month, warehouseId, () -> excelStreamingWorker.generateSlottingReport(jobId, selectedMonth, scope));
        return excel(file, "bao-cao-lap-day-o-ke-" + jobId + ".xlsx");
    }

    @GetMapping("/fulfillment/excel")
    @Operation(summary = "Xuất báo cáo hiệu suất đơn hàng và SLA")
    public ResponseEntity<Resource> exportFulfillmentExcel(
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        UUID jobId = UUID.randomUUID();
        YearMonth selectedMonth = parseMonth(month);
        java.util.Set<Long> scope = resolveWarehouseScope(warehouseId);
        File file = generateAndRecord(jobId, "RPT-FULFILLMENT", month, warehouseId, () -> excelStreamingWorker.generateFulfillmentReport(jobId, selectedMonth, scope));
        return excel(file, "bao-cao-hieu-suat-don-hang-sla-" + jobId + ".xlsx");
    }

    private ResponseEntity<Resource> excel(File file, String filename) throws Exception {
        try {
            byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .contentLength(bytes.length)
                    .body(new org.springframework.core.io.ByteArrayResource(bytes));
        } finally {
            java.nio.file.Files.deleteIfExists(file.toPath());
        }
    }

    @GetMapping("/jobs/{id}/download")
    @Operation(summary = "Tải lại báo cáo từ lịch sử xuất")
    public ResponseEntity<Resource> downloadReportJob(
            @PathVariable String id,
            @RequestParam(required = false) String month,
            @RequestParam(required = false) Long warehouseId) throws Exception {
        ReportJob job = reportJobRepository.findById(id)
                .orElseThrow(() -> new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.NOT_FOUND, "Không tìm thấy job báo cáo: " + id));
        verifyJobOwnership(job);
        UUID jobId = UUID.fromString(job.getId());
        String effectiveMonth = (month != null && !month.isBlank()) ? month : job.getReportMonth();
        YearMonth selectedMonth = parseMonth(effectiveMonth);
        if (selectedMonth == null && job.getCreatedAt() != null) {
            selectedMonth = YearMonth.from(job.getCreatedAt().atZone(java.time.ZoneId.systemDefault()));
        }
        YearMonth finalMonth = selectedMonth;
        Long effectiveWhId = warehouseId != null ? warehouseId : job.getWarehouseId();
        java.util.Set<Long> scope = resolveWarehouseScope(effectiveWhId);
        if (!java.util.Set.of("RPT-LEDGER", "RPT-INBOUND", "RPT-EXPIRY", "RPT-SLOTTING", "RPT-FULFILLMENT").contains(job.getReportName())) {
            throw new com.wms.common.exception.BusinessException(
                    com.wms.common.exception.ErrorCode.BAD_REQUEST, "Loại báo cáo không được hỗ trợ: " + job.getReportName());
        }
        File file = excelStreamingWorker.generateByReportType(jobId, job.getReportName(), finalMonth, scope);
        return excel(file, "bao-cao-" + job.getReportName().toLowerCase() + "-" + jobId + ".xlsx");
    }

    @DeleteMapping("/jobs/{id}")
    @Operation(summary = "Xóa một tệp báo cáo khỏi lịch sử xuất")
    public ApiResponse<String> deleteReportJob(@PathVariable String id) {
        ReportJob job = reportJobRepository.findById(id)
                .orElseThrow(() -> new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.NOT_FOUND,
                        "Không tìm thấy tệp báo cáo cần xóa: " + id));
        verifyJobOwnership(job);
        reportJobRepository.deleteById(id);
        return ApiResponse.success("Đã xóa tệp báo cáo khỏi lịch sử!", id);
    }

    private File generateAndRecord(UUID id, String reportName, String reportMonth, Long warehouseId, ReportFileGenerator generator) throws Exception {
        ReportJob job = new ReportJob();
        job.setId(id.toString());
        job.setReportName(reportName);
        job.setReportMonth(reportMonth != null && !reportMonth.isBlank() ? reportMonth.trim() : null);
        job.setWarehouseId(warehouseId);
        job.setStatus("PROCESSING");
        job.setDownloadUrl("/reports/jobs/" + id + "/download");
        job.setCreatedBy(resolveCurrentUserId());
        job.setCreatedAt(Instant.now());
        reportJobRepository.save(job);
        try {
            File file = generator.generate();
            job.setStatus("COMPLETED");
            job.setCompletedAt(Instant.now());
            reportJobRepository.save(job);
            return file;
        } catch (Exception ex) {
            job.setStatus("FAILED");
            String msg = ex.getMessage() != null ? ex.getMessage() : "Lỗi xuất báo cáo";
            job.setErrorMessage(msg.length() > 250 ? msg.substring(0, 250) : msg);
            reportJobRepository.save(job);
            throw ex;
        }
    }

    private YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return null;
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (Exception ex) {
            throw new com.wms.common.exception.BusinessException(
                    com.wms.common.exception.ErrorCode.BAD_REQUEST,
                    "Định dạng tháng không hợp lệ (cần YYYY-MM): " + month);
        }
    }

    private java.util.Set<Long> resolveWarehouseScope(Long warehouseId) {
        if (warehouseId != null) {
            warehouseAccessService.requireWarehouseAccess(warehouseId);
            return java.util.Set.of(warehouseId);
        }
        return warehouseAccessService.getAllowedWarehouseIds().orElse(null);
    }

    private Long resolveCurrentUserId() {
        return com.wms.module.identity.util.SecurityUtils.getCurrentUsername()
                .flatMap(userRepository::findByUsername)
                .map(com.wms.module.identity.entity.User::getId)
                .orElse(null);
    }

    private void verifyJobOwnership(ReportJob job) {
        if (warehouseAccessService.isAdmin()) {
            return;
        }
        Long currentUserId = resolveCurrentUserId();
        if (currentUserId == null || !currentUserId.equals(job.getCreatedBy())) {
            throw new com.wms.common.exception.BusinessException(
                    com.wms.common.exception.ErrorCode.FORBIDDEN,
                    "Bạn không có quyền truy cập hoặc xóa tệp báo cáo của người dùng khác!");
        }
    }

    @FunctionalInterface
    private interface ReportFileGenerator { File generate() throws Exception; }

    @PostMapping("/export")
    @Operation(summary = "Kích hoạt Job xuất báo cáo ngầm qua RabbitMQ",
               description = "Tạo bản ghi wms_report_job (QUEUED) và đẩy thông điệp vào Queue 'wms.report.task.queue'.")
    public ApiResponse<Map<String, Object>> exportReport(@Valid @RequestBody ExportReportRequest request, java.security.Principal principal) {
        UUID jobId = UUID.randomUUID();
        String caller = (principal != null) ? principal.getName() : "system";
        String canonicalName = ExcelStreamingWorker.normalizeReportName(request.getReportType());
        YearMonth selectedMonth = parseMonth(request.getMonth());
        java.util.Set<Long> scope = resolveWarehouseScope(request.getWarehouseId());
        Long currentUserId = resolveCurrentUserId();

        ReportJob job = new ReportJob();
        job.setId(jobId.toString());
        job.setReportName(canonicalName);
        job.setReportMonth(request.getMonth() != null && !request.getMonth().isBlank() ? request.getMonth().trim() : null);
        job.setWarehouseId(request.getWarehouseId());
        job.setStatus("QUEUED");
        job.setDownloadUrl("/reports/jobs/" + jobId + "/download");
        job.setCreatedBy(currentUserId);
        job.setCreatedAt(Instant.now());
        reportJobRepository.save(job);

        log.info("Kich hoat Job xuat bao cao boi {}: JobId={}, Type={}", caller, jobId, canonicalName);

        ReportTaskMessage message = ReportTaskMessage.builder()
                .jobId(jobId)
                .reportType(canonicalName)
                .requestedBy(caller)
                .requestedAtTimestamp(System.currentTimeMillis())
                .createdBy(currentUserId)
                .month(request.getMonth())
                .allowedWarehouseIds(scope)
                .includePrices(warehouseAccessService.canViewPrices())
                .build();

        try {
            reportTaskProducer.pushReportTask(message);
            return ApiResponse.success("Đã tiếp nhận tác vụ xuất báo cáo vào hàng đợi RabbitMQ!", Map.of(
                    "jobId", jobId,
                    "reportName", canonicalName,
                    "status", "QUEUED",
                    "queue", "wms.report.task.queue"
            ));
        } catch (Exception e) {
            log.warn("RabbitMQ chua san sang, chay Worker truc tiep cho Job {}: {}", jobId, e.getMessage());
            File file = null;
            try {
                job.setStatus("PROCESSING");
                reportJobRepository.save(job);
                file = excelStreamingWorker.generateByReportType(jobId, canonicalName, selectedMonth, scope);
                job.setStatus("COMPLETED");
                job.setCompletedAt(Instant.now());
                reportJobRepository.save(job);
                return ApiResponse.success("Đã tạo báo cáo trực tiếp!", Map.of(
                        "jobId", jobId,
                        "reportName", canonicalName,
                        "status", "COMPLETED"
                ));
            } catch (Exception localEx) {
                job.setStatus("FAILED");
                String msg = localEx.getMessage() != null ? localEx.getMessage() : "Lỗi tạo báo cáo";
                job.setErrorMessage(msg.length() > 250 ? msg.substring(0, 250) : msg);
                reportJobRepository.save(job);
                throw new com.wms.common.exception.BusinessException(
                        com.wms.common.exception.ErrorCode.INTERNAL_SERVER_ERROR,
                        "Không thể tạo báo cáo: " + localEx.getMessage());
            } finally {
                if (file != null && file.exists()) {
                    file.delete();
                }
            }
        }
    }
}
