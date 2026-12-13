import { apiClient } from '../../../services/api';
import { WarehouseItem } from '../types';

const STORAGE_KEY = 'smart_wms_warehouses_list_v2';

export const cleanWarehouseString = (str: string = ''): string => {
  return str || '';
};

let liveWarehouseCache: WarehouseItem[] = [];

const enrichWarehouseData = (base: any, occupancyRows: any[] = []): WarehouseItem => {
  const code = base.code || '';
  const cleanName = cleanWarehouseString(base.name || '');
  const cleanAddr = cleanWarehouseString(base.address || '');

  const whLocs = occupancyRows.filter(
    (l: any) => l.warehouseId === base.id || (code && l.warehouseCode === code)
  );
  const activeBins = whLocs.filter((l: any) => l.isActive !== false);
  const occupiedBins = activeBins.filter(
    (l: any) => l.status && l.status !== 'EMPTY' && (l.onHandQty || 0) > 0
  );
  const distinctZones = Array.from(new Set(activeBins.map((l: any) => l.zoneName || l.zone).filter(Boolean)));

  const capacityPallets =
    base.capacityPallets !== undefined && base.capacityPallets !== null
      ? Number(base.capacityPallets)
      : activeBins.length;
  const currentOccupancy =
    base.currentOccupancy !== undefined && base.currentOccupancy !== null
      ? Number(base.currentOccupancy)
      : occupiedBins.length;

  return {
    id: base.id,
    code,
    name: cleanName,
    shortName: base.shortName || (cleanName.includes('-') ? cleanName.split('-')[0].trim() : cleanName),
    address: cleanAddr,
    contactPhone: base.contactPhone || '',
    type: (base.warehouseType || base.type || 'DISTRIBUTION') as any,
    warehouseType: (base.warehouseType || base.type || 'DISTRIBUTION') as any,
    region: (base.region || 'SOUTH') as any,
    managerId: base.managerId,
    managerUsername: base.managerUsername,
    managerName: base.managerName || '',
    managerPhone: base.managerPhone || base.contactPhone || '',
    capacityPallets,
    currentOccupancy,
    areaM2: base.areaM2,
    dockCount: base.dockCount,
    totalZones: base.totalZones || distinctZones.length,
    temperatureRange:
      base.temperatureRange || (activeBins.some((b: any) => b.zone === 'ZONE_B') ? 'Kho thường & Kho mát (2°C - 8°C)' : ''),
    zonesList: base.zonesList || (distinctZones.length > 0 ? distinctZones : []),
    trustedIps: base.trustedIps || '',
    isActive: base.isActive !== false,
    createdAt: base.createdAt,
  };
};

