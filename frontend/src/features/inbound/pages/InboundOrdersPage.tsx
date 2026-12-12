import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { InboundHeader, InboundFilterStatus } from '../components/InboundHeader';
import { InboundOrderList } from '../components/InboundOrderList';
import { CreatePoModal } from '../components/CreatePoModal';
import { InboundDetailModal } from '../components/InboundDetailModal';
import { ReceiveQcModal } from '../components/ReceiveQcModal';
import { PutawayExecutionModal } from '../components/PutawayExecutionModal';
import { InboundVoucherModal } from '../components/InboundVoucherModal';
import { InboundOrder, ReceiptLine } from '../types';
import { inboundService } from '../services/inboundService';
import { warehouseService } from '../../masterdata/services/warehouseService';
import { hasPermission } from '../../auth/utils/permissionUtils';

export const InboundOrdersPage: React.FC = () => {
  const [orders, setOrders] = useState<InboundOrder[]>([]);
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);
  const [selectedOrder, setSelectedOrder] = useState<InboundOrder | null>(null);
  const [receivingOrder, setReceivingOrder] = useState<InboundOrder | null>(null);
  const [putawayOrder, setPutawayOrder] = useState<InboundOrder | null>(null);
  const [voucherOrder, setVoucherOrder] = useState<InboundOrder | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busyOrderId, setBusyOrderId] = useState<string | null>(null);

  const [searchParams] = useSearchParams();
  const urlPoCode = searchParams.get('poCode');

  useEffect(() => {
    if (searchParams.get('create') === 'true' && hasPermission('PO_CREATE')) {
      setIsCreateModalOpen(true);
    }
  }, [searchParams]);

  useEffect(() => {
    if (urlPoCode && orders.length > 0) {
      const match = orders.find(
        (o) => o.poCode === urlPoCode || o.id === urlPoCode || o.poCode.includes(urlPoCode)
      );
      if (match) {
        if (match.status === 'RECEIVED') {
          setPutawayOrder(match);
        } else {
          setSelectedOrder(match);
        }
      }
    }
  }, [urlPoCode, orders]);

  // Bộ lọc trạng thái đồng bộ giữa KPI Cards và danh sách đơn PO
  const [activeStatus, setActiveStatus] = useState<InboundFilterStatus>('ALL');

  // Bộ lọc kho đồng bộ (tra cứu theo danh sách kho thực tế, hỗ trợ kho id >= 100)
  const [warehouses, setWarehouses] = useState<{ id: number; code: string; name: string }[]>([]);
  const [selectedWarehouse, setSelectedWarehouse] = useState<string>(() => {
    return warehouseService.getActiveWarehouseId() || 'ALL';
  });

  const getTargetWhId = (whStr?: string | number): number | undefined => {
    if (!whStr || whStr === 'ALL') return undefined;
    const s = String(whStr).trim();
    const matched = warehouses.find((w) => w.code === s || String(w.id) === s);
    if (matched) return Number(matched.id);
    const match = s.match(/\d+/);
    return match ? parseInt(match[0], 10) : undefined;
  };

  const loadOrders = async () => {
    try {
      // Tải toàn bộ đơn hàng để phục vụ tra cứu tức thì và tìm kiếm đa kho
      const data = await inboundService.getInboundOrders();
      setOrders(data);
    } catch {
      setError('Không tải được danh sách đơn nhập kho từ backend.');
    }
  };

  useEffect(() => {
    const activeWh = warehouseService.getActiveWarehouseId() || 'ALL';
    setSelectedWarehouse(activeWh);
    warehouseService.getWarehouses().then((list) => {
      if (list && list.length > 0) {
        setWarehouses(list.map((w) => ({ id: Number(w.id), code: w.code, name: w.name })));
      }
    }).catch(() => {});
    loadOrders();

    const handleWhChange = (e: any) => {
      const newWh = e.detail || warehouseService.getActiveWarehouseId() || 'ALL';
      setSelectedWarehouse(newWh);
    };

    window.addEventListener('smart_wms_warehouse_changed', handleWhChange);
    return () => {
      window.removeEventListener('smart_wms_warehouse_changed', handleWhChange);
    };
  }, []);

  const handleWarehouseChange = (whIdStr: string) => {
    setSelectedWarehouse(whIdStr);
    warehouseService.setActiveWarehouseId(whIdStr);
  };

  const targetWhId = getTargetWhId(selectedWarehouse);
  const warehouseOrders = React.useMemo(() => {
    if (!targetWhId) return orders;
    return orders.filter((o) => o.warehouseId === targetWhId);
  }, [orders, targetWhId]);

  const handleCreateOrder = async (newOrder: InboundOrder) => {
    try {
      setError(null);
      await inboundService.createInboundOrder(newOrder);
      await loadOrders();
    } catch (err: any) {
      setError(err.response?.data?.message || err.message || 'Không thể tạo đơn nhập kho');
      throw err;
    }
  };

  const handleConfirmReceive = async (
    orderId: string,
    itemUpdates: ReceiptLine[],
    notes?: string
  ) => {
    setBusyOrderId(orderId);
    setError(null);
    try {
      await inboundService.receiveOrder(orderId, itemUpdates, notes);
      await loadOrders();
    } catch (err: any) {
      setError(err.response?.data?.message || err.message || 'Lỗi khi tiếp nhận đơn hàng');
      throw err;
    } finally {
      setBusyOrderId(null);
    }
  };

  const handleConfirmPutaway = async (
    orderId: string,
    assign: {
      orderItemId: number;
      productId: number;
      locationId: number;
      quantity: number;
      expectedStockedQty: number;
      batchNumber?: string;
      expiryDate?: string;
    }
  ) => {
    setBusyOrderId(orderId);
    setError(null);
    try {
      await inboundService.executePutaway({ orderId: Number(orderId), ...assign });
      await loadOrders();
    } catch (err: any) {
      setError(err.response?.data?.message || err.message || 'Lỗi khi cất hàng lên kệ');
      throw err;
    } finally {
      setBusyOrderId(null);
    }
  };

  const handleCloseOrder = async (order: InboundOrder) => {
    const isPartial = order.status === 'PARTIALLY_STOCKED';
    const isPending = order.status === 'PENDING';
    const confirmed = window.confirm(
      isPartial
        ? `Xác nhận ĐÓNG NON PO ${order.poCode}? Toàn bộ số lượng còn thiếu sẽ bị hủy bỏ và không thể tiếp nhận thêm.`
        : isPending
          ? `Xác nhận HỦY ĐƠN NHẬP ${order.poCode}? Đơn đang chờ tiếp nhận sẽ chuyển sang trạng thái Đã hủy (CANCELLED).`
          : `Xác nhận đóng đơn ${order.poCode}?`
    );
    if (!confirmed) return;
    setBusyOrderId(order.id);
    try {
      await inboundService.closeOrder(
        order.id,
        isPartial
          ? 'Đóng đơn sớm: Nhà cung cấp không giao bù phần thiếu'
          : isPending
            ? 'Hủy đơn nhập PO trước khi tiếp nhận'
            : 'Đóng đơn nhập kho'
      );
      await loadOrders();
    } catch (err: any) {
      setError(err.response?.data?.message || err.message || 'Lỗi khi đóng đơn');
    } finally {
      setBusyOrderId(null);
    }
  };

  return (
    <div className="space-y-4 pb-8">
      {error && (
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700">
          {error}
        </div>
      )}

      {/* Header with Interactive KPI Filter Cards & Synchronized Warehouse Selector */}
      <InboundHeader
        orders={warehouseOrders}
        selectedWarehouse={selectedWarehouse}
        activeStatus={activeStatus}
        onStatusChange={(status) => setActiveStatus(status)}
        onWarehouseChange={handleWarehouseChange}
        onOpenCreateModal={() => setIsCreateModalOpen(true)}
      />

      {/* Orders Table with QC badges, Date Filter & Accordion Drill-down */}
      <InboundOrderList
        orders={orders}
        selectedWarehouse={selectedWarehouse}
        activeStatus={activeStatus}
        onStatusChange={(status) => setActiveStatus(status)}
        busyOrderId={busyOrderId}
        onSelectOrder={(order) => setSelectedOrder(order)}
        onReceiveClick={(order) => setReceivingOrder(order)}
        onPutawayClick={(order) => setPutawayOrder(order)}
        onCloseOrder={handleCloseOrder}
        onPrintVoucher={(order) => setVoucherOrder(order)}
        onResetWarehouse={() => handleWarehouseChange('ALL')}
      />

      {/* Create PO Modal */}
      {isCreateModalOpen && (
        <CreatePoModal
          initialWarehouseId={selectedWarehouse}
          onClose={() => setIsCreateModalOpen(false)}
          onCreateOrder={handleCreateOrder}
        />
      )}

      {/* Receiving & QC Modal (Bước 2, 3, 4) */}
      {receivingOrder && (
        <ReceiveQcModal
          order={receivingOrder}
          onClose={() => setReceivingOrder(null)}
          onConfirmReceive={handleConfirmReceive}
        />
      )}

      {/* Putaway Execution Modal (Bước 5, 6) */}
      {putawayOrder && (
        <PutawayExecutionModal
          order={putawayOrder}
          onClose={() => setPutawayOrder(null)}
          onConfirmPutaway={handleConfirmPutaway}
        />
      )}

      {/* Inbound Detail Modal */}
      {selectedOrder && (
        <InboundDetailModal
          order={selectedOrder}
          onClose={() => setSelectedOrder(null)}
          onPrintVoucher={(order) => {
            setSelectedOrder(null);
            setVoucherOrder(order);
          }}
        />
      )}

      {/* Inbound Voucher Print Modal */}
      {voucherOrder && (
        <InboundVoucherModal
          order={voucherOrder}
          onClose={() => setVoucherOrder(null)}
        />
      )}
    </div>
  );
};
