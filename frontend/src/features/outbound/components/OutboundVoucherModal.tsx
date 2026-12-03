import React, { useEffect } from 'react';
import { Printer, X, FileText, CheckCircle2, Building2, Truck, ShieldCheck, MapPin, Calendar, User, Package, RotateCcw } from 'lucide-react';
import { OutboundOrder } from '../types';
import { printHtmlDocument } from '../../../services/printService';
import { getWarehouseDisplayName, getWarehouseDisplayAddress } from '../../masterdata/services/warehouseService';

interface OutboundVoucherModalProps {
  order: OutboundOrder;
  onClose: () => void;
}

export const OutboundVoucherModal: React.FC<OutboundVoucherModalProps> = ({ order, onClose }) => {
  const isRTV = Boolean(order.soCode?.toUpperCase().startsWith('RTV-'));
  const isCancelled = order.status === 'CANCELLED';
  const totalRequested = order.items.reduce((sum, it) => sum + it.requestedQty, 0);
  const totalAllocated = order.items.reduce((sum, it) => sum + (it.allocatedQty || 0), 0);
  const totalPicked = order.items.reduce((sum, it) => sum + (it.pickedQty ?? it.allocatedQty ?? 0), 0);

  const warehouseName = getWarehouseDisplayName(order.warehouseId);
  const warehouseAddress = getWarehouseDisplayAddress(order.warehouseId) || '';

  const carrierParsed = React.useMemo(() => {
    const m = (order.notes || '').match(/\[Vận chuyển:\s*([^|\]]+)/);
    return m ? m[1].trim() : (order.dispatchCarrier || '—');
  }, [order]);

  const vehiclePlateParsed = React.useMemo(() => {
    const m = (order.notes || '').match(/Biển số:\s*([^\]]+)/);
    return m ? m[1].trim() : '—';
  }, [order]);

  const pickerParsed = React.useMemo(() => {
    const m = (order.notes || '').match(/\[Thủ kho nhặt:\s*([^\]]+)/);
    return m ? m[1].trim() : 'Chưa phân công';
  }, [order]);

  const hasVisiblePrice = order.items.some((it) => it.unitPrice !== undefined && it.unitPrice !== null);
  const getBillableOutboundQty = (it: OutboundOrder['items'][number]) => {
    if (isCancelled) return 0;
    if (order.status === 'PENDING') return it.requestedQty;
    return it.pickedQty && it.pickedQty > 0 ? it.pickedQty : (it.allocatedQty || 0);
  };
  const totalValue = order.items.reduce((sum, it) => {
    const price = it.unitPrice ?? 0;
    return sum + getBillableOutboundQty(it) * price;
  }, 0);

  const handlePrintGIN = () => {
    const rowsHtml = order.items.map((item, idx) => {
      const unit = item.unit || '—';
      const allocs = item.allocations || [];
      const batchLabel = allocs.length > 0
        ? allocs.map((a) => `${a.batchNumber || '—'}${a.expiryDate ? ` (${a.expiryDate})` : ''}`).join('<br/>')
        : '—';
      const locLabel = allocs.length > 0
        ? allocs.map((a) => a.locationBarcode || '—').join('<br/>')
        : '—';
      const qty = getBillableOutboundQty(item);
      const price = item.unitPrice;
      const subtotal = price !== undefined && price !== null ? qty * price : null;

      return `
        <tr>
          <td class="text-center font-mono font-bold" style="color: #4338ca;">${idx + 1}</td>
          <td class="font-mono font-bold">${item.sku}</td>
          <td class="font-bold">${item.productName}</td>
          <td class="text-center">${unit}</td>
          <td class="font-mono" style="font-size: 10px;">${batchLabel}</td>
          <td class="font-mono text-center" style="font-size: 10px;">${locLabel}</td>
          <td class="text-right font-mono font-bold" style="color: #047857;">${qty.toLocaleString('vi-VN')}</td>
          <td class="text-right font-mono">${price !== undefined && price !== null ? `${price.toLocaleString('vi-VN')} đ` : '—'}</td>
          <td class="text-right font-mono font-bold">${subtotal !== null ? `${subtotal.toLocaleString('vi-VN')} đ` : '—'}</td>
        </tr>
      `;
    }).join('');

    const bodyHtml = `
      <div style="text-align: center; margin-bottom: 16px; border-bottom: 2px solid #0f172a; padding-bottom: 12px;">
        <div style="font-size: 10.5px; font-weight: 700; text-transform: uppercase; letter-spacing: 1px; color: #475569;">CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</div>
        <div style="font-size: 10px; font-style: italic; color: #64748b; margin-bottom: 4px;">Độc lập - Tự do - Hạnh phúc</div>
        <div style="font-size: 11px; font-weight: 800; color: #2563eb; text-transform: uppercase;">${warehouseName}</div>
        <div style="font-size: 20px; font-weight: 900; text-transform: uppercase; margin-top: 4px; color: #0f172a;">
          ${isRTV ? 'PHIẾU XUẤT TRẢ HÀNG NHÀ CUNG CẤP KIÊM BIÊN BẢN BÀN GIAO' : 'PHIẾU XUẤT KHO KIÊM BIÊN BẢN BÀN GIAO VẬN TẢI'}
        </div>
        <div style="font-size: 11px; font-style: italic; color: #64748b;">
          ${isRTV ? '(RETURN TO VENDOR DELIVERY NOTE - RTV GIN)' : '(GOODS ISSUE NOTE & DELIVERY RECEIPT - GIN)'}
        </div>
        <div style="font-size: 11px; color: #334155; margin-top: 4px;">
          Số Phiếu: <strong style="font-family: monospace; color: #1d4ed8;">GIN-${order.soCode}</strong> • Ngày lập: <strong>${new Date().toLocaleDateString('vi-VN')}</strong>
        </div>
      </div>

      <div class="meta-grid">
        <div>
          <div class="meta-item"><span class="meta-label">Đơn vị xuất kho:</span> <span class="meta-value">${warehouseName}</span></div>
          <div class="meta-item"><span class="meta-label">Địa chỉ kho:</span> <span class="meta-value">${warehouseAddress}</span></div>
          <div class="meta-item"><span class="meta-label">Thủ kho nhặt hàng:</span> <span class="meta-value">${pickerParsed}</span></div>
          <div class="meta-item"><span class="meta-label">Căn cứ đơn hàng:</span> <span class="meta-value" style="font-family: monospace; color: #4338ca;">${isRTV ? 'RTV Code' : 'SO Code'}: ${order.soCode}</span></div>
        </div>
        <div>
          <div class="meta-item"><span class="meta-label">${isRTV ? 'Nhà cung cấp tiếp nhận:' : 'Đơn vị nhận hàng:'}</span> <span class="meta-value">${order.customerName}</span></div>
          <div class="meta-item"><span class="meta-label">Địa chỉ giao:</span> <span class="meta-value">${order.shippingAddress || '—'}</span></div>
          <div class="meta-item"><span class="meta-label">Đơn vị vận chuyển:</span> <span class="meta-value">${carrierParsed}${vehiclePlateParsed !== '—' ? ` (Biển số: ${vehiclePlateParsed})` : ''}</span></div>
          <div class="meta-item"><span class="meta-label">Thời gian xuất kho:</span> <span class="meta-value">${order.requiredDate || order.orderDate || '—'}</span></div>
        </div>
      </div>

      <div class="section-title">
        <span>Danh Sách Hàng Hóa Xuất Kho & Bàn Giao Xe Vận Tải</span>
      </div>

      <table>
        <thead>
          <tr>
            <th class="text-center" style="width: 35px;">STT</th>
            <th>Mã SKU</th>
            <th>Tên Sản Phẩm</th>
            <th class="text-center" style="width: 50px;">ĐVT</th>
            <th>Số Lô (Hạn Dùng)</th>
            <th class="text-center">Vị Trí Ô Kệ</th>
            <th class="text-right" style="width: 65px;">SL Xuất</th>
            <th class="text-right" style="width: 90px;">Đơn Giá</th>
            <th class="text-right" style="width: 100px;">Thành Tiền</th>
          </tr>
        </thead>
        <tbody>
          ${rowsHtml}
          <tr style="background-color: #f8fafc; font-weight: 800;">
            <td colspan="6" class="text-right">TỔNG CỘNG HÀNG XUẤT:</td>
            <td class="text-right font-mono" style="color: #047857;">${(totalAllocated || totalRequested).toLocaleString('vi-VN')}</td>
            <td></td>
            <td class="text-right font-mono" style="color: #b45309; font-size: 12px;">${hasVisiblePrice ? `${totalValue.toLocaleString('vi-VN')} đ` : '—'}</td>
          </tr>
        </tbody>
      </table>

      <div class="notice-box">
        <div>Hai bên đã đồng kiểm số lượng, quy cách, mã lô và tình trạng hàng hóa bàn giao.</div>
      </div>

      <div style="display: grid; grid-template-columns: 1fr 1fr 1fr 1fr; gap: 10px; text-align: center; margin-top: 24px; page-break-inside: avoid;">
        <div>
          <div class="sign-title">Người Lập Phiếu</div>
          <div class="sign-sub">(Ký, ghi rõ họ tên)</div>
          <div class="sign-space"></div>
        </div>
        <div>
          <div class="sign-title">Thủ Kho Xuất</div>
          <div class="sign-sub">(Ký, ghi rõ họ tên)</div>
          <div class="sign-space"></div>
        </div>
        <div>
          <div class="sign-title">Lái Xe Vận Chuyển</div>
          <div class="sign-sub">(Ký, ghi rõ họ tên)</div>
          <div class="sign-space"></div>
        </div>
        <div>
          <div class="sign-title">${isRTV ? 'Đại Diện Nhà Cung Cấp' : 'Đại Diện Khách Hàng'}</div>
          <div class="sign-sub">(Ký, ghi rõ họ tên)</div>
          <div class="sign-space"></div>
        </div>
      </div>
    `;

    printHtmlDocument(`Phieu-Xuat-Kho-GIN-${order.soCode}`, bodyHtml);
  };

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [onClose]);

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label="Phiếu Xuất Kho Kiêm Biên Bản Bàn Giao Vận Tải (GIN)"
      className="fixed inset-0 bg-slate-900/60 backdrop-blur-xs flex items-center justify-center p-3 sm:p-4 z-50 animate-in fade-in duration-150"
    >
      <div className="bg-white rounded-2xl max-w-4xl w-full border border-slate-200 shadow-2xl overflow-hidden text-slate-900 relative max-h-[92vh] flex flex-col">
        {/* Header Bar */}
        <div className="p-4 sm:p-5 border-b border-slate-200 flex items-center justify-between bg-slate-50/90 shrink-0">
          <div className="flex items-center gap-3">
            <div className={`w-10 h-10 rounded-xl ${isRTV ? 'bg-purple-600 shadow-purple-200' : 'bg-blue-600 shadow-blue-200'} text-white flex items-center justify-center shadow-md`}>
              {isRTV ? <RotateCcw className="w-5 h-5" /> : <FileText className="w-5 h-5" />}
            </div>
            <div>
              <h3 className="font-extrabold text-base sm:text-lg text-slate-900">
                {isRTV ? 'Phiếu Xuất Trả Nhà Cung Cấp & Bàn Giao' : 'Phiếu Xuất Kho & Biên Bản Bàn Giao'}
              </h3>
              <p className="text-xs text-slate-500">
                {isRTV ? 'Mã RTV: ' : 'Mã SO: '}<strong className={`font-mono ${isRTV ? 'text-purple-700' : 'text-blue-700'}`}>{order.soCode}</strong> • {warehouseName}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={handlePrintGIN}
              className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl ${isRTV ? 'bg-purple-600 hover:bg-purple-700' : 'bg-blue-600 hover:bg-blue-700'} text-white text-xs font-bold transition-all shadow-xs cursor-pointer`}
            >
              <Printer className="w-3.5 h-3.5" />
              <span>In Phiếu A4</span>
            </button>
            <button
              onClick={onClose}
              className="p-1.5 rounded-xl text-slate-400 hover:text-slate-700 hover:bg-slate-200/60 transition-colors border border-slate-200 cursor-pointer"
            >
              <X className="w-5 h-5" />
            </button>
          </div>
        </div>

        {/* Modal Printable Content */}
        <div id="outbound-voucher-scroll-body" className="p-6 sm:p-8 space-y-6 overflow-y-auto grow print:max-h-none print:overflow-visible">
          {/* Header Tiêu Ngữ Chuẩn Doanh Nghiệp */}
          <div className="text-center space-y-1 pb-4 border-b border-slate-200">
            <div className="text-[11px] font-semibold text-slate-500 uppercase tracking-widest">
              CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM
            </div>
            <div className="text-[10px] font-medium text-slate-500 italic pb-1">
              Độc lập - Tự do - Hạnh phúc
            </div>
            <div className="text-[11px] font-bold text-blue-700 uppercase tracking-wider">
              {warehouseName}
            </div>
            <h1 className="text-xl sm:text-2xl font-black text-slate-900 tracking-tight uppercase pt-1">
              {isRTV ? 'PHIẾU XUẤT TRẢ NHÀ CUNG CẤP KIÊM BIÊN BẢN BÀN GIAO' : 'PHIẾU XUẤT KHO KIÊM BIÊN BẢN BÀN GIAO VẬN TẢI'}
            </h1>
            <div className="text-xs text-slate-700 font-medium pt-1">
              Số chứng từ: <strong className="font-mono text-blue-800">GIN-{order.soCode}</strong> • Ngày lập: {order.orderDate || new Date().toLocaleDateString('vi-VN')}
            </div>
          </div>

          {/* Thông tin đơn vị xuất và nhận */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 bg-slate-50/70 p-4 rounded-xl border border-slate-200 text-xs">
            <div className="space-y-1.5">
              <div className="flex items-center gap-1.5 text-blue-800 font-bold uppercase tracking-wider text-[11px]">
                <Building2 className="w-3.5 h-3.5" />
                <span>ĐƠN VỊ XUẤT KHO:</span>
              </div>
              <div className="font-bold text-slate-900 text-xs sm:text-sm">{warehouseName}</div>
              {warehouseAddress && <div className="text-slate-600">Địa chỉ: {warehouseAddress}</div>}
              <div className="text-slate-600 text-[11px] pt-0.5">
                Thủ kho nhặt: <strong>{pickerParsed}</strong>
              </div>
            </div>

            <div className="space-y-1.5 border-t sm:border-t-0 sm:border-l border-slate-200 pt-2 sm:pt-0 sm:pl-4">
              <div className={`flex items-center gap-1.5 ${isRTV ? 'text-purple-800' : 'text-blue-800'} font-bold uppercase tracking-wider text-[11px]`}>
                <Truck className="w-3.5 h-3.5" />
                <span>{isRTV ? 'NHÀ CUNG CẤP TIẾP NHẬN:' : 'ĐƠN VỊ TIẾP NHẬN & VẬN TẢI:'}</span>
              </div>
              <div className="font-bold text-slate-900 text-xs sm:text-sm">{order.customerName}</div>
              <div className="text-slate-600">Địa chỉ nhận: {order.shippingAddress || '—'}</div>
              <div className="text-slate-600 flex items-center gap-3 flex-wrap">
                <span>Đội xe: <strong>{carrierParsed}</strong></span>
                {vehiclePlateParsed !== '—' && <span>Biển số: <strong className="font-mono text-slate-900">{vehiclePlateParsed}</strong></span>}
              </div>
            </div>
          </div>

          {/* Bảng Chi Tiết Mặt Hàng Xuất Kho */}
          <div className="border border-slate-200 rounded-xl overflow-hidden shadow-2xs">
            <table className="w-full text-xs text-left">
              <thead className="bg-slate-100 border-b border-slate-200 text-[11px] font-bold text-slate-700 uppercase tracking-wider">
                <tr>
                  <th className="py-2.5 px-3 text-center w-10">STT</th>
                  <th className="py-2.5 px-3">Mã SKU</th>
                  <th className="py-2.5 px-3">Tên Hàng Hóa</th>
                  <th className="py-2.5 px-3 text-center">ĐVT</th>
                  <th className="py-2.5 px-3">Mã Lô (Batch)</th>
                  <th className="py-2.5 px-3">Hạn Dùng (FEFO)</th>
                  <th className="py-2.5 px-3 text-center">Vị Trí Lấy (Bin)</th>
                  <th className="py-2.5 px-3 text-right">SL Y/C</th>
                  <th className="py-2.5 px-3 text-right">SL Thực Xuất</th>
                  <th className="py-2.5 px-3 text-right">Đơn Giá (đ)</th>
                  <th className="py-2.5 px-3 text-right">Thành Tiền (đ)</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {order.items.map((item, idx) => {
                  const unit = item.unit || '—';
                  const price = item.unitPrice;
                  const qty = item.allocatedQty || item.requestedQty;
                  const itemTotal = price !== undefined && price !== null ? qty * price : null;
                  const batchText = (item.allocations && item.allocations.length > 0)
                    ? item.allocations.map(a => a.batchNumber).filter(Boolean).join(', ') || '—'
                    : '—';
                  const expiryText = (item.allocations && item.allocations.length > 0)
                    ? (item.allocations[0].expiryDate || '—')
                    : '—';
                  const binText = (item.allocations && item.allocations.length > 0)
                    ? (item.allocations[0].locationBarcode || '—')
                    : '—';

                  return (
                    <tr key={item.id} className="hover:bg-slate-50/50">
                      <td className="py-2.5 px-3 text-center font-bold text-slate-600 font-mono">
                        {idx + 1}
                      </td>
                      <td className="py-2.5 px-3 font-mono font-bold text-blue-700">
                        {item.sku}
                      </td>
                      <td className="py-2.5 px-3 font-semibold text-slate-900">
                        {item.productName}
                      </td>
                      <td className="py-2.5 px-3 text-center font-medium text-slate-600">
                        {unit}
                      </td>
                      <td className="py-2.5 px-3 font-mono text-slate-800 font-bold">
                        {batchText}
                      </td>
                      <td className="py-2.5 px-3 font-mono text-slate-600 text-[11px]">
                        {expiryText}
                      </td>
                      <td className="py-2.5 px-3 text-center font-mono text-[10px] text-slate-600">
                        {binText}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono text-slate-600">
                        {item.requestedQty.toLocaleString('vi-VN')}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono font-bold text-emerald-800 text-sm">
                        {qty.toLocaleString('vi-VN')}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono text-slate-600">
                        {price !== undefined && price !== null ? price.toLocaleString('vi-VN') : '—'}
                      </td>
                      <td className="py-2.5 px-3 text-right font-mono font-bold text-slate-900">
                        {itemTotal !== null ? itemTotal.toLocaleString('vi-VN') : '—'}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
              <tfoot className="bg-slate-50 font-bold text-xs border-t-2 border-slate-200">
                <tr>
                  <td colSpan={7} className="py-2.5 px-3 text-right uppercase text-slate-700">
                    Tổng cộng giá trị hàng xuất:
                  </td>
                  <td className="py-2.5 px-3 text-right font-mono text-slate-600">
                    {totalRequested.toLocaleString('vi-VN')}
                  </td>
                  <td className="py-2.5 px-3 text-right font-mono text-emerald-700 text-sm font-black">
                    {(totalPicked || totalAllocated || totalRequested).toLocaleString('vi-VN')}
                  </td>
                  <td></td>
                  <td className="py-2.5 px-3 text-right font-mono text-blue-900 text-sm font-black">
                    {hasVisiblePrice ? `${totalValue.toLocaleString('vi-VN')} đ` : '—'}
                  </td>
                </tr>
              </tfoot>
            </table>
          </div>

          <div className="bg-slate-50 p-3 rounded-xl border border-slate-200 text-xs text-slate-600 flex items-center gap-2">
            <ShieldCheck className="w-4 h-4 text-emerald-600 shrink-0" />
            <span>Hai bên đã đồng kiểm số lượng, quy cách, mã lô và tình trạng hàng hóa bàn giao.</span>
          </div>

          {/* 4 Chữ Ký */}
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 pt-4 text-center text-xs">
            <div className="space-y-1">
              <p className="font-bold text-slate-900 uppercase">Người Lập Phiếu</p>
              <p className="text-[10px] text-slate-500 italic">(Ký, ghi rõ họ tên)</p>
              <div className="h-14" />
            </div>

            <div className="space-y-1">
              <p className="font-bold text-slate-900 uppercase">Thủ Kho Xuất</p>
              <p className="text-[10px] text-slate-500 italic">(Ký, ghi rõ họ tên)</p>
              <div className="h-14" />
            </div>

            <div className="space-y-1">
              <p className="font-bold text-slate-900 uppercase">Lái Xe / Vận Chuyển</p>
              <p className="text-[10px] text-slate-500 italic">(Ký, ghi rõ họ tên)</p>
              <div className="h-14" />
            </div>

            <div className="space-y-1">
              <p className="font-bold text-slate-900 uppercase">{isRTV ? 'Đại Diện Nhà Cung Cấp' : 'Đại Diện Khách Hàng'}</p>
              <p className="text-[10px] text-slate-500 italic">(Ký, đóng dấu nếu có)</p>
              <div className="h-14" />
            </div>
          </div>
        </div>

        {/* Footer Actions */}
        <div className="p-4 border-t border-slate-200 bg-slate-50/90 flex items-center justify-between gap-3 print:hidden shrink-0">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl border border-slate-300 text-xs font-bold text-slate-700 hover:bg-slate-100 transition-colors cursor-pointer"
          >
            Đóng
          </button>

          <button
            type="button"
            onClick={() => window.print()}
            className="flex items-center gap-1.5 px-5 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold shadow-md shadow-blue-200 transition-all cursor-pointer"
          >
            <Printer className="w-4 h-4" />
            <span>In Phiếu Xuất Kho (A4)</span>
          </button>
        </div>
      </div>
    </div>
  );
};

