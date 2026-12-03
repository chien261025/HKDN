import React, { useState } from 'react';
import {
  ScanLine,
  CheckCircle2,
  AlertTriangle,
  Camera,
  X,
  Loader2,
} from 'lucide-react';
import { CameraBarcodeScanner } from '../../../components/scanner/CameraBarcodeScanner';
import { apiClient } from '../../../services/api';

interface Props {
  isOpen: boolean;
  onClose: () => void;
  activeWarehouseCode?: string;
}

interface ScanResult {
  rawInput: string;
  entityType: 'LOCATION' | 'BATCH' | 'PALLET' | 'PRODUCT' | 'UNKNOWN';
  isValid: boolean;
  statusText: string;
  statusCode: 'ACTIVE' | 'LOCKED' | 'CROSS_WAREHOUSE' | 'NOT_FOUND' | 'EXPIRED';
  details: {
    warehouse?: string;
    zone?: string;
    aisle?: string;
    rack?: string;
    shelf?: string;
    bin?: string;
    maxKg?: number;
    productName?: string;
    sku?: string;
    batch?: string;
    exp?: string;
    pallet?: string;
    qty?: number;
    dest?: string;
    isActive?: boolean;
  };
}

export const LabelScannerInspectorModal: React.FC<Props> = ({
  isOpen,
  onClose,
  activeWarehouseCode = '',
}) => {
  const [barcodeInput, setBarcodeInput] = useState('');
  const [showCamera, setShowCamera] = useState(false);
  const [searching, setSearching] = useState(false);
  const [result, setResult] = useState<ScanResult | null>(null);

  if (!isOpen) return null;

  const handleProcessBarcode = async (input: string) => {
    const trimmed = input.trim();
    if (!trimmed) return;
    setSearching(true);

    try {
      const [locRes, prodRes, invRes] = await Promise.all([
        apiClient.get<{ data: any[] }>('/masterdata/locations').catch(() => ({ data: { data: [] } })),
        apiClient.get<{ data: any[] }>('/masterdata/products').catch(() => ({ data: { data: [] } })),
        apiClient.get<{ data: any[] }>('/inventory').catch(() => ({ data: { data: [] } })),
      ]);

      const locations = locRes.data?.data || [];
      const products = prodRes.data?.data || [];
      const inventories = invRes.data?.data || [];

      let parsedJson: any = null;
      if (trimmed.startsWith('{') && trimmed.endsWith('}')) {
        try {
          parsedJson = JSON.parse(trimmed);
        } catch {
          parsedJson = null;
        }
      }

      const lookupCode = (parsedJson?.bin || parsedJson?.sku || parsedJson?.batch || trimmed).trim();
      const upper = lookupCode.toUpperCase();

      // 1. Khớp vị trí ô kệ (theo barcode 1D hoặc QR payload)
      const matchedLoc = locations.find(
        (l: any) => String(l.binBarcode || '').toUpperCase() === upper
      );
      if (matchedLoc || parsedJson?.type === 'LOCATION' || parsedJson?.bin) {
        const binCode = matchedLoc?.binBarcode || parsedJson?.bin || lookupCode;
        const whPrefix = binCode.split('-')[0] || parsedJson?.wh || '';
        const isActiveLoc = matchedLoc ? matchedLoc.isActive !== false && matchedLoc.is_active !== 0 : parsedJson?.active !== false;
        const crossWh = Boolean(activeWarehouseCode && activeWarehouseCode !== 'ALL' && whPrefix && whPrefix !== activeWarehouseCode);

        setResult({
          rawInput: trimmed,
          entityType: 'LOCATION',
          isValid: isActiveLoc && !crossWh,
          statusCode: !isActiveLoc ? 'LOCKED' : crossWh ? 'CROSS_WAREHOUSE' : 'ACTIVE',
          statusText: !isActiveLoc
            ? 'Vị trí đang khóa bảo trì'
            : crossWh
            ? `Vị trí thuộc kho ${whPrefix} (Khác kho hiện tại: ${activeWarehouseCode})`
            : matchedLoc
            ? 'Vị trí hợp lệ trong kho'
            : 'Mã QR vị trí (chưa đồng bộ với danh sách ô kệ)',
          details: {
            warehouse: whPrefix || '—',
            zone: matchedLoc?.zoneCode || parsedJson?.zone || '—',
            aisle: matchedLoc?.aisle || parsedJson?.aisle || '—',
            rack: matchedLoc?.rack || parsedJson?.rack || '—',
            shelf: matchedLoc?.shelf || parsedJson?.shelf || '—',
            bin: matchedLoc?.bin || parsedJson?.pos || binCode,
            maxKg: matchedLoc?.maxWeightKg || parsedJson?.maxKg || 0,
            isActive: isActiveLoc,
          },
        });
        return;
      }

      // 2. Khớp lô hàng tồn kho (theo QR batch hoặc batchNumber)
      const matchedInvByBatch = inventories.find(
        (inv: any) =>
          String(inv.batchNumber || '').toUpperCase() ===
          String(parsedJson?.batch || lookupCode).toUpperCase()
      );
      if (matchedInvByBatch || parsedJson?.type === 'BATCH' || parsedJson?.batch) {
        const expDateStr = matchedInvByBatch?.expiryDate || parsedJson?.exp || '';
        const isExpired =
          Boolean(matchedInvByBatch?.isExpired) ||
          (expDateStr ? new Date(expDateStr) < new Date() : false);
        setResult({
          rawInput: trimmed,
          entityType: 'BATCH',
          isValid: !isExpired,
          statusCode: isExpired ? 'EXPIRED' : 'ACTIVE',
          statusText: isExpired ? 'Lô hàng đã quá hạn sử dụng' : 'Lô hàng hợp lệ (còn hạn)',
          details: {
            sku: matchedInvByBatch?.sku || parsedJson?.sku || '—',
            batch: matchedInvByBatch?.batchNumber || parsedJson?.batch || lookupCode,
            exp: expDateStr || 'Không thời hạn',
            productName: matchedInvByBatch?.productName || '—',
            qty: matchedInvByBatch?.onHandQty,
            isActive: !isExpired,
          },
        });
        return;
      }

      // 3. Khớp Pallet QR payload
      if (parsedJson?.pallet) {
        setResult({
          rawInput: trimmed,
          entityType: 'PALLET',
          isValid: true,
          statusCode: 'ACTIVE',
          statusText: 'Định danh kiện Pallet hợp lệ',
          details: {
            pallet: parsedJson.pallet,
            sku: parsedJson.sku || '—',
            qty: parsedJson.qty || 0,
            dest: parsedJson.dest || '—',
          },
        });
        return;
      }

      // 4. Khớp sản phẩm theo Barcode EAN-13 hoặc SKU
      const matchedProd = products.find(
        (p: any) =>
          String(p.barcode || '').toUpperCase() === upper ||
          String(p.sku || '').toUpperCase() === upper
      );
      if (matchedProd) {
        const totalStock = inventories
          .filter((inv: any) => Number(inv.productId) === Number(matchedProd.id))
          .reduce((sum: number, inv: any) => sum + Number(inv.onHandQty || 0), 0);
        setResult({
          rawInput: trimmed,
          entityType: 'PRODUCT',
          isValid: matchedProd.isActive !== false,
          statusCode: matchedProd.isActive === false ? 'LOCKED' : 'ACTIVE',
          statusText: matchedProd.isActive === false ? 'Sản phẩm đang tạm ngưng' : 'Sản phẩm hợp lệ trong danh mục',
          details: {
            sku: matchedProd.sku,
            productName: matchedProd.name,
            qty: totalStock,
            isActive: matchedProd.isActive !== false,
          },
        });
        return;
      }

      // Không tìm thấy
      setResult({
        rawInput: trimmed,
        entityType: 'UNKNOWN',
        isValid: false,
        statusCode: 'NOT_FOUND',
        statusText: 'Không tìm thấy mã vạch trong hệ thống',
        details: {},
      });
    } finally {
      setSearching(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/70 backdrop-blur-xs p-4 no-print animate-in fade-in">
      <div className="relative w-full max-w-xl rounded-2xl border border-slate-200 bg-white shadow-2xl overflow-hidden flex flex-col">
        {/* Header */}
        <div className="bg-slate-900 text-white p-4 sm:p-5 flex items-center justify-between shrink-0">
          <div className="flex items-center gap-3">
            <div className="p-2 rounded-xl bg-blue-500/20 text-blue-400 border border-blue-500/30">
              <ScanLine className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold">Tra Cứu & Quét Mã Vạch</h2>
              <p className="text-xs text-slate-300 mt-0.5">Hỗ trợ mã vạch 1D Code128 & QR Code 2D</p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="text-slate-400 hover:text-white p-1 rounded-lg hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Content Body */}
        <div className="p-5 space-y-4 bg-slate-50/50">
          {/* Scan Barcode Input */}
          <div className="bg-white p-3.5 rounded-xl border border-slate-200 shadow-xs space-y-2">
            <div className="flex items-center justify-between">
              <label className="text-xs font-bold text-slate-700">Mã vạch / QR Code:</label>
              <button
                type="button"
                onClick={() => setShowCamera(true)}
                className="flex items-center gap-1.5 px-3 py-1 bg-blue-50 text-blue-700 hover:bg-blue-100 rounded-lg text-xs font-bold transition-colors cursor-pointer"
              >
                <Camera className="w-3.5 h-3.5" />
                <span>Bật Camera</span>
              </button>
            </div>
            <div className="flex gap-2">
              <input
                type="text"
                autoFocus
                placeholder="Quét hoặc nhập mã vạch..."
                value={barcodeInput}
                onChange={(e) => setBarcodeInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') handleProcessBarcode(barcodeInput);
                }}
                className="flex-1 px-3 py-2 bg-slate-50 border border-slate-300 rounded-xl text-xs font-mono font-medium focus:border-blue-600 outline-none text-slate-800"
              />
              <button
                type="button"
                onClick={() => void handleProcessBarcode(barcodeInput)}
                disabled={!barcodeInput.trim() || searching}
                className="px-4 py-2 bg-blue-600 hover:bg-blue-700 disabled:bg-slate-300 text-white rounded-xl text-xs font-bold transition-colors cursor-pointer flex items-center gap-1.5"
              >
                {searching && <Loader2 className="w-3.5 h-3.5 animate-spin" />}
                <span>Tra cứu</span>
              </button>
            </div>
          </div>

          {/* Operational Result Card */}
          {result && (
            <div
              className={`p-4 rounded-xl border transition-all space-y-3 bg-white ${
                result.isValid ? 'border-emerald-300 shadow-xs' : 'border-rose-300 shadow-xs'
              }`}
            >
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  {result.isValid ? (
                    <CheckCircle2 className="w-5 h-5 text-emerald-600 shrink-0" />
                  ) : (
                    <AlertTriangle className="w-5 h-5 text-rose-600 shrink-0" />
                  )}
                  <h4 className="font-bold text-xs text-slate-900">{result.statusText}</h4>
                </div>
                <span
                  className={`px-2 py-0.5 rounded text-[10px] font-bold uppercase font-mono ${
                    result.isValid
                      ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                      : 'bg-rose-50 text-rose-700 border border-rose-200'
                  }`}
                >
                  {result.entityType}
                </span>
              </div>

              {/* Location Data */}
              {result.entityType === 'LOCATION' && result.details.bin && (
                <div className="p-3 bg-slate-50 rounded-lg border border-slate-200 text-xs font-mono grid grid-cols-2 gap-2 text-slate-700">
                  <div>
                    <span className="text-slate-400 block text-[10px]">Mã Vị Trí:</span>
                    <strong className="text-slate-900">{result.rawInput.startsWith('{') ? result.details.bin : result.rawInput}</strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Phân Khu:</span>
                    <strong>{result.details.zone}</strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Tọa Độ:</span>
                    <strong>
                      Dãy {result.details.aisle} · Kệ {result.details.rack} · Tầng {result.details.shelf} · Ô {result.details.bin}
                    </strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Tải Trọng Tối Đa:</span>
                    <strong>{result.details.maxKg} KG</strong>
                  </div>
                </div>
              )}

              {/* Batch Data */}
              {result.entityType === 'BATCH' && (
                <div className="p-3 bg-slate-50 rounded-lg border border-slate-200 text-xs font-mono grid grid-cols-2 gap-2 text-slate-700">
                  <div>
                    <span className="text-slate-400 block text-[10px]">Mã SKU:</span>
                    <strong className="text-slate-900">{result.details.sku}</strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Số Lô (Batch):</span>
                    <strong>{result.details.batch}</strong>
                  </div>
                  <div className="col-span-2">
                    <span className="text-slate-400 block text-[10px]">Hạn Dùng (FEFO):</span>
                    <strong className={result.isValid ? 'text-slate-900' : 'text-rose-700'}>{result.details.exp}</strong>
                  </div>
                </div>
              )}

              {/* Product Data */}
              {result.entityType === 'PRODUCT' && (
                <div className="p-3 bg-slate-50 rounded-lg border border-slate-200 text-xs font-mono grid grid-cols-2 gap-2 text-slate-700">
                  <div>
                    <span className="text-slate-400 block text-[10px]">Mã SKU:</span>
                    <strong className="text-slate-900">{result.details.sku}</strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Tổng Tồn Kho:</span>
                    <strong>{(result.details.qty ?? 0).toLocaleString('vi-VN')}</strong>
                  </div>
                  <div className="col-span-2">
                    <span className="text-slate-400 block text-[10px]">Tên Sản Phẩm:</span>
                    <strong className="text-slate-900 font-sans">{result.details.productName}</strong>
                  </div>
                </div>
              )}

              {/* Pallet Data */}
              {result.entityType === 'PALLET' && (
                <div className="p-3 bg-slate-50 rounded-lg border border-slate-200 text-xs font-mono grid grid-cols-2 gap-2 text-slate-700">
                  <div>
                    <span className="text-slate-400 block text-[10px]">Mã Pallet:</span>
                    <strong className="text-slate-900">{result.details.pallet}</strong>
                  </div>
                  <div>
                    <span className="text-slate-400 block text-[10px]">Số Lượng:</span>
                    <strong>{result.details.qty} Kiện</strong>
                  </div>
                  <div className="col-span-2">
                    <span className="text-slate-400 block text-[10px]">Vị Trí Đích:</span>
                    <strong>{result.details.dest}</strong>
                  </div>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="p-3 bg-white border-t border-slate-200 flex justify-end shrink-0">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-1.5 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-bold transition-all cursor-pointer"
          >
            Đóng
          </button>
        </div>
      </div>

      {/* Live Camera Scanner */}
      {showCamera && (
        <CameraBarcodeScanner
          onScanSuccess={(code) => {
            setShowCamera(false);
            setBarcodeInput(code);
            handleProcessBarcode(code);
          }}
          onClose={() => setShowCamera(false)}
        />
      )}
    </div>
  );
};
