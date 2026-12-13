import React, { useEffect, useMemo, useState } from 'react';
import {
  X,
  Layers,
  Grid3X3,
  PlusSquare,
  Sparkles,
  AlertTriangle,
  CheckCircle2,
  Scale,
  Building2,
} from 'lucide-react';
import {
  BatchLocationPreview,
  WarehouseItem,
  ZoneType,
} from '../../types';
import { locationService } from '../../services/locationService';

interface WarehouseStructureWizardModalProps {
  isOpen: boolean;
  onClose: () => void;
  warehouses: WarehouseItem[];
  defaultWarehouseId?: number;
  onSuccess: (warehouseCode: string, createdCount: number) => void;
}

const COMMERCIAL_ZONES: { code: ZoneType; label: string; desc: string }[] = [
  { code: 'ZONE_A', label: 'ZONE_A — Hàng Khô & Tiêu Dùng', desc: 'Nhiệt độ thường (15-30°C)' },
  { code: 'ZONE_B', label: 'ZONE_B — Kho Mát / Lạnh', desc: 'Kiểm soát nhiệt độ (2-8°C)' },
  { code: 'ZONE_C', label: 'ZONE_C — Kho An Ninh Cao', desc: 'Hàng giá trị lớn / hạn chế tiếp cận' },
];

const ALL_SINGLE_ZONES: { code: ZoneType; label: string }[] = [
  ...COMMERCIAL_ZONES.map((z) => ({ code: z.code, label: z.label })),
  { code: 'ZONE_QUA', label: 'ZONE_QUA — Khu Cách Ly & Hàng Chờ Xử Lý' },
];

const zoneToShortPrefix = (zoneCode: ZoneType): string => {
  switch (zoneCode) {
    case 'ZONE_A':
      return 'ZA';
    case 'ZONE_B':
      return 'ZB';
    case 'ZONE_C':
      return 'ZC';
    case 'ZONE_QUA':
      return 'ZQ';
    default:
      return zoneCode;
  }
};

