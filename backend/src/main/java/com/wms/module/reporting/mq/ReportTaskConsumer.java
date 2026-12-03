package com.wms.module.reporting.mq;

import com.wms.module.reporting.dto.message.ReportTaskMessage;
import com.wms.module.reporting.entity.ReportJob;
import com.wms.module.reporting.repository.ReportJobRepository;
import com.wms.module.reporting.service.ExcelStreamingWorker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.Instant;
import java.time.YearMonth;

@Slf4j
@Component
@RequiredArgsConstructor
// Chỉ kích hoạt Consumer khi spring.rabbitmq.listener.simple.auto-startup=true
// (mặc định dev=false → tránh lỗi Authentication failure khi RabbitMQ chưa chạy)
@ConditionalOnProperty(
        prefix = "spring.rabbitmq.listener.simple",
        name = "auto-startup",
        havingValue = "true",
        matchIfMissing = false
)
public class ReportTaskConsumer {

    private final ExcelStreamingWorker excelStreamingWorker;
    private final ReportJobRepository reportJobRepository;

    /**
     * Lắng nghe và tiêu thụ các task xuất file nặng từ RabbitMQ Queue
     * Chỉ hoạt động khi RabbitMQ online (auto-startup=true)
     */
    @RabbitListener(queues = "wms.report.task.queue")
    public void consumeReportTask(ReportTaskMessage task) {
        log.info("Consumer nhan task tu RabbitMQ: JobId={}, Type={}", task.getJobId(), task.getReportType());
        String jobIdStr = task.getJobId().toString();
        String canonicalName = ExcelStreamingWorker.normalizeReportName(task.getReportType());

        ReportJob job = reportJobRepository.findById(jobIdStr).orElseGet(() -> {
            ReportJob fallback = new ReportJob();
            fallback.setId(jobIdStr);
            fallback.setReportName(canonicalName);
            fallback.setDownloadUrl("/reports/jobs/" + jobIdStr + "/download");
            fallback.setCreatedBy(task.getCreatedBy());
            fallback.setCreatedAt(Instant.now());
            return fallback;
        });
        job.setStatus("PROCESSING");
        job.setErrorMessage(null);
        reportJobRepository.save(job);

        File generatedFile = null;
        try {
            YearMonth month = (task.getMonth() != null && !task.getMonth().isBlank())
                    ? YearMonth.parse(task.getMonth().trim())
                    : null;
            boolean includePrices = task.getIncludePrices() == null ? true : Boolean.TRUE.equals(task.getIncludePrices());
            generatedFile = excelStreamingWorker.generateByReportType(
                    task.getJobId(),
                    canonicalName,
                    month,
                    task.getAllowedWarehouseIds(),
                    includePrices
            );

            job.setStatus("COMPLETED");
            job.setCompletedAt(Instant.now());
            reportJobRepository.save(job);
            log.info("Hoan tat xu ly bao cao RabbitMQ cho Job: {}", jobIdStr);
        } catch (Exception e) {
            log.error("Loi khi xu ly task xuat bao cao {}: {}", jobIdStr, e.getMessage(), e);
            job.setStatus("FAILED");
            String msg = e.getMessage() != null ? e.getMessage() : "Lỗi xử lý báo cáo";
            job.setErrorMessage(msg.length() > 250 ? msg.substring(0, 250) : msg);
            reportJobRepository.save(job);
        } finally {
            if (generatedFile != null && generatedFile.exists()) {
                generatedFile.delete();
            }
        }
    }
}
