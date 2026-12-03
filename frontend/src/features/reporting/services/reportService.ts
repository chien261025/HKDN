import { apiClient } from '../../../services/api';

export interface ReportJobRecord {
  id: string;
  reportName: string;
  reportMonth?: string;
  warehouseId?: number;
  status: string;
  createdAt: string;
  completedAt?: string;
  errorMessage?: string;
}

export const reportService = {
  async getJobs(month?: string): Promise<ReportJobRecord[]> {
    const response = await apiClient.get('/reports/jobs', { params: month ? { month } : undefined });
    return response.data;
  },
  async downloadJob(id: string, warehouseId?: number, month?: string): Promise<Blob> {
    const params: Record<string, any> = {};
    if (warehouseId) params.warehouseId = warehouseId;
    if (month) params.month = month;
    const response = await apiClient.get(`/reports/jobs/${id}/download`, {
      params: Object.keys(params).length > 0 ? params : undefined,
      responseType: 'blob',
      timeout: 60000,
    });
    return response.data;
  },
  async deleteJob(id: string): Promise<void> {
    await apiClient.delete(`/reports/jobs/${id}`);
  },
  async triggerAsyncExport(
    reportType: string,
    month?: string,
    warehouseId?: number
  ): Promise<{ jobId: string; status: string; reportName?: string }> {
    const response = await apiClient.post('/reports/export', {
      reportType,
      month: month || undefined,
      warehouseId: warehouseId || undefined,
    });
    return response.data?.data;
  },
  async downloadTransactionsExcel(month?: string, warehouseId?: number): Promise<Blob> {
    const params: Record<string, any> = {};
    if (month) params.month = month;
    if (warehouseId) params.warehouseId = warehouseId;
    const response = await apiClient.get('/reports/transactions/excel', { params, responseType: 'blob', timeout: 60000 });
    return response.data;
  },
  async downloadInboundExcel(month?: string, warehouseId?: number): Promise<Blob> {
    const params: Record<string, any> = {};
    if (month) params.month = month;
    if (warehouseId) params.warehouseId = warehouseId;
    const response = await apiClient.get('/reports/inbound/excel', { params, responseType: 'blob', timeout: 60000 });
    return response.data;
  },
  async downloadExpiryExcel(month?: string, warehouseId?: number): Promise<Blob> {
    const params: Record<string, any> = {};
    if (month) params.month = month;
    if (warehouseId) params.warehouseId = warehouseId;
    const response = await apiClient.get('/reports/expiry/excel', { params, responseType: 'blob', timeout: 60000 });
    return response.data;
  },
  async downloadSlottingExcel(month?: string, warehouseId?: number): Promise<Blob> {
    const params: Record<string, any> = {};
    if (month) params.month = month;
    if (warehouseId) params.warehouseId = warehouseId;
    const response = await apiClient.get('/reports/slotting/excel', { params, responseType: 'blob', timeout: 60000 });
    return response.data;
  },
  async downloadFulfillmentExcel(month?: string, warehouseId?: number): Promise<Blob> {
    const params: Record<string, any> = {};
    if (month) params.month = month;
    if (warehouseId) params.warehouseId = warehouseId;
    const response = await apiClient.get('/reports/fulfillment/excel', { params, responseType: 'blob', timeout: 60000 });
    return response.data;
  },
};
