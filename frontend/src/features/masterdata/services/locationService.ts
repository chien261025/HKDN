import { apiClient } from '../../../services/api';
import { BinLocation } from '../types';

let memoryLocationsCache: BinLocation[] = [];

export const locationService = {
  async getLocations(): Promise<BinLocation[]> {
    try {
      const res = await apiClient.get('/masterdata/locations/occupancy');
      if (res.data?.data && Array.isArray(res.data.data) && res.data.data.length > 0) {
        const mapped = res.data.data.map((l: any) => {
          const whCode = l.warehouseCode || (l.barcode && l.barcode.includes('-') ? l.barcode.split('-')[0] : '');
          const whId = l.warehouseId;
          return {
            id: l.id,
            warehouseId: whId,
            warehouseCode: whCode,
            zone: l.zone,
            zoneName: l.zoneName,
            aisle: l.aisle || 'A01',
            rack: l.rack || 'R01',
            shelf: l.shelf || 'S01',
            binNumber: l.binNumber || 'B01',
            barcode: l.barcode,
            maxWeight: Number(l.maxWeight) || 1000,
            currentWeight: Number(l.currentWeight) || 0,
            status: l.status || 'EMPTY',
            isActive: l.isActive !== false,
            productId: l.productId || undefined,
            batchId: l.batchId || undefined,
            productName: l.productName || undefined,
            sku: l.sku || undefined,
            qty: l.qty || undefined,
            onHandQty: l.onHandQty != null ? Number(l.onHandQty) : (l.qty ? Number(l.qty) : undefined),
            reservedQty: l.reservedQty != null ? Number(l.reservedQty) : 0,
            availableQty: l.availableQty != null ? Number(l.availableQty) : (l.qty ? Number(l.qty) : 0),
            isExpired: Boolean(l.isExpired),
            batch: l.batch || undefined,
            expiry: l.expiry || undefined,
            temperature: l.temperature || '—',
          };
        });
        memoryLocationsCache = mapped;
        return mapped;
      }
    } catch (err) {
      console.warn('Backend locations occupancy error, using in-memory snapshot:', err);
    }

    if (memoryLocationsCache.length > 0) {
      return memoryLocationsCache;
    }

    return [];
  },

  async updateLocationStatus(id: number, isActive: boolean): Promise<boolean> {
    const res = await apiClient.patch(`/masterdata/locations/${id}/status`, null, {
      params: { isActive },
    });
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể cập nhật trạng thái ô kệ');
    }
    memoryLocationsCache = memoryLocationsCache.map((l) =>
      l.id === id ? { ...l, isActive } : l
    );
    window.dispatchEvent(
      new CustomEvent('smart_wms_bin_status_changed', {
        detail: { id, isActive, locked: !isActive },
      })
    );
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return true;
  },

  async getWarehouseStats(warehouseId?: number): Promise<any[]> {
    const res = await apiClient.get('/masterdata/locations/warehouse-stats', {
      params: warehouseId ? { warehouseId } : undefined,
    });
    return Array.isArray(res.data?.data) ? res.data.data : [];
  },

  async createLocation(payload: {
    warehouseId: number;
    zoneCode: string;
    aisle: string;
    rack: string;
    shelf: string;
    bin: string;
    maxWeightKg: number;
    binBarcode?: string;
    isActive?: boolean;
  }): Promise<any> {
    const res = await apiClient.post('/masterdata/locations', payload);
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể tạo ô kệ mới');
    }
    memoryLocationsCache = [];
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return res.data.data;
  },

  async previewBatchLocations(payload: {
    warehouseId: number;
    zoneCode: string;
    aisleCount: number;
    startAisleIndex: number;
    racksPerAisle: number;
    startRackIndex: number;
    shelvesPerRack: number;
    binsPerShelf: number;
    maxWeightKg: number;
    skipDuplicates?: boolean;
  }): Promise<any> {
    const res = await apiClient.post('/masterdata/locations/batch/preview', payload);
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể xem trước cấu trúc kho');
    }
    return res.data.data;
  },

  async createBatchLocations(payload: {
    warehouseId: number;
    zoneCode: string;
    aisleCount: number;
    startAisleIndex: number;
    racksPerAisle: number;
    startRackIndex: number;
    shelvesPerRack: number;
    binsPerShelf: number;
    maxWeightKg: number;
    skipDuplicates?: boolean;
  }): Promise<any[]> {
    const res = await apiClient.post('/masterdata/locations/batch', payload);
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể tạo hàng loạt ô kệ');
    }
    memoryLocationsCache = [];
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return Array.isArray(res.data?.data) ? res.data.data : [];
  },

  async updateLocation(
    id: number,
    payload: { zoneCode?: string; maxWeightKg?: number; isActive?: boolean }
  ): Promise<any> {
    const res = await apiClient.put(`/masterdata/locations/${id}`, payload);
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể cập nhật ô kệ');
    }
    memoryLocationsCache = [];
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return res.data.data;
  },

  async deleteLocation(id: number): Promise<void> {
    const res = await apiClient.delete(`/masterdata/locations/${id}`);
    if (!res.data?.success) {
      throw new Error(res.data?.message || 'Không thể xóa ô kệ');
    }
    memoryLocationsCache = memoryLocationsCache.filter((l) => l.id !== id);
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
  },
};
