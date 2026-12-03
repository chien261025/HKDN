import React, { useEffect, useState } from 'react';
import { ReportsHeader } from '../components/ReportsHeader';
import { ReportTemplateSelector } from '../components/ReportTemplateSelector';
import { ReportJobsFeed } from '../components/ReportJobsFeed';
import { ReportOverviewPanel } from '../components/ReportOverviewPanel';
import { ReportJob, ReportTemplate } from '../types';
import { reportService } from '../services/reportService';
import { authService } from '../../auth/services/authService';
import { warehouseService } from '../../masterdata/services/warehouseService';

const reportMeta: Record<string, { title: string; category: string }> = {
  'RPT-LEDGER': { title: 'Toàn bộ giao dịch Nhập - Xuất - Điều chuyển', category: 'Kiểm toán & đối soát' },
  'RPT-INBOUND': { title: 'Báo cáo nhập kho', category: 'Nhập kho & đối soát' },
  'RPT-EXPIRY': { title: 'Cân đối tồn & hạn dùng FEFO/FIFO', category: 'Quản lý hạn sử dụng' },
  'RPT-SLOTTING': { title: 'Tỷ lệ lấp đầy & dung tích ô kệ', category: 'Vận hành kho' },
  'RPT-FULFILLMENT': { title: 'Hiệu suất đơn hàng & SLA vận hành', category: 'SLA vận hành' },
};

