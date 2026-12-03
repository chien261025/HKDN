export type OutboundStatus = 'PENDING' | 'ALLOCATED' | 'PICKING' | 'DISPATCHED' | 'CANCELLED';

export interface FefoAllocation {
  id?: number;
  batchNumber: string;
  expiryDate: string;
  locationBarcode: string;
  qtyAllocated: number;
  qtyPicked?: number;
  isNearestExpiry: boolean;
}

export interface OutboundItem {
  id: string;
  productId?: number;
  sku: string;
  productName: string;
  requestedQty: number;
  allocatedQty: number;
  pickedQty: number;
  unit: string;
  unitPrice?: number;
  allocations: FefoAllocation[];
}

export interface OutboundOrder {
  partnerId?: number;
  warehouseId?: number;
  id: string;
  soCode: string;
  customerName: string;
  shippingAddress: string;
  orderDate: string;
  rawCreatedAt?: string;
  requiredDate: string;
  status: OutboundStatus;
  items: OutboundItem[];
  priority: 'NORMAL' | 'HIGH' | 'URGENT';
  lockId?: string;
  notes?: string;
  dispatchCarrier?: string;
}

export interface CustomerOption {
  code: string;
  name: string;
  address: string;
  phone: string;
}

export interface OutboundStock {
  productId: number;
  warehouseId: number;
  sku: string;
  name: string;
  unit: string;
  onHandQty: number;
  reservedQty: number;
  unavailableQty: number;
  availableQty: number;
  rtvEligibleQty?: number;
}