export const warehouseService = {
  async getWarehouses(): Promise<WarehouseItem[]> {
    const [whRes, occRes, statsRes] = await Promise.all([
      apiClient.get('/masterdata/warehouses'),
      apiClient.get('/masterdata/locations/occupancy').catch(() => ({ data: { data: [] } })),
      apiClient.get('/masterdata/locations/warehouse-stats').catch(() => ({ data: { data: [] } })),
    ]);

    const rawList = Array.isArray(whRes.data?.data) ? whRes.data.data : [];
    const occRows = Array.isArray(occRes.data?.data) ? occRes.data.data : [];
    const statsRows = Array.isArray(statsRes.data?.data) ? statsRes.data.data : [];
    const statsByWhId = new Map<number, any>(
      statsRows.map((s: any) => [Number(s.warehouseId), s])
    );

    const liveList: WarehouseItem[] = rawList.map((w: any) => {
      const enriched = enrichWarehouseData(w, occRows);
      const st = statsByWhId.get(Number(w.id));
      if (!st) return enriched;
      return {
        ...enriched,
        warehouseType: (w.warehouseType || enriched.type || 'DISTRIBUTION') as any,
        type: (w.warehouseType || enriched.type || 'DISTRIBUTION') as any,
        region: (w.region || enriched.region || 'SOUTH') as any,
        totalZones: st.totalZones ?? enriched.totalZones,
        zonesList: Array.isArray(st.zonesList) ? st.zonesList : enriched.zonesList,
        capacityPallets: st.commercialActiveBins ?? enriched.capacityPallets,
        currentOccupancy: st.occupiedCommercialBins ?? enriched.currentOccupancy,
        structureReady: Boolean(st.structureReady),
        totalBins: st.totalBins ?? 0,
        quarantineBins: st.quarantineBins ?? 0,
        commercialTotalBins: st.commercialTotalBins ?? 0,
        commercialActiveBins: st.commercialActiveBins ?? 0,
        occupiedCommercialBins: st.occupiedCommercialBins ?? 0,
        emptyCommercialBins: st.emptyCommercialBins ?? 0,
        inactiveBins: st.inactiveBins ?? 0,
        utilizationRatePct: st.utilizationRatePct ?? 0,
        currentStoredWeightKg: st.currentStoredWeightKg ?? 0,
        totalCommercialWeightCapacityKg: st.totalCommercialWeightCapacityKg ?? 0,
        weightUtilizationPct: st.weightUtilizationPct ?? 0,
      };
    });

    liveWarehouseCache = liveList;
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(liveList));
    } catch {}
    return liveList;
  },

  async createWarehouse(item: Partial<WarehouseItem>): Promise<WarehouseItem> {
    const res = await apiClient.post('/masterdata/warehouses', {
      code: item.code,
      name: item.name,
      address: item.address,
      contactPhone: item.contactPhone,
      warehouseType: item.warehouseType || item.type || 'DISTRIBUTION',
      region: item.region || 'SOUTH',
      trustedIps: item.trustedIps,
      managerId: item.managerId ? Number(item.managerId) : undefined,
    });
    const created = enrichWarehouseData(res.data?.data || item);
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return created;
  },

  async updateWarehouse(id: string | number, item: Partial<WarehouseItem>): Promise<WarehouseItem> {
    const res = await apiClient.put(`/masterdata/warehouses/${id}`, {
      ...item,
      warehouseType: item.warehouseType || item.type,
      managerId: item.managerId ? Number(item.managerId) : undefined,
    });
    const updated = enrichWarehouseData(res.data?.data || { ...item, id });
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
    return updated;
  },

  async deleteWarehouse(id: string | number): Promise<void> {
    await apiClient.patch(`/masterdata/warehouses/${id}/status`, { isActive: false });
    window.dispatchEvent(new CustomEvent('smart_wms_warehouses_updated'));
  },

  getActiveWarehouseId(): string {
    return localStorage.getItem('smart_wms_active_warehouse') || 'ALL';
  },

  setActiveWarehouseId(id: string): void {
    localStorage.setItem('smart_wms_active_warehouse', id);
    window.dispatchEvent(new CustomEvent('smart_wms_warehouse_changed', { detail: id }));
  },
};

const readCachedWarehouses = (): WarehouseItem[] => {
  if (liveWarehouseCache.length > 0) return liveWarehouseCache;
  try {
    const cached = localStorage.getItem(STORAGE_KEY);
    if (cached) {
      const list = JSON.parse(cached);
      if (Array.isArray(list)) return list;
    }
  } catch {}
  return [];
};

export const getWarehouseDisplayName = (warehouseId?: number | string | null): string => {
  if (!warehouseId || warehouseId === 'ALL') return 'Toàn bộ chi nhánh kho';
  const idStr = String(warehouseId);
  const idNum = Number(warehouseId) || (idStr.match(/\d+/) ? parseInt(idStr.match(/\d+/)![0], 10) : null);
  const match = readCachedWarehouses().find(
    (w) => (idNum !== null && Number(w.id) === idNum) || w.code === idStr || String(w.id) === idStr
  );
  return match?.name || `Kho #${warehouseId}`;
};

export const getWarehouseDisplayAddress = (warehouseId?: number | string | null): string => {
  if (!warehouseId) return '';
  const idStr = String(warehouseId);
  const idNum = Number(warehouseId);
  const match = readCachedWarehouses().find((w) => Number(w.id) === idNum || w.code === idStr);
  return match?.address || '';
};

export const filterWarehousesForCurrentUser = (list: WarehouseItem[]): WarehouseItem[] => {
  return list;
};
