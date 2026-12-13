export type ZoneType = 'ZONE_A' | 'ZONE_B' | 'ZONE_C' | 'ZONE_QUA' | 'ALL';

export interface BinLocation {
  id: number;
  warehouseId?: number;
  warehouseCode?: string;
  zone: ZoneType;
  zoneName: string;
  aisle: string;
  rack: string;
  shelf: string;
  binNumber: string;
  barcode: string;
  maxWeight: number;
  currentWeight: number;
  status: 'EMPTY' | 'OCCUPIED' | 'RESERVED' | 'EXPIRING';
  isActive?: boolean;
  productId?: number;
  batchId?: number;
  productName?: string;
  sku?: string;
  unit?: string;
  batchCount?: number;
  qty?: number;
  onHandQty?: number;
  reservedQty?: number;
  availableQty?: number;
  isExpired?: boolean;
  batch?: string;
  expiry?: string;
  temperature?: string;
}

export type WarehouseRegion = 'NORTH' | 'CENTRAL_VN' | 'SOUTH' | 'MEKONG';
export type WarehouseType = 'CENTRAL' | 'DISTRIBUTION' | 'HUB' | 'COLD_STORAGE';

export interface WarehouseItem {
  id: string | number;
  code: string;
  name: string;
  shortName?: string;
  address?: string;
  contactPhone?: string;
  type?: WarehouseType;
  warehouseType?: WarehouseType;
  region?: WarehouseRegion;
  managerId?: string | number;
  managerUsername?: string;
  managerName?: string;
  managerPhone?: string;
  capacityPallets?: number;
  currentOccupancy?: number;
  totalZones?: number;
  zonesList?: string[];
  areaM2?: number;
  dockCount?: number;
  temperatureRange?: string;
  trustedIps?: string;
  isActive: boolean;
  createdAt?: string;
  // Chỉ số cấu trúc & sức chứa ô kệ thực tế từ /masterdata/locations/warehouse-stats
  structureReady?: boolean;
  totalBins?: number;
  quarantineBins?: number;
  commercialTotalBins?: number;
  commercialActiveBins?: number;
  occupiedCommercialBins?: number;
  emptyCommercialBins?: number;
  inactiveBins?: number;
  utilizationRatePct?: number;
  currentStoredWeightKg?: number;
  totalCommercialWeightCapacityKg?: number;
  weightUtilizationPct?: number;
}

export interface WarehouseStructureStats {
  warehouseId: number;
  warehouseCode: string;
  totalZones: number;
  zonesList: string[];
  totalBins: number;
  quarantineBins: number;
  commercialTotalBins: number;
  commercialActiveBins: number;
  occupiedCommercialBins: number;
  emptyCommercialBins: number;
  inactiveBins: number;
  utilizationRatePct: number;
  currentStoredWeightKg: number;
  totalCommercialWeightCapacityKg: number;
  weightUtilizationPct: number;
  structureReady: boolean;
}

export interface CreateLocationPayload {
  warehouseId: number;
  zoneCode: ZoneType;
  aisle: string;
  rack: string;
  shelf: string;
  bin: string;
  maxWeightKg: number;
  binBarcode?: string;
  isActive?: boolean;
}

export interface BatchLocationPayload {
  warehouseId: number;
  zoneCode: ZoneType;
  aisleCount: number;
  startAisleIndex: number;
  racksPerAisle: number;
  startRackIndex: number;
  shelvesPerRack: number;
  binsPerShelf: number;
  maxWeightKg: number;
  skipDuplicates?: boolean;
}

export interface BatchLocationPreview {
  warehouseId: number;
  warehouseCode: string;
  zoneCode: string;
  totalRacks: number;
  totalRequested: number;
  newCount: number;
  duplicateCount: number;
  suggestedNextAisle: number;
  sampleBarcodes: string[];
  duplicateBarcodes: string[];
}

export interface UpdateLocationPayload {
  zoneCode?: ZoneType;
  maxWeightKg?: number;
  isActive?: boolean;
}
