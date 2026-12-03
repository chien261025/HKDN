import React, { useEffect, useState } from 'react';
import { X, Building2, Calendar, Printer, MapPin, DollarSign, ShieldCheck } from 'lucide-react';
import { InboundOrder, remainingToStock } from '../types';
import { canViewCostPrice, formatMaskedPrice } from '../../auth/utils/permissionUtils';
import { Pagination } from '../../../components/common';

const PAGE_SIZE = 10;

interface InboundDetailModalProps {
  order: InboundOrder | null;
  onClose: () => void;
  onPrintVoucher?: (order: InboundOrder) => void;
}

export const InboundDetailModal: React.FC<InboundDetailModalProps> = ({ order, onClose, onPrintVoucher }) => {
  const [currentPage, setCurrentPage] = useState(1);
  useEffect(() => {
    if (order) setCurrentPage(1);
  }, [order?.id]);

  if (!order) return null;

  const canViewPrice = canViewCostPrice();
  const visibleItems = order.items.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);

  const isPending = order.status === 'PENDING';
  const isReceived = order.status === 'RECEIVED';
  const isStocked = order.status === 'STOCKED';
  const isPartiallyStocked = order.status === 'PARTIALLY_STOCKED';
  const isShortClosed = order.status === 'SHORT_CLOSED';

  const totalQuantity = order.items.reduce((sum, item) => sum + (item.expectedQty || 0), 0);
  const totalReceived = order.items.reduce((sum, item) => sum + (item.receivedQty || 0), 0);
  const totalOrderValue = order.totalValue || order.items.reduce((sum, item) => sum + (item.expectedQty * (item.unitPrice || 0)), 0);
  const unitLabel = (() => {
    if (!order.items || order.items.length === 0) return 'kiện';
    const units = Array.from(new Set(order.items.map((it) => it.unit).filter(Boolean)));
    return units.length === 1 ? units[0] : 'kiện';
  })();

  return (
    <div className="fixed inset-0 bg-slate-900/60 backdrop-blur-sm flex items-center justify-center p-4 z-50 animate-in fade-in duration-200">
      <div className="bg-white rounded-2xl max-w-4xl w-full border border-slate-200 shadow-2xl overflow-hidden text-slate-900 flex flex-col max-h-[90vh]">
        {/* Modal Header */}
        <div className="p-5 border-b border-slate-200 flex items-center justify-between bg-slate-50">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-indigo-50 text-indigo-700 border border-indigo-200 flex items-center justify-center">
              <Building2 className="w-5 h-5" />
            </div>
            <div>
              <div className="flex items-center gap-2.5">
                <h3 className="font-bold text-base text-slate-900">Chi Tiết Đơn Nhập Kho: {order.poCode}</h3>
                <span className={`text-xs font-bold px-2.5 py-0.5 rounded border ${
                  isStocked
                    ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                    : isReceived
                    ? 'bg-blue-50 text-blue-700 border-blue-200'
                    : isPartiallyStocked
                    ? 'bg-amber-50 text-amber-800 border-amber-300'
                    : isShortClosed
                    ? 'bg-slate-100 text-slate-700 border-slate-300'
                    : 'bg-amber-50 text-amber-700 border-amber-200'
                }`}>
                  {isPending
                    ? 'CHỜ TIẾP NHẬN'
                    : isReceived
                    ? 'TẠI KHU ĐỆM'
                    : isPartiallyStocked
                    ? 'ĐÃ CẤT KỆ 1 PHẦN'
                    : isStocked
                    ? 'ĐÃ CẤT KỆ'
                    : isShortClosed
                    ? 'ĐÃ ĐÓNG ĐƠN SỚM'
                    : order.status === 'CLOSED_NO_STOCK'
                    ? 'KHÔNG CÓ HÀNG ĐẠT QC'
                    : 'ĐÃ HỦY'}
                </span>
              </div>
              <p className="text-xs text-slate-600 font-medium mt-0.5">{order.supplierName}</p>
            </div>
          </div>

          <button onClick={onClose} className="p-1.5 rounded-lg text-slate-400 hover:text-slate-700 cursor-pointer">
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Modal Body */}
        <div className="p-6 space-y-5 overflow-y-auto text-sm">
          {/* Quick Metrics Bar */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
            <div className="p-3 bg-slate-50 border border-slate-200 rounded-xl">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Tổng Giá Trị PO</span>
              <div className="font-black text-indigo-700 text-base mt-0.5 font-mono">
                {canViewPrice ? `${totalOrderValue.toLocaleString('vi-VN')} đ` : '***'}
              </div>
            </div>
            <div className="p-3 bg-slate-50 border border-slate-200 rounded-xl">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Quy Mô Hàng</span>
              <div className="font-black text-slate-800 text-base mt-0.5 font-mono">
                {order.items.length} SKU ({totalQuantity} {unitLabel})
              </div>
            </div>
            <div className="p-3 bg-slate-50 border border-slate-200 rounded-xl">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Thực Nhận / Cất Kệ</span>
              <div className="font-black text-emerald-700 text-base mt-0.5 font-mono">
                {totalReceived} / {order.items.reduce((n, item) => n + item.stockedQty, 0)} {unitLabel}
              </div>
            </div>
            <div className="p-3 bg-slate-50 border border-slate-200 rounded-xl">
              <span className="text-[11px] font-semibold text-slate-500 uppercase tracking-wider block">Hạn Giao Hàng</span>
              <div className="font-bold text-slate-800 text-sm mt-1 font-mono">
                {order.expectedDeliveryDate}
              </div>
            </div>
          </div>

          {/* Bảng danh sách mặt hàng */}
          <div className="space-y-2.5">
            <div className="flex items-center justify-between">
              <span className="font-bold text-slate-800 text-sm">Danh Sách Mặt Hàng Chi Tiết:</span>
              <span className="text-xs font-mono font-semibold text-slate-600">
                Giao dự kiến: {order.expectedDeliveryDate}
              </span>
            </div>

            <div className="rounded-xl border border-slate-300 overflow-hidden bg-white shadow-xs">
              <table className="w-full text-left text-xs">
                <thead className="bg-slate-100 text-slate-800 text-xs font-bold uppercase border-b border-slate-300">
                  <tr>
                    <th className="py-3 px-4 min-w-[180px]">Mặt Hàng (SKU)</th>
                    <th className="py-3 px-4 min-w-[160px] whitespace-nowrap">Lô & HSD</th>
                    <th className="py-3 px-4 text-right whitespace-nowrap">Đơn Giá Mua</th>
                    <th className="py-3 px-4 text-center whitespace-nowrap">Thực nhận / Đặt</th>
                    <th className="py-3 px-4 text-right whitespace-nowrap">Thành Tiền</th>
                    <th className="py-3 px-4 min-w-[140px] whitespace-nowrap">QC và cất kệ</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 text-slate-800">
                  {visibleItems.map((item) => {
                    const price = item.unitPrice ?? null;
                    const subtotal = price != null ? price * item.expectedQty : null;
                    return (
                      <tr key={item.id} className="hover:bg-slate-50">
                        <td className="py-3 px-4">
                          <div className="font-sans font-bold text-slate-900 text-xs">{item.productName}</div>
                          <div className="text-[11px] text-slate-500 font-mono font-medium mt-0.5">{item.sku}</div>
                        </td>

                        <td className="py-3 px-4 text-xs whitespace-nowrap">
                          <div className="text-slate-900">Lô: <strong className="text-indigo-700 font-bold font-mono">{item.batchNumber || 'Tự động gán'}</strong></div>
                          <div className="text-amber-800 font-semibold mt-0.5 tabular-nums">HSD: {item.expiryDate || 'Theo bao bì'}</div>
                        </td>

                        <td className="py-3 px-4 text-right text-xs font-bold text-slate-700 whitespace-nowrap tabular-nums">
                          {formatMaskedPrice(price, canViewPrice, 'đ')}
                        </td>

                        <td className="py-3 px-4 text-center whitespace-nowrap">
                          <div className="text-xs font-black text-slate-900 tabular-nums">
                            <span className="text-indigo-700">{item.receivedQty}</span> / {item.expectedQty} {item.unit}
                          </div>
                        </td>

                        <td className="py-3 px-4 text-right text-xs font-bold text-indigo-700 whitespace-nowrap tabular-nums">
                          {canViewPrice ? (subtotal && subtotal > 0 ? `${subtotal.toLocaleString('vi-VN')} đ` : '-') : '***'}
                        </td>

                        <td className="py-3 px-4 text-xs whitespace-nowrap">
                          {item.putawayLocation ? (
                            <span className="inline-flex items-center gap-1 text-emerald-800 font-bold bg-emerald-50 px-2 py-0.5 rounded border border-emerald-300 font-mono text-[11px]">
                              <MapPin className="w-3.5 h-3.5 text-emerald-600 shrink-0" />
                              {item.putawayLocation}
                            </span>
                          ) : (
                            <span className="text-slate-500 italic font-sans text-xs">
                              Lỗi: {item.rejectedQty ?? 0} · Đã cất: {item.stockedQty} · Chờ cất: {remainingToStock(item)}
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
              <Pagination
                currentPage={currentPage}
                totalItems={order.items.length}
                pageSize={PAGE_SIZE}
                onPageChange={setCurrentPage}
              />
            </div>
          </div>

          {/* Ghi chú */}
          {order.notes && (
            <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-700 leading-relaxed font-medium">
              <strong className="text-slate-900 font-bold">Ghi chú PO:</strong> {order.notes}
            </div>
          )}
        </div>

        {/* Modal Footer */}
        <div className="p-4 sm:p-5 border-t border-slate-200 flex items-center justify-between bg-slate-50">
          <button
            onClick={() => {
              if (onPrintVoucher) {
                onPrintVoucher(order);
              }
            }}
            className="flex items-center gap-2 px-4 py-2 bg-white hover:bg-slate-100 text-slate-800 border border-slate-300 rounded-xl text-sm font-bold transition-colors cursor-pointer shadow-xs"
          >
            <Printer className="w-4 h-4 text-slate-600" />
            <span>In Phiếu Nhập Kho (A4)</span>
          </button>

          <button
            onClick={onClose}
            className="px-5 py-2.5 bg-indigo-600 hover:bg-indigo-700 text-white rounded-xl text-sm font-bold transition-all shadow-md shadow-indigo-200 cursor-pointer"
          >
            Đóng Cửa Sổ
          </button>
        </div>
      </div>
    </div>
  );
};

