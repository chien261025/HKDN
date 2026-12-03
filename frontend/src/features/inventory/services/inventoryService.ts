import { apiClient } from '../../../services/api';
import { StockItem, LedgerEntryData } from '../types';
import { OutboundStock } from '../../outbound/types';

export interface SafetyStockAlert {
  warehouseId?: number;
  warehouseName?: string;
  productId: number;
  sku: string;
  barcode: string;
  productName: string;
  categoryName: string;
  unit: string;
  currentOnHand: number;
  currentReserved: number;
  currentAvailable: number;
  safetyStock: number;
  reorderPoint: number;
  suggestedReorderQty: number;
  alertLevel: 'CRITICAL' | 'WARNING' | 'OUT_OF_STOCK' | 'NORMAL';
  message: string;
}

export interface ExpiringBatchAlert {
  warehouseId?: number;
  warehouseName?: string;
  productId: number;
  sku: string;
  productName: string;
  categoryName: string;
  unit: string;
  batchId: number;
  batchNumber: string;
  batchStatus?: string;
  manufactureDate?: string;
  expiryDate: string;
  daysRemaining: number;
  locationId: number;
  locationBarcode: string;
  onHandQty: number;
  reservedQty: number;
  availableQty: number;
  alertLevel: 'EXPIRED' | 'CRITICAL' | 'WARNING';
  message: string;
}

export interface SlowMovingStockAlert {
  warehouseId?: number;
  warehouseName?: string;
  productId: number;
  sku: string;
  productName: string;
  categoryName: string;
  unit: string;
  batchId: number;
  batchNumber: string;
  locationId: number;
  locationBarcode: string;
  onHandQty: number;
  availableQty: number;
  purchasePrice?: number;
  holdingValue?: number;
  daysInStock: number;
  lastMovementDate?: string;
  alertLevel: 'DEAD_STOCK' | 'SLOW_MOVING';
  message: string;
  suggestedAction: string;
}

