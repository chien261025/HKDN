import { apiClient } from '../../../services/api';
import { canViewCostPrice } from '../../auth/utils/permissionUtils';
import { InboundOrder, InboundStatus, ReceiptLine } from '../types';

export const inboundService = {
  async getInboundOrders(warehouseId?: number): Promise<InboundOrder[]> {
    try {
      const res = await apiClient.get('/orders/inbound', {
        params: warehouseId ? { warehouseId } : undefined,
      });
      if (res.data?.data && Array.isArray(res.data.data)) {
        return res.data.data.map((o: any) => {
          const items = (o.items && o.items.length > 0)
            ? o.items.map((i: any) => ({
                id: String(i.id),
                productId: i.productId,
                productBatchId: i.productBatchId,
                sku: i.product?.sku || i.sku || `SKU-${i.productId}`,
                productName: i.product?.name || i.productName || `Sản phẩm #${i.productId}`,
                expectedQty: i.expectedQty || 0,
                receivedQty: i.receivedQty || 0,
                rejectedQty: i.rejectedQty,
                stockedQty: i.stockedQty,
                weightKg: i.product?.weightKg,
                storageCondition: i.product?.storageCondition,
                isExpiryManaged: i.product?.isExpiryManaged,
                overDeliveryTolerancePct: i.overDeliveryTolerancePct != null ? Number(i.overDeliveryTolerancePct) : 10,
                status: i.status,
                batchNumber: i.batchNumber || '',
                expiryDate: i.expiryDate || '',
                unitPrice: i.unitPrice != null ? Number(i.unitPrice) : (i.product?.purchasePrice != null ? Number(i.product.purchasePrice) : null),
                unit: i.product?.unit || i.unit || '',
              }))
            : [];

          const totalValue = items.reduce((sum: number, it: any) => sum + (it.expectedQty * (it.unitPrice || 0)), 0);

          return {
            id: String(o.id),
            warehouseId: o.warehouseId,
            poCode: o.orderCode || `PO-${o.id}`,
            supplierCode: o.supplier?.code || `SUP-${o.supplierId}`,
            supplierName: o.supplier?.name || `Nhà cung cấp #${o.supplierId}`,
            expectedDeliveryDate: o.expectedDate ? String(o.expectedDate) : (o.createdAt ? new Date(o.createdAt).toISOString().split('T')[0] : ''),
            createdAt: o.createdAt ? new Date(o.createdAt).toLocaleString('vi-VN') : '',
            rawCreatedAt: o.createdAt || '',
            status: (o.status || 'PENDING') as InboundStatus,
            approvedBy: o.approvedBy || '',
            notes: o.notes || '',
            items,
            totalValue,
          };
        });
      }
      return [];
    } catch (err) {
      console.warn('Backend inbound orders error:', err);
      throw err;
    }
  },

  async createInboundOrder(order: Partial<InboundOrder> & { supplierId?: number }): Promise<InboundOrder> {
    const payload = {
      orderCode: order.poCode || 'PO-' + Date.now(),
      warehouseId: order.warehouseId || 1,
      supplierId: order.supplierId,
      status: 'PENDING',
      notes: order.notes,
      expectedDate: order.expectedDeliveryDate || null,
      items: (order.items || []).map((it: any) => ({
        productId: it.productId,
        expectedQty: it.expectedQty,
        batchNumber: it.batchNumber || null,
        expiryDate: it.expiryDate || null,
        unitPrice: canViewCostPrice() && it.unitPrice != null ? Number(it.unitPrice) : undefined,
      })),
    };
    const res = await apiClient.post('/orders/inbound', payload);
    const saved = res.data?.data;
    if (!saved?.id) throw new Error('Backend did not return a saved inbound order');
    const items = (saved.items || []).map((item: any) => ({
      id: String(item.id),
      productId: item.productId,
      productBatchId: item.productBatchId,
      sku: item.product?.sku || `SKU-${item.productId}`,
      productName: item.product?.name || `Sản phẩm #${item.productId}`,
      expectedQty: item.expectedQty,
      receivedQty: item.receivedQty || 0,
      stockedQty: 0,
      batchNumber: item.batchNumber,
      status: item.status,
      unitPrice: item.unitPrice != null ? Number(item.unitPrice) : null,
      expiryDate: item.expiryDate,
      unit: item.product?.unit || '',
    }));
    return {
      id: String(saved.id),
      poCode: saved.orderCode,
      supplierCode: order.supplierCode!,
      supplierName: order.supplierName!,
      expectedDeliveryDate: saved.expectedDate ? String(saved.expectedDate) : (order.expectedDeliveryDate || ''),
      createdAt: new Date().toLocaleString('vi-VN'),
      status: 'PENDING',
      items,
      totalValue: items.reduce((sum: number, it: any) => sum + (it.expectedQty * (it.unitPrice || 0)), 0),
      notes: order.notes,
      approvedBy: order.approvedBy || '',
    };
  },

  async receiveOrder(id: string, lines: ReceiptLine[], notes?: string): Promise<void> {
    await apiClient.put(`/orders/inbound/${id}/receive`, {
      items: lines.map(line => ({ ...line, id: Number(line.id), expiryDate: line.expiryDate || null })),
      notes: notes || undefined,
    });
  },

  async suggestLocation(warehouseId: number, preferredZone: string, totalWeightKg: number, excludeLocationIds?: number[]) {
    try {
      const res = await apiClient.post('/orders/inbound/suggest-location', {
        warehouseId,
        preferredZone,
        totalWeightKg,
        excludeLocationIds: excludeLocationIds && excludeLocationIds.length > 0 ? excludeLocationIds : undefined,
      });
      return res.data?.data;
    } catch (err) {
      console.warn('Could not call suggest-location API:', err);
      return null;
    }
  },

  async executePutaway(payload: {
    orderId: number;
    orderItemId: number;
    productId: number;
    locationId: number;
    quantity: number;
    expectedStockedQty: number;
    batchNumber?: string;
    expiryDate?: string;
  }): Promise<void> {
    await apiClient.post('/orders/inbound/putaway', payload);
  },

  async closeOrder(orderId: string | number, reason: string = 'Vượt sức chứa kho / Đặt nhầm'): Promise<void> {
    await apiClient.put(`/orders/inbound/${orderId}/close?reason=${encodeURIComponent(reason)}`);
  },
};