export const WarehouseStructureWizardModal: React.FC<WarehouseStructureWizardModalProps> = ({
  isOpen,
  onClose,
  warehouses,
  defaultWarehouseId,
  onSuccess,
}) => {
  const [mode, setMode] = useState<'BATCH' | 'SINGLE'>('BATCH');
  const [warehouseId, setWarehouseId] = useState<number>(defaultWarehouseId || 0);

  // Batch states
  const [zoneCode, setZoneCode] = useState<ZoneType>('ZONE_A');
  const [aisleCount, setAisleCount] = useState<number>(2);
  const [startAisleIndex, setStartAisleIndex] = useState<number>(1);
  const [racksPerAisle, setRacksPerAisle] = useState<number>(3);
  const [startRackIndex, setStartRackIndex] = useState<number>(1);
  const [shelvesPerRack, setShelvesPerRack] = useState<number>(4);
  const [binsPerShelf, setBinsPerShelf] = useState<number>(2);
  const [maxWeightKg, setMaxWeightKg] = useState<number>(200);
  const [skipDuplicates, setSkipDuplicates] = useState<boolean>(true);
  const [autoAlignedStartAisle, setAutoAlignedStartAisle] = useState<boolean>(true);

  const [preview, setPreview] = useState<BatchLocationPreview | null>(null);
  const [isPreviewLoading, setIsPreviewLoading] = useState<boolean>(false);

  // Single bin states
  const [singleZoneCode, setSingleZoneCode] = useState<ZoneType>('ZONE_A');
  const [aisle, setAisle] = useState<string>('A01');
  const [rack, setRack] = useState<string>('R01');
  const [shelf, setShelf] = useState<string>('S01');
  const [bin, setBin] = useState<string>('B01');
  const [singleMaxWeightKg, setSingleMaxWeightKg] = useState<number>(200);
  const [customBarcode, setCustomBarcode] = useState<string>('');

  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    setErrorMsg(null);
    const initialWh =
      defaultWarehouseId ||
      (warehouses[0] ? Number(warehouses[0].id) : 0);
    setWarehouseId(initialWh);
    setAutoAlignedStartAisle(true);
  }, [isOpen, defaultWarehouseId, warehouses]);

  const selectedWarehouse = useMemo(
    () => warehouses.find((w) => Number(w.id) === Number(warehouseId)),
    [warehouses, warehouseId]
  );

  const clientTotalRequested = useMemo(() => {
    const a = Math.max(0, Number(aisleCount) || 0);
    const r = Math.max(0, Number(racksPerAisle) || 0);
    const s = Math.max(0, Number(shelvesPerRack) || 0);
    const b = Math.max(0, Number(binsPerShelf) || 0);
    return a * r * s * b;
  }, [aisleCount, racksPerAisle, shelvesPerRack, binsPerShelf]);

  const exceedsBatchCap = clientTotalRequested > 500;

  // Fetch preview whenever batch config changes
  useEffect(() => {
    if (!isOpen || mode !== 'BATCH' || !warehouseId) return;
    if (
      aisleCount <= 0 ||
      racksPerAisle <= 0 ||
      shelvesPerRack <= 0 ||
      binsPerShelf <= 0 ||
      maxWeightKg <= 0 ||
      startAisleIndex <= 0 ||
      startRackIndex <= 0
    ) {
      setPreview(null);
      return;
    }
    if (exceedsBatchCap) {
      setPreview(null);
      return;
    }

    let cancelled = false;
    const timer = setTimeout(async () => {
      setIsPreviewLoading(true);
      try {
        const res = await locationService.previewBatchLocations({
          warehouseId,
          zoneCode,
          aisleCount,
          startAisleIndex,
          racksPerAisle,
          startRackIndex,
          shelvesPerRack,
          binsPerShelf,
          maxWeightKg,
          skipDuplicates,
        });
        if (!cancelled) {
          setPreview(res);
          setErrorMsg(null);
          if (autoAlignedStartAisle && res?.suggestedNextAisle && res.suggestedNextAisle !== startAisleIndex) {
            setStartAisleIndex(res.suggestedNextAisle);
            setAutoAlignedStartAisle(false);
          } else if (autoAlignedStartAisle) {
            setAutoAlignedStartAisle(false);
          }
        }
      } catch (err: any) {
        if (!cancelled) {
          setErrorMsg(
            err?.response?.data?.message || err?.message || 'Không thể xem trước cấu trúc kho.'
          );
        }
      } finally {
        if (!cancelled) setIsPreviewLoading(false);
      }
    }, 180);

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [
    isOpen,
    mode,
    warehouseId,
    zoneCode,
    aisleCount,
    startAisleIndex,
    racksPerAisle,
    startRackIndex,
    shelvesPerRack,
    binsPerShelf,
    maxWeightKg,
    skipDuplicates,
    exceedsBatchCap,
    autoAlignedStartAisle,
  ]);

  const generatedSingleBarcode = useMemo(() => {
    if (customBarcode.trim()) return customBarcode.trim().toUpperCase();
    const whCode = selectedWarehouse?.code || 'WHXX';
    return `${whCode}-${zoneToShortPrefix(singleZoneCode)}-${(aisle || 'A01').trim().toUpperCase()}-${(rack || 'R01').trim().toUpperCase()}-${(shelf || 'S01').trim().toUpperCase()}-${(bin || 'B01').trim().toUpperCase()}`;
  }, [customBarcode, selectedWarehouse, singleZoneCode, aisle, rack, shelf, bin]);

  if (!isOpen) return null;

  const handleSubmitBatch = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!warehouseId) {
      setErrorMsg('Vui lòng chọn chi nhánh kho cần thiết lập.');
      return;
    }
    if (exceedsBatchCap) {
      setErrorMsg('Mỗi lần tạo hàng loạt tối đa 500 ô kệ. Vui lòng giảm số lượng hoặc chia nhỏ đợt tạo.');
      return;
    }
    if (maxWeightKg <= 0) {
      setErrorMsg('Tải trọng tối đa mỗi ô phải lớn hơn 0 kg.');
      return;
    }
    setIsSubmitting(true);
    setErrorMsg(null);
    try {
      const created = await locationService.createBatchLocations({
        warehouseId,
        zoneCode,
        aisleCount,
        startAisleIndex,
        racksPerAisle,
        startRackIndex,
        shelvesPerRack,
        binsPerShelf,
        maxWeightKg,
        skipDuplicates,
      });
      onSuccess(selectedWarehouse?.code || '', created.length);
      onClose();
    } catch (err: any) {
      setErrorMsg(
        err?.response?.data?.message || err?.message || 'Không thể khởi tạo hàng loạt ô kệ.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleSubmitSingle = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!warehouseId) {
      setErrorMsg('Vui lòng chọn chi nhánh kho.');
      return;
    }
    if (!aisle.trim() || !rack.trim() || !shelf.trim() || !bin.trim()) {
      setErrorMsg('Vui lòng nhập đầy đủ Dãy, Kệ, Tầng và Ô.');
      return;
    }
    if (singleMaxWeightKg <= 0) {
      setErrorMsg('Tải trọng tối đa phải lớn hơn 0 kg.');
      return;
    }
    setIsSubmitting(true);
    setErrorMsg(null);
    try {
      await locationService.createLocation({
        warehouseId,
        zoneCode: singleZoneCode,
        aisle: aisle.trim().toUpperCase(),
        rack: rack.trim().toUpperCase(),
        shelf: shelf.trim().toUpperCase(),
        bin: bin.trim().toUpperCase(),
        maxWeightKg: singleMaxWeightKg,
        binBarcode: customBarcode.trim() ? customBarcode.trim().toUpperCase() : undefined,
        isActive: true,
      });
      onSuccess(selectedWarehouse?.code || '', 1);
      onClose();
    } catch (err: any) {
      setErrorMsg(
        err?.response?.data?.message || err?.message || 'Không thể tạo ô kệ mới.'
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/60 backdrop-blur-xs">
      <div className="bg-white rounded-3xl border border-slate-200 shadow-2xl w-full max-w-3xl max-h-[92vh] flex flex-col overflow-hidden animate-in fade-in zoom-in-95 duration-150">
        {/* Header */}
        <div className="px-6 py-4 bg-gradient-to-r from-slate-900 to-blue-950 text-white flex items-center justify-between shrink-0">
          <div className="flex items-center gap-3">
            <div className="p-2.5 rounded-2xl bg-blue-500/20 border border-blue-400/30">
              <Layers className="w-5 h-5 text-blue-300" />
            </div>
            <div>
              <h2 className="text-base font-extrabold tracking-tight">
                Thiết Lập Cấu Trúc Kho &amp; Tạo Vị Trí Ô Kệ
              </h2>
              <p className="text-xs text-blue-200/80">
                Xây dựng phân khu, lối đi, dãy kệ, tầng và ô lưu trữ theo chuẩn Warehouse → Zone → Aisle → Rack → Shelf → Bin
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-xl hover:bg-white/10 text-slate-300 hover:text-white transition-colors cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Mode Switch */}
        <div className="px-6 pt-4 pb-2 border-b border-slate-200 bg-slate-50 flex flex-wrap items-center justify-between gap-3 shrink-0">
          <div className="flex items-center gap-1.5 bg-slate-200/70 p-1 rounded-xl text-xs font-bold">
            <button
              type="button"
              onClick={() => {
                setMode('BATCH');
                setErrorMsg(null);
              }}
              className={`px-3.5 py-1.5 rounded-lg flex items-center gap-1.5 transition-all cursor-pointer ${
                mode === 'BATCH'
                  ? 'bg-white text-blue-700 shadow-2xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <Grid3X3 className="w-3.5 h-3.5" />
              <span>Tạo Hàng Loạt Ô Kệ (Ma Trận)</span>
            </button>
            <button
              type="button"
              onClick={() => {
                setMode('SINGLE');
                setErrorMsg(null);
              }}
              className={`px-3.5 py-1.5 rounded-lg flex items-center gap-1.5 transition-all cursor-pointer ${
                mode === 'SINGLE'
                  ? 'bg-white text-blue-700 shadow-2xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              <PlusSquare className="w-3.5 h-3.5" />
              <span>Thêm 1 Ô Kệ Lẻ</span>
            </button>
          </div>

          <div className="flex items-center gap-2 text-xs">
            <Building2 className="w-3.5 h-3.5 text-slate-500" />
            <span className="font-semibold text-slate-600">Chi nhánh:</span>
            <select
              value={warehouseId}
              onChange={(e) => {
                setWarehouseId(Number(e.target.value));
                setAutoAlignedStartAisle(true);
              }}
              className="px-3 py-1.5 bg-white border border-slate-300 rounded-xl font-bold text-slate-900 focus:outline-none focus:border-blue-600 cursor-pointer"
            >
              {warehouses.map((w) => (
                <option key={w.id} value={Number(w.id)}>
                  {w.code} — {w.name}
                </option>
              ))}
            </select>
          </div>
        </div>

        {/* Scrollable Body */}
        <div className="p-6 overflow-y-auto space-y-4 flex-1">
          {errorMsg && (
            <div className="p-3 rounded-2xl bg-rose-50 border border-rose-200 text-rose-800 text-xs font-semibold flex items-start gap-2">
              <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0 mt-0.5" />
              <span>{errorMsg}</span>
            </div>
          )}

          {mode === 'BATCH' ? (
            <form id="batch-structure-form" onSubmit={handleSubmitBatch} className="space-y-4">
              {/* Step 1: Zone */}
              <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200 space-y-2.5">
                <div className="flex items-center justify-between">
                  <label className="text-xs font-extrabold text-slate-800 uppercase tracking-wider">
                    1. Chọn Phân Khu Lưu Trữ Thương Mại
                  </label>
                  <span className="text-[11px] text-slate-500">
                    Khu cách ly ZONE_QUA đã được hệ thống tự khởi tạo
                  </span>
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                  {COMMERCIAL_ZONES.map((z) => {
                    const active = zoneCode === z.code;
                    return (
                      <button
                        key={z.code}
                        type="button"
                        onClick={() => {
                          setZoneCode(z.code);
                          setAutoAlignedStartAisle(true);
                        }}
                        className={`p-3 rounded-xl border text-left transition-all cursor-pointer ${
                          active
                            ? 'bg-blue-600 text-white border-blue-600 shadow-sm'
                            : 'bg-white text-slate-800 border-slate-200 hover:border-blue-300'
                        }`}
                      >
                        <div className="font-mono font-extrabold text-xs">{z.code}</div>
                        <div className={`text-[11px] font-semibold mt-0.5 ${active ? 'text-blue-100' : 'text-slate-600'}`}>
                          {z.label.split('—')[1]?.trim()}
                        </div>
                        <div className={`text-[10px] mt-0.5 ${active ? 'text-blue-200' : 'text-slate-400'}`}>
                          {z.desc}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 2: Matrix */}
              <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200 space-y-3">
                <div className="flex items-center justify-between flex-wrap gap-2">
                  <span className="text-xs font-extrabold text-slate-800 uppercase tracking-wider">
                    2. Cấu Hình Kích Thước Ma Trận (Aisle × Rack × Shelf × Bin)
                  </span>
                  {preview?.suggestedNextAisle && (
                    <button
                      type="button"
                      onClick={() => {
                        setStartAisleIndex(preview.suggestedNextAisle);
                        setAutoAlignedStartAisle(false);
                      }}
                      className="text-[11px] font-bold text-blue-700 bg-blue-50 hover:bg-blue-100 border border-blue-200 px-2.5 py-1 rounded-lg flex items-center gap-1 cursor-pointer"
                    >
                      <Sparkles className="w-3 h-3" />
                      <span>
                        Dùng dãy tiếp theo gợi ý (
                        {zoneCode === 'ZONE_B' ? 'B' : zoneCode === 'ZONE_C' ? 'C' : 'A'}
                        {String(preview.suggestedNextAisle).padStart(2, '0')})
                      </span>
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Lối Đi (Aisle)
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={20}
                      value={aisleCount}
                      onChange={(e) => setAisleCount(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Dãy Kệ / Lối Đi
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={20}
                      value={racksPerAisle}
                      onChange={(e) => setRacksPerAisle(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Tầng / Dãy Kệ
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={10}
                      value={shelvesPerRack}
                      onChange={(e) => setShelvesPerRack(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Ô / Tầng (Bin)
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={15}
                      value={binsPerShelf}
                      onChange={(e) => setBinsPerShelf(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3 pt-1">
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Thứ Tự Dãy Bắt Đầu
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={99}
                      value={startAisleIndex}
                      onChange={(e) => {
                        setAutoAlignedStartAisle(false);
                        setStartAisleIndex(Math.max(1, Number(e.target.value)));
                      }}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Số Thứ Tự Kệ Bắt Đầu
                    </label>
                    <input
                      type="number"
                      min={1}
                      max={99}
                      value={startRackIndex}
                      onChange={(e) => setStartRackIndex(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Tải Trọng Tối Đa Mỗi Ô (kg)
                    </label>
                    <div className="relative">
                      <Scale className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                      <input
                        type="number"
                        min={1}
                        step="any"
                        value={maxWeightKg}
                        onChange={(e) => setMaxWeightKg(Math.max(1, Number(e.target.value)))}
                        className="w-full pl-9 pr-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                      />
                    </div>
                  </div>
                </div>

                <label className="inline-flex items-center gap-2 text-xs text-slate-700 font-medium pt-1 cursor-pointer select-none">
                  <input
                    type="checkbox"
                    checked={skipDuplicates}
                    onChange={(e) => setSkipDuplicates(e.target.checked)}
                    className="rounded border-slate-300 text-blue-600 focus:ring-blue-500"
                  />
                  <span>Tự động bỏ qua các ô đã tồn tại khi mở rộng kho (không ghi đè dữ liệu cũ)</span>
                </label>
              </div>

              {/* Step 3: Live Preview */}
              <div
                className={`p-4 rounded-2xl border space-y-3 ${
                  exceedsBatchCap
                    ? 'bg-rose-50 border-rose-300'
                    : 'bg-blue-50/60 border-blue-200'
                }`}
              >
                <div className="flex items-center justify-between">
                  <span className="text-xs font-extrabold text-slate-900 uppercase tracking-wider flex items-center gap-1.5">
                    <Sparkles className="w-4 h-4 text-blue-600" />
                    <span>3. Xem Trước Cấu Trúc Sẽ Khởi Tạo</span>
                  </span>
                  {isPreviewLoading && (
                    <span className="text-[11px] font-semibold text-blue-700 animate-pulse">
                      Đang kiểm tra trùng lặp...
                    </span>
                  )}
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-center">
                  <div className="p-2.5 rounded-xl bg-white border border-slate-200">
                    <div className="text-[10px] font-bold text-slate-500 uppercase">Tổng Dãy Kệ</div>
                    <div className="text-lg font-extrabold text-slate-900 font-mono">
                      {aisleCount * racksPerAisle}
                    </div>
                  </div>
                  <div className="p-2.5 rounded-xl bg-white border border-slate-200">
                    <div className="text-[10px] font-bold text-slate-500 uppercase">Công Thức Ô Mới</div>
                    <div className="text-lg font-extrabold text-blue-700 font-mono">
                      {preview ? preview.newCount : clientTotalRequested}
                    </div>
                  </div>
                  <div className="p-2.5 rounded-xl bg-white border border-slate-200">
                    <div className="text-[10px] font-bold text-slate-500 uppercase">Tải Trọng / Ô</div>
                    <div className="text-lg font-extrabold text-emerald-700 font-mono">
                      {maxWeightKg} kg
                    </div>
                  </div>
                  <div className="p-2.5 rounded-xl bg-white border border-slate-200">
                    <div className="text-[10px] font-bold text-slate-500 uppercase">Vị Trí Trùng</div>
                    <div
                      className={`text-lg font-extrabold font-mono ${
                        (preview?.duplicateCount || 0) > 0 ? 'text-amber-600' : 'text-slate-700'
                      }`}
                    >
                      {preview?.duplicateCount ?? 0}
                    </div>
                  </div>
                </div>

                {exceedsBatchCap ? (
                  <p className="text-xs font-bold text-rose-700">
                    Tổng số ô ({clientTotalRequested}) vượt giới hạn an toàn 500 ô/đợt. Vui lòng chia nhỏ đợt tạo.
                  </p>
                ) : (
                  preview && (
                    <div className="space-y-1.5">
                      <div className="text-[11px] font-bold text-slate-700">
                        Ví dụ mã vị trí (Barcode) sẽ sinh:
                      </div>
                      <div className="flex flex-wrap gap-1.5">
                        {preview.sampleBarcodes.map((bc) => (
                          <span
                            key={bc}
                            className="px-2 py-0.5 rounded-lg bg-white border border-blue-200 text-blue-800 font-mono text-[11px] font-bold"
                          >
                            {bc}
                          </span>
                        ))}
                      </div>
                      {preview.duplicateCount > 0 && (
                        <p className="text-[11px] text-amber-800 font-medium">
                          Phát hiện {preview.duplicateCount} tọa độ đã tồn tại (ví dụ: {preview.duplicateBarcodes.slice(0, 3).join(', ')}).
                          {skipDuplicates ? ' Sẽ tự động bỏ qua khi lưu.' : ' Vui lòng đổi dãy/kệ bắt đầu hoặc bật bỏ qua trùng.'}
                        </p>
                      )}
                    </div>
                  )
                )}
              </div>
            </form>
          ) : (
            <form id="single-location-form" onSubmit={handleSubmitSingle} className="space-y-4">
              <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200 space-y-3">
                <div>
                  <label className="block text-xs font-bold text-slate-700 mb-1">
                    Phân Khu Lưu Trữ
                  </label>
                  <select
                    value={singleZoneCode}
                    onChange={(e) => setSingleZoneCode(e.target.value as ZoneType)}
                    className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-bold text-slate-900 focus:outline-none focus:border-blue-600 cursor-pointer"
                  >
                    {ALL_SINGLE_ZONES.map((z) => (
                      <option key={z.code} value={z.code}>
                        {z.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">Lối Đi (Aisle)</label>
                    <input
                      type="text"
                      required
                      value={aisle}
                      onChange={(e) => setAisle(e.target.value)}
                      placeholder="A01"
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold uppercase text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">Dãy Kệ (Rack)</label>
                    <input
                      type="text"
                      required
                      value={rack}
                      onChange={(e) => setRack(e.target.value)}
                      placeholder="R01"
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold uppercase text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">Tầng (Shelf)</label>
                    <input
                      type="text"
                      required
                      value={shelf}
                      onChange={(e) => setShelf(e.target.value)}
                      placeholder="S01"
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold uppercase text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">Ô (Bin)</label>
                    <input
                      type="text"
                      required
                      value={bin}
                      onChange={(e) => setBin(e.target.value)}
                      placeholder="B01"
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold uppercase text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Tải Trọng Tối Đa (kg)
                    </label>
                    <input
                      type="number"
                      min={1}
                      step="any"
                      required
                      value={singleMaxWeightKg}
                      onChange={(e) => setSingleMaxWeightKg(Math.max(1, Number(e.target.value)))}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono font-bold text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                  <div>
                    <label className="block text-[11px] font-bold text-slate-700 mb-1">
                      Mã Barcode Tùy Chỉnh (Bỏ trống = tự sinh)
                    </label>
                    <input
                      type="text"
                      value={customBarcode}
                      onChange={(e) => setCustomBarcode(e.target.value)}
                      placeholder={generatedSingleBarcode}
                      className="w-full px-3 py-2 bg-white border border-slate-300 rounded-xl text-xs font-mono text-slate-900 focus:outline-none focus:border-blue-600"
                    />
                  </div>
                </div>

                <div className="p-3 rounded-xl bg-blue-50 border border-blue-200 text-xs flex items-center justify-between">
                  <span className="font-semibold text-blue-900">Mã Barcode vị trí sẽ lưu:</span>
                  <span className="font-mono font-extrabold text-blue-700">{generatedSingleBarcode}</span>
                </div>
              </div>
            </form>
          )}
        </div>

        {/* Footer */}
        <div className="px-6 py-4 bg-slate-50 border-t border-slate-200 flex items-center justify-end gap-2.5 shrink-0">
          <button
            type="button"
            onClick={onClose}
            className="px-4 py-2 rounded-xl bg-white hover:bg-slate-100 text-slate-700 border border-slate-300 text-xs font-bold transition-colors cursor-pointer"
          >
            Hủy Bỏ
          </button>
          {mode === 'BATCH' ? (
            <button
              type="submit"
              form="batch-structure-form"
              disabled={isSubmitting || exceedsBatchCap || (preview !== null && preview.newCount === 0)}
              className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 disabled:cursor-not-allowed text-white text-xs font-bold shadow-md shadow-blue-200 flex items-center gap-1.5 transition-all cursor-pointer"
            >
              <CheckCircle2 className="w-4 h-4" />
              <span>
                {isSubmitting
                  ? 'Đang Khởi Tạo...'
                  : `Xác Nhận Tạo ${preview ? preview.newCount : clientTotalRequested} Ô Kệ`}
              </span>
            </button>
          ) : (
            <button
              type="submit"
              form="single-location-form"
              disabled={isSubmitting}
              className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white text-xs font-bold shadow-md shadow-blue-200 flex items-center gap-1.5 transition-all cursor-pointer"
            >
              <CheckCircle2 className="w-4 h-4" />
              <span>{isSubmitting ? 'Đang Lưu...' : 'Tạo Vị Trí Ô Kệ'}</span>
            </button>
          )}
        </div>
      </div>
    </div>
  );
};