export const ReportsRealPage: React.FC = () => {
  const [jobs, setJobs] = useState<ReportJob[]>([]);
  const [isProcessing, setIsProcessing] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [selectedMonth, setSelectedMonth] = useState(() => {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
  });

  const getActiveNumericWhId = (): number | undefined => {
    const activeWh = warehouseService.getActiveWarehouseId();
    if (!activeWh || activeWh === 'ALL') return undefined;
    const m = String(activeWh).match(/\d+/);
    return m ? Number(m[0]) : undefined;
  };

  const loadJobs = async (monthOverride?: string) => {
    setIsRefreshing(true);
    try {
      const targetMonth = typeof monthOverride === 'string' ? monthOverride : selectedMonth;
      const records = await reportService.getJobs(targetMonth);
      setJobs(records.map((record) => {
        const info = reportMeta[record.reportName] || { title: record.reportName, category: 'Báo cáo kho' };
        const completed = record.status === 'COMPLETED';
        const failed = record.status === 'FAILED';
        const queued = record.status === 'QUEUED';
        return {
          id: record.id, reportCode: record.reportName, reportTitle: info.title, category: info.category,
          reportMonth: record.reportMonth, warehouseId: record.warehouseId,
          format: 'EXCEL',
          status: completed ? 'COMPLETED' : failed ? 'FAILED' : queued ? 'INITIALIZING' : 'EXTRACTING',
          statusLabel: failed
            ? record.errorMessage || 'Xuất báo cáo thất bại'
            : completed
            ? 'Sẵn sàng tải về'
            : queued
            ? 'Đang chờ hàng đợi RabbitMQ...'
            : 'RabbitMQ worker đang xử lý...',
          progress: completed ? 100 : failed ? 0 : queued ? 25 : 65, totalRows: 0,
          createdAt: new Date(record.createdAt).toLocaleString('vi-VN'),
          completedAt: record.completedAt ? new Date(record.completedAt).toLocaleString('vi-VN') : undefined,
          requestedBy: authService.getCurrentSession()?.fullName || 'Người dùng hiện tại',
        } as ReportJob;
      }));
    } finally {
      setIsRefreshing(false);
    }
  };

  const monthOptions = React.useMemo(() => {
    const opts: Array<{ value: string; label: string }> = [];
    const now = new Date();
    for (let i = 0; i < 6; i++) {
      const d = new Date(now.getFullYear(), now.getMonth() - i, 1);
      const val = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
      const label = `Tháng ${String(d.getMonth() + 1).padStart(2, '0')}/${d.getFullYear()}`;
      opts.push({ value: val, label });
    }
    return opts;
  }, []);

  useEffect(() => { loadJobs().catch(() => setJobs([])); }, [selectedMonth]);

  useEffect(() => {
    const onWhChange = () => {
      void loadJobs().catch(() => {});
    };
    window.addEventListener('smart_wms_warehouse_changed', onWhChange);
    return () => window.removeEventListener('smart_wms_warehouse_changed', onWhChange);
  }, [selectedMonth]);

  useEffect(() => {
    const hasPending = jobs.some((j) => j.status === 'INITIALIZING' || j.status === 'EXTRACTING');
    if (!hasPending) return;
    const timer = window.setTimeout(() => {
      void loadJobs().catch(() => {});
    }, 1500);
    return () => window.clearTimeout(timer);
  }, [jobs, selectedMonth]);

  const downloadBlob = (blob: Blob, filename: string) => {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a'); link.href = url; link.download = filename;
    document.body.appendChild(link); link.click(); link.remove(); URL.revokeObjectURL(url);
  };

  const handleTriggerExport = async (template: ReportTemplate) => {
    setIsProcessing(true);
    setErrorMsg(null);
    try {
      const whId = getActiveNumericWhId();
      const downloads: Record<string, () => Promise<Blob>> = {
        'RPT-LEDGER': () => reportService.downloadTransactionsExcel(selectedMonth, whId),
        'RPT-INBOUND': () => reportService.downloadInboundExcel(selectedMonth, whId),
        'RPT-EXPIRY': () => reportService.downloadExpiryExcel(selectedMonth, whId),
        'RPT-SLOTTING': () => reportService.downloadSlottingExcel(selectedMonth, whId),
        'RPT-FULFILLMENT': () => reportService.downloadFulfillmentExcel(selectedMonth, whId),
      };
      const blob = await downloads[template.code]?.();
      const now = new Date();
      const localDate = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
      if (blob) downloadBlob(blob, `${template.code.toLowerCase()}-${localDate}.xlsx`);
      await loadJobs();
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || err?.message || 'Không thể xuất file báo cáo Excel.');
    } finally { setIsProcessing(false); }
  };

  const handleTriggerAsyncExport = async (template: ReportTemplate) => {
    setIsProcessing(true);
    setErrorMsg(null);
    try {
      await reportService.triggerAsyncExport(template.code, selectedMonth, getActiveNumericWhId());
      await loadJobs();
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || err?.message || 'Không thể đẩy tác vụ xuất báo cáo vào RabbitMQ.');
    } finally {
      setIsProcessing(false);
    }
  };

  const handleDownload = async (job: ReportJob) => {
    setErrorMsg(null);
    try {
      const targetWhId = job.warehouseId ?? getActiveNumericWhId();
      const targetMonth = job.reportMonth || selectedMonth;
      const blob = await reportService.downloadJob(job.id, targetWhId, targetMonth);
      downloadBlob(blob, `${job.reportCode.toLowerCase()}-${job.id}.xlsx`);
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || err?.message || 'Không thể tải báo cáo này.');
    }
  };

  const handleRemoveJob = async (id: string) => {
    setErrorMsg(null);
    try {
      await reportService.deleteJob(id);
      setJobs((prev) => prev.filter((job) => job.id !== id));
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || err?.message || 'Không thể xóa lịch sử báo cáo.');
    }
  };

  const completedCount = jobs.filter((job) => job.status === 'COMPLETED').length;
  const activeCount = jobs.filter((job) => job.status !== 'COMPLETED' && job.status !== 'FAILED').length;

  return <div className="space-y-4 pb-8">
    <ReportsHeader completedJobsCount={completedCount} activeJobsCount={activeCount} reportPeriod={selectedMonth} onRefresh={() => void loadJobs()} isRefreshing={isRefreshing} />
    {errorMsg && (
      <div className="rounded-xl bg-rose-50 border border-rose-200 text-rose-700 px-4 py-3 text-xs font-medium flex items-center justify-between">
        <span>{errorMsg}</span>
        <button type="button" onClick={() => setErrorMsg(null)} className="font-bold hover:underline cursor-pointer">Đóng</button>
      </div>
    )}
    <ReportTemplateSelector onTriggerExport={handleTriggerExport} onTriggerAsyncExport={handleTriggerAsyncExport} isProcessing={isProcessing} />
    <div className="flex items-center justify-end gap-3 bg-white border border-slate-200 rounded-xl px-4 py-3">
      <label htmlFor="report-month" className="text-sm font-semibold text-slate-700">Tháng báo cáo</label>
      <select
        id="report-month"
        value={selectedMonth}
        onChange={(event) => setSelectedMonth(event.target.value)}
        className="border border-slate-300 rounded-lg px-3 py-1.5 text-sm font-medium text-slate-700 bg-white cursor-pointer"
      >
        {monthOptions.map((opt) => (
          <option key={opt.value} value={opt.value}>
            {opt.label}
          </option>
        ))}
      </select>
    </div>
    <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 pt-1">
      <div className="lg:col-span-8"><ReportJobsFeed jobs={jobs} onDownload={handleDownload} onRemoveJob={handleRemoveJob} /></div>
      <div className="lg:col-span-4"><ReportOverviewPanel jobs={jobs} selectedMonth={selectedMonth} /></div>
    </div>
  </div>;
};