export const inventoryService = {
  async getClosingBalances(warehouseId?: number, includeUnavailable = false): Promise<OutboundStock[]> {
    const params: Record<string, any> = {};
    if (warehouseId) params.warehouseId = warehouseId;
    if (includeUnavailable) params.includeUnavailable = true;
    const res = await apiClient.get('/inventory/closing-balances', {
      params: Object.keys(params).length > 0 ? params : undefined,
    });
    return res.data?.data || [];
  },

  async getInventoryBalances(warehouseId?: number): Promise<StockItem[]> {
    try {
      const res = await apiClient.get('/inventory', {
        params: warehouseId ? { warehouseId } : undefined,
      });
      if (res.data?.data && Array.isArray(res.data.data)) {
        return res.data.data.map((inv: any) => {
          const whId = inv.warehouseId || 0;
          const whName = inv.warehouseName || (whId ? `Kho #${whId}` : '');

          // Tính tuổi tồn kho từ dữ liệu thực tế nếu có
          let daysInStock = 0;
          if (inv.daysInStock != null) {
            daysInStock = Number(inv.daysInStock);
          } else if (inv.manufactureDate) {
            const mfg = new Date(inv.manufactureDate).getTime();
            daysInStock = Math.max(0, Math.floor((Date.now() - mfg) / (1000 * 60 * 60 * 24)));
          } else if (inv.lastUpdatedAt) {
            const upd = new Date(inv.lastUpdatedAt).getTime();
            daysInStock = Math.max(0, Math.floor((Date.now() - upd) / (1000 * 60 * 60 * 24)));
          }

          let agingCategory: '<30' | '30-90' | '90-180' | '>180' = '<30';
          if (daysInStock > 180) agingCategory = '>180';
          else if (daysInStock >= 90) agingCategory = '90-180';
          else if (daysInStock >= 30) agingCategory = '30-90';
          else agingCategory = '<30';

          return {
            id: inv.id,
            productId: inv.productId,
            warehouseId: whId,
            warehouseName: whName,
            locationId: inv.locationId,
            batchId: inv.batchId,
            sku: inv.sku || `SKU-${inv.productId}`,
            barcode: inv.barcode || '',
            categoryName: inv.categoryName || '',
            name: inv.productName || `Sản phẩm #${inv.productId}`,
            unit: inv.unit || 'Cái',
            storageCondition: inv.storageCondition || 'AMBIENT',
            locationBarcode: inv.locationBarcode || `LOC-${inv.locationId}`,
            batchNumber: inv.batchNumber || `BATCH-${inv.batchId}`,
            batchStatus: inv.batchStatus || 'ACTIVE',
            quarantineReason: inv.quarantineReason || undefined,
            manufactureDate: inv.manufactureDate || undefined,
            expiryDate: inv.expiryDate || 'N/A',
            onHandQty: inv.onHandQty ?? 0,
            reservedQty: inv.reservedQty ?? 0,
            unavailableQty: inv.unavailableQty ?? 0,
            availableQty: inv.isExpired ? 0 : (inv.availableQty != null ? inv.availableQty : Math.max(0, (inv.onHandQty ?? 0) - (inv.reservedQty ?? 0) - (inv.unavailableQty ?? 0))),
            isExpiringSoon: Boolean(inv.isExpiringSoon),
            isExpired: Boolean(inv.isExpired),
            expiryStatus: inv.expiryStatus || (inv.isExpired ? 'EXPIRED' : inv.isExpiringSoon ? 'EXPIRING_SOON' : 'VALID'),
            daysRemaining: inv.daysRemaining,
            daysInStock,
            agingCategory,
          };
        });
      }
      return [];
    } catch (err) {
      console.warn('Backend inventory balances error:', err);
      throw err;
    }
  },

  async getSafetyStockAlerts(warehouseId?: number): Promise<SafetyStockAlert[]> {
    const res = await apiClient.get('/inventory/alerts/safety-stock', {
      params: warehouseId ? { warehouseId } : undefined,
    });
    return res.data?.data || [];
  },

  async getExpiringBatchAlerts(warehouseId?: number): Promise<ExpiringBatchAlert[]> {
    const res = await apiClient.get('/inventory/alerts/expiring', {
      params: warehouseId ? { warehouseId } : undefined,
    });
    return res.data?.data || [];
  },

  async getSlowMovingStockAlerts(warehouseId?: number): Promise<SlowMovingStockAlert[]> {
    const res = await apiClient.get('/inventory/alerts/slow-moving', {
      params: warehouseId ? { warehouseId } : undefined,
    });
    return res.data?.data || [];
  },

  async quarantineBatch(batchId: number, reason?: string): Promise<boolean> {
    try {
      const res = await apiClient.put(`/inventory/batches/${batchId}/quarantine`, null, {
        params: reason ? { reason } : undefined,
      });
      return res.data?.success ?? true;
    } catch (err) {
      console.error('Error quarantining batch:', err);
      throw err;
    }
  },

  async reserveStock(
    productId: number,
    locationId: number,
    batchId: number,
    requestedQty: number,
    details?: { referenceCode?: string; reason?: string }
  ) {
    const res = await apiClient.post('/inventory/reserve', {
      productId,
      locationId,
      batchId,
      requestedQty,
      referenceCode: details?.referenceCode,
      reason: details?.reason,
    });
    return res.data?.data;
  },

  async releaseStock(
    productId: number,
    locationId: number,
    batchId: number,
    requestedQty: number,
    reason?: string
  ) {
    const res = await apiClient.post('/inventory/release', {
      productId,
      locationId,
      batchId,
      requestedQty,
      reason: reason || 'Giải phóng giữ chỗ thủ công',
    });
    return res.data?.data;
  },

  async getRecentLedger(params?: {
    warehouseId?: number;
    productId?: number;
    locationId?: number;
    batchId?: number;
    transactionType?: string;
    limit?: number;
  }): Promise<LedgerEntryData[]> {
    try {
      const res = await apiClient.get('/inventory/ledger', { params });
      if (res.data?.data && Array.isArray(res.data.data) && res.data.data.length > 0) {
        return res.data.data.map((l: any) => ({
          id: String(l.id),
          warehouseId: l.warehouseId,
          transactionType: (l.transactionType || 'OUTBOUND') as any,
          referenceCode: l.referenceCode || `TX-${l.id}`,
          locationBarcode: l.locationBarcode || `LOC-${l.locationId}`,
          productSku: l.productSku || `SKU-${l.productId}`,
          productName: l.productName || `Sản phẩm #${l.productId}`,
          unit: l.unit || 'SP',
          batchNumber: l.batchNumber || `BATCH-${l.batchId}`,
          expiryDate: l.expiryDate || '',
          qtyChange: l.qtyChange ?? 0,
          balanceBefore: l.balanceBefore != null ? l.balanceBefore : ((l.balanceAfter || 0) - (l.qtyChange || 0)),
          balanceAfter: l.balanceAfter ?? 0,
          performedBy: l.performedByName || (l.performedBy ? `Nhân viên #${l.performedBy}` : 'Hệ thống'),
          notes: l.notes || '',
          timestamp: l.createdAt ? new Date(l.createdAt).toLocaleString('vi-VN') : new Date().toLocaleString('vi-VN'),
          hashSignature: l.hashSignature || undefined,
        }));
      }
      return [];
    } catch (err) {
      console.warn('Backend stock ledger not reachable:', err);
      throw err;
    }
  },

  async getLedgerByReference(referenceCode: string): Promise<LedgerEntryData[]> {
    try {
      const res = await apiClient.get(`/inventory/ledger/reference/${encodeURIComponent(referenceCode)}`);
      if (res.data?.data && Array.isArray(res.data.data)) {
        return res.data.data.map((l: any) => ({
          id: String(l.id),
          warehouseId: l.warehouseId,
          transactionType: (l.transactionType || 'TRANSFER') as any,
          referenceCode: l.referenceCode,
          locationBarcode: l.locationBarcode || `LOC-${l.locationId}`,
          productSku: l.productSku || `SKU-${l.productId}`,
          productName: l.productName || `Sản phẩm #${l.productId}`,
          unit: l.unit || 'SP',
          batchNumber: l.batchNumber || `BATCH-${l.batchId}`,
          expiryDate: l.expiryDate || '',
          qtyChange: l.qtyChange ?? 0,
          balanceBefore: l.balanceBefore != null ? l.balanceBefore : ((l.balanceAfter || 0) - (l.qtyChange || 0)),
          balanceAfter: l.balanceAfter ?? 0,
          performedBy: l.performedByName || 'Hệ thống',
          notes: l.notes || '',
          timestamp: l.createdAt ? new Date(l.createdAt).toLocaleString('vi-VN') : new Date().toLocaleString('vi-VN'),
          hashSignature: l.hashSignature || undefined,
        }));
      }
      return [];
    } catch (err) {
      console.warn('Backend getLedgerByReference error:', err);
      return [];
    }
  },

  async transferStock(payload: import('../types').CreateStockTransferPayload): Promise<import('../types').StockTransferDto> {
    const res = await apiClient.post('/inventory/transfers', payload);
    return res.data?.data;
  },

  async getStockTransfers(warehouseId?: number): Promise<import('../types').StockTransferDto[]> {
    try {
      const res = await apiClient.get('/inventory/transfers', {
        params: warehouseId ? { warehouseId } : undefined,
      });
      return res.data?.data || [];
    } catch (err) {
      console.warn('Backend stock transfers not reachable:', err);
      return [];
    }
  },
};
