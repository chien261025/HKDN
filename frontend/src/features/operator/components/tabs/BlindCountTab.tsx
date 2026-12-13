import React, { useState, useEffect, useMemo } from 'react';
import {
  ClipboardCheck,
  CheckCircle2,
  ScanLine,
  AlertCircle,
  RefreshCw,
  MapPin,
  Package,
  Layers,
  ChevronRight,
  ShieldAlert,
  ArrowRight,
  Sparkles,
  RotateCcw,
} from 'lucide-react';
import {
  operatorService,
  LocationDto,
  ProductDto,
  AuditSessionDto,
  AuditItemDto,
} from '../../services/operatorService';
import { soundEffects } from '../../utils/soundEffects';
import { authService } from '../../../auth/services/authService';

interface BlindCountTabProps {
  onOpenScanner: () => void;
  scannedCode?: string | null;
  onClearScannedCode?: () => void;
  isCompact?: boolean;
  targetAuditCode?: string | null;
}

/** Sắp xếp ưu tiên: (1) Đang đếm / Cần đếm lại V2 lên đầu, (2) Chờ duyệt, (3) Đã duyệt — giữ nguyên thứ tự mới nhất trước từ Backend */
function prioritizeAuditsForOperator(list: AuditSessionDto[]): AuditSessionDto[] {
  const rankOf = (a: AuditSessionDto) => {
    const hasRecount = Boolean(a.items?.some((it) => it.recountRequired));
    if (a.status === 'IN_PROGRESS' || a.status === 'PENDING' || hasRecount) return 0;
    if (a.status === 'COMPLETED') return 1;
    return 2;
  };
  return [...list].sort((a, b) => rankOf(a) - rankOf(b));
}

export const BlindCountTab: React.FC<BlindCountTabProps> = ({
  onOpenScanner,
  scannedCode,
  onClearScannedCode,
  isCompact,
  targetAuditCode,
}) => {
  const [locations, setLocations] = useState<LocationDto[]>([]);
  const [products, setProducts] = useState<ProductDto[]>([]);
  const [auditSessions, setAuditSessions] = useState<AuditSessionDto[]>([]);
  const [selectedAuditId, setSelectedAuditId] = useState<number | null>(null);
  const [selectedItemId, setSelectedItemId] = useState<number | null>(null);

  const [countedQty, setCountedQty] = useState('');
  const [notes, setNotes] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [notice, setNotice] = useState<{ msg: string; type: 'success' | 'error' } | null>(null);

  const loadData = async () => {
    try {
      const [locs, prods, audits] = await Promise.all([
        operatorService.getLocations(),
        operatorService.getProducts(),
        operatorService.getAuditSessions(),
      ]);
      const sortedAudits = prioritizeAuditsForOperator(audits);
      setLocations(locs);
      setProducts(prods);
      setAuditSessions(sortedAudits);

      // Nếu điều hướng từ thông báo (?auditCode=...) thì chọn đúng đợt đó, ngược lại chọn đợt mới nhất đang đếm / cần V2
      const requestedAudit = targetAuditCode
        ? sortedAudits.find((a) => a.auditCode.toUpperCase() === targetAuditCode.toUpperCase())
        : null;
      const targetAudit = requestedAudit || (sortedAudits.length > 0 ? sortedAudits[0] : null);

      if (targetAudit) {
        setSelectedAuditId(targetAudit.id);
        const pendingItem = targetAudit.items?.find(
          (it) => it.status === 'PENDING' || it.countedQty == null || it.recountRequired
        );
        if (pendingItem) {
          setSelectedItemId(pendingItem.id);
          setCountedQty(pendingItem.recountRequired || pendingItem.countedQty == null ? '' : String(pendingItem.countedQty));
        } else if (targetAudit.items && targetAudit.items.length > 0) {
          setSelectedItemId(targetAudit.items[0].id);
        }
      }
    } catch (err: any) {
      console.warn('Lỗi tải dữ liệu kiểm kê:', err);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  // Tự động đồng bộ danh sách kiểm kê qua SSE và nền 4s/lần mà không làm mất số lượng đang nhập
  useEffect(() => {
    const silentSyncAudits = async () => {
      try {
        const fresh = prioritizeAuditsForOperator(await operatorService.getAuditSessions());
        setAuditSessions(fresh);
        setSelectedAuditId((prevId) => {
          if (prevId && fresh.some((a) => a.id === prevId)) return prevId;
          return fresh.length > 0 ? fresh[0].id : null;
        });
      } catch {
        // Bỏ qua lỗi mạng tạm thời khi đồng bộ nền
      }
    };

    const handleRealtime = (e: Event) => {
      const msg = (e as CustomEvent)?.detail;
      if (msg?.type?.includes('AUDIT')) {
        silentSyncAudits();
      }
    };
    window.addEventListener('smart_wms_realtime_notification', handleRealtime);

    const timer = window.setInterval(() => {
      if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
        silentSyncAudits();
      }
    }, 4000);

    return () => {
      window.removeEventListener('smart_wms_realtime_notification', handleRealtime);
      window.clearInterval(timer);
    };
  }, []);

  // Tự động chuyển sang đúng đợt kiểm kê khi người dùng bấm vào thông báo (?auditCode=...)
  useEffect(() => {
    if (!targetAuditCode) return;
    const upper = targetAuditCode.toUpperCase();
    const applyMatch = (list: AuditSessionDto[]) => {
      const found = list.find((a) => a.auditCode.toUpperCase() === upper);
      if (!found) return false;
      setSelectedAuditId(found.id);
      const nextItem =
        found.items?.find((it) => it.status === 'PENDING' || it.countedQty == null || it.recountRequired) ||
        found.items?.[0];
      if (nextItem) {
        setSelectedItemId(nextItem.id);
        setCountedQty(nextItem.recountRequired || nextItem.countedQty == null ? '' : String(nextItem.countedQty));
      }
      return true;
    };

    if (!applyMatch(auditSessions)) {
      operatorService.getAuditSessions().then((fresh) => {
        const sorted = prioritizeAuditsForOperator(fresh);
        setAuditSessions(sorted);
        applyMatch(sorted);
      }).catch(() => {});
    }
  }, [targetAuditCode]);

  const currentAudit = useMemo(() => {
    return auditSessions.find((a) => a.id === selectedAuditId) || null;
  }, [auditSessions, selectedAuditId]);

  const auditItems: AuditItemDto[] = useMemo(() => {
    return currentAudit?.items || [];
  }, [currentAudit]);

  const activeItem = useMemo(() => {
    if (!selectedItemId) {
      return auditItems.length > 0 ? auditItems[0] : null;
    }
    return auditItems.find((it) => it.id === selectedItemId) || null;
  }, [auditItems, selectedItemId]);

  const currentUsername = authService.getCurrentSession()?.username;
  const isActiveRecountTask = Boolean(activeItem?.recountRequired);
  const isSameRound1Counter = Boolean(
    isActiveRecountTask &&
      currentUsername &&
      activeItem?.countedByUsername &&
      activeItem.countedByUsername === currentUsername
  );

  // Đếm thống kê tiến độ
  const totalItemsCount = auditItems.length;
  const countedItemsCount = auditItems.filter(
    (it) => it.countedQty != null || it.status !== 'PENDING'
  ).length;
  const progressPercent =
    totalItemsCount > 0 ? Math.round((countedItemsCount / totalItemsCount) * 100) : 0;

  // Xử lý mã quét từ camera / súng quét PDA
  useEffect(() => {
    if (!scannedCode) return;

    const codeUpper = scannedCode.trim().toUpperCase();

    // 1. Kiểm tra xem có trùng mã ô kệ hoặc SKU trong danh sách nhiệm vụ kiểm kê không
    const matchedItem = auditItems.find(
      (it) =>
        it.locationBarcode.toUpperCase() === codeUpper ||
        it.sku.toUpperCase() === codeUpper ||
        (it.barcode && it.barcode.toUpperCase() === codeUpper)
    );

    if (matchedItem) {
      soundEffects.playSuccessBeep();
      setSelectedItemId(matchedItem.id);
      setNotice({
        msg: `[PDA] Đã nhận diện ô ${matchedItem.locationBarcode} - ${matchedItem.productName}`,
        type: 'success',
      });
    } else {
      soundEffects.playErrorBuzz();
      setNotice({
        msg: `[PDA] Mã "${scannedCode}" không thuộc đợt kiểm kê hiện tại!`,
        type: 'error',
      });
    }

    onClearScannedCode?.();
  }, [scannedCode, auditItems, onClearScannedCode]);

  const handleQuickQtyAdjust = (delta: number) => {
    const cur = parseInt(countedQty || '0', 10);
    const next = Math.max(0, (isNaN(cur) ? 0 : cur) + delta);
    setCountedQty(String(next));
  };

  const handleSubmitCount = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedAuditId || !activeItem) {
      soundEffects.playErrorBuzz();
      setNotice({ msg: 'Chưa có vị trí ô kệ nào được chọn để kiểm đếm!', type: 'error' });
      return;
    }

    if (!countedQty || isNaN(parseInt(countedQty, 10)) || parseInt(countedQty, 10) < 0) {
      soundEffects.playErrorBuzz();
      setNotice({ msg: 'Vui lòng nhập số lượng kiểm đếm thực tế hợp lệ (>= 0)!', type: 'error' });
      return;
    }

    setSubmitting(true);
    setNotice(null);

    try {
      const qty = parseInt(countedQty, 10);

      if (activeItem.recountRequired) {
        await operatorService.recountAuditItem(selectedAuditId, activeItem.id, qty, notes);
      } else {
        await operatorService.recordAuditCount(
          selectedAuditId,
          activeItem.locationId,
          activeItem.productId,
          qty,
          notes,
          activeItem.id
        );
      }

      soundEffects.playCompleteChime();
      setNotice({
        msg: activeItem.recountRequired
          ? `Hoàn tất phúc tra Vòng 2: Đã xác minh ${qty} ${activeItem.unit} tại ô ${activeItem.locationBarcode}!`
          : `Thành công: Đã ghi nhận ${qty} ${activeItem.unit} tại ô ${activeItem.locationBarcode}!`,
        type: 'success',
      });
      setCountedQty('');
      setNotes('');

      // Tải lại dữ liệu đợt kiểm kê để cập nhật trạng thái (giữ nguyên thứ tự ưu tiên)
      const refreshedAudits = prioritizeAuditsForOperator(await operatorService.getAuditSessions());
      setAuditSessions(refreshedAudits);

      // Tự động chuyển sang ô tiếp theo chưa kiểm hoặc cần đếm lại Vòng 2
      const refreshedCurrent = refreshedAudits.find((a) => a.id === selectedAuditId);
      const nextPending = refreshedCurrent?.items?.find(
        (it) => it.id !== activeItem.id && (it.status === 'PENDING' || it.countedQty == null || it.recountRequired)
      );
      if (nextPending) {
        setSelectedItemId(nextPending.id);
      }
    } catch (err: any) {
      soundEffects.playErrorBuzz();
      setNotice({
        msg: 'Lỗi ghi nhận kiểm đếm: ' + (err.response?.data?.message || err.message),
        type: 'error',
      });
    } finally {
      setSubmitting(false);
      setTimeout(() => setNotice(null), 6000);
    }
  };

  return (
    <div className="space-y-4 pb-20">
      {/* Header Banner */}
      <div className="p-4 rounded-2xl bg-white border border-slate-200 flex items-center justify-between shadow-xs">
        <div className="flex items-center gap-3">
          <div className="p-2.5 rounded-xl bg-emerald-50 text-emerald-700 border border-emerald-200">
            <ClipboardCheck className="w-5 h-5" />
          </div>
          <div>
            <h2 className="text-xs font-bold text-slate-900 uppercase tracking-wider">
              Kiểm Đếm Thực Tế
            </h2>
          </div>
        </div>
        <button
          onClick={loadData}
          title="Tải lại danh sách"
          className="p-2 text-slate-400 hover:text-slate-700 rounded-xl hover:bg-slate-50 transition"
        >
          <RefreshCw className="w-4 h-4" />
        </button>
      </div>

      {notice && (
        <div
          className={`p-3.5 rounded-xl text-xs font-semibold flex items-center gap-2 ${
            notice.type === 'success'
              ? 'bg-emerald-50 text-emerald-800 border border-emerald-200'
              : 'bg-rose-50 text-rose-800 border border-rose-200'
          }`}
        >
          {notice.type === 'success' ? (
            <CheckCircle2 className="w-4 h-4 text-emerald-600 shrink-0" />
          ) : (
            <AlertCircle className="w-4 h-4 text-rose-600 shrink-0" />
          )}
          <span>{notice.msg}</span>
        </div>
      )}

      {/* Layout 2 Cột Chuẩn Trạm Vận Hành & PDA */}
      <div className={`grid grid-cols-1 ${isCompact ? '' : 'lg:grid-cols-2'} gap-4 items-start`}>
        {/* Cột Trái: Đợt Kiểm Kê & Danh Sách Ô Kệ */}
        <div className="space-y-4">
          {/* Đợt Kiểm Kê & Tiến Độ Hoàn Thành */}
          <div className="p-4 rounded-2xl bg-white border border-slate-200 shadow-xs space-y-3">
            <div className="flex items-center justify-between">
              <span className="text-2xs font-extrabold uppercase text-slate-500 tracking-wider">
                Đợt Kiểm Kê Được Giao
              </span>
              {currentAudit && (
                <span
                  className={`text-2xs px-2 py-0.5 rounded-full font-bold uppercase tracking-wider ${
                    currentAudit.status === 'COMPLETED' || currentAudit.status === 'APPROVED'
                      ? 'bg-emerald-100 text-emerald-800'
                      : 'bg-indigo-100 text-indigo-800'
                  }`}
                >
                  {currentAudit.status === 'IN_PROGRESS'
                    ? 'Đang kiểm kê'
                    : currentAudit.status === 'PENDING'
                    ? 'Chờ kiểm kê'
                    : currentAudit.status === 'COMPLETED'
                    ? 'Chờ duyệt'
                    : currentAudit.status === 'APPROVED'
                    ? 'Đã duyệt'
                    : currentAudit.status}
                </span>
              )}
            </div>

            <select
              value={selectedAuditId || ''}
              onChange={(e) => {
                const newAuditId = Number(e.target.value);
                setSelectedAuditId(newAuditId);
                  const found = auditSessions.find((a) => a.id === newAuditId);
                  if (found && found.items && found.items.length > 0) {
                    const pending = found.items.find(
                      (it) => it.status === 'PENDING' || it.countedQty == null || it.recountRequired
                    );
                    const nextTarget = pending || found.items[0];
                    setSelectedItemId(nextTarget.id);
                    setCountedQty(nextTarget.recountRequired || nextTarget.countedQty == null ? '' : String(nextTarget.countedQty));
                  } else {
                    setSelectedItemId(null);
                  }
              }}
              className="w-full px-3 py-2.5 min-h-[42px] bg-slate-50 border border-slate-300 rounded-xl text-xs font-bold text-slate-800 focus:outline-none focus:border-indigo-500"
            >
              {auditSessions.map((a) => {
                const hasRecount = Boolean(a.items?.some((it) => it.recountRequired));
                const tag = hasRecount
                  ? '[Cần đếm lại V2]'
                  : a.status === 'IN_PROGRESS'
                  ? '[Đang đếm]'
                  : a.status === 'COMPLETED'
                  ? '[Chờ duyệt]'
                  : '[Đã duyệt]';
                return (
                  <option key={a.id} value={a.id}>
                    {tag} {a.auditCode} — {a.notes || 'Kiểm kê định kỳ'}
                  </option>
                );
              })}
            </select>

            {/* Progress bar */}
            <div className="space-y-1.5 pt-1">
              <div className="flex justify-between text-2xs font-bold text-slate-600">
                <span>Tiến độ đếm: {countedItemsCount}/{totalItemsCount} vị trí</span>
                <span className="text-indigo-600 font-extrabold">{progressPercent}%</span>
              </div>
              <div className="w-full h-2 bg-slate-100 rounded-full overflow-hidden border border-slate-200">
                <div
                  className="h-full bg-linear-to-r from-indigo-500 to-emerald-500 transition-all duration-500"
                  style={{ width: `${progressPercent}%` }}
                />
              </div>
            </div>
          </div>

          {/* Bảng Danh Sách Ô Kệ Phân Công (Worklist) */}
          <div className="p-4 rounded-2xl bg-white border border-slate-200 shadow-xs space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-1.5">
                <Layers className="w-4 h-4 text-indigo-600" />
                <h3 className="text-xs font-bold text-slate-800 uppercase tracking-wider">
                  Danh Sách Ô Kệ Phân Công ({totalItemsCount})
                </h3>
              </div>
              <span className="text-2xs text-slate-400 font-medium">Bấm vào ô để đếm</span>
            </div>

            {auditItems.length === 0 ? (
              <div className="p-6 text-center text-xs text-slate-500 bg-slate-50 rounded-xl border border-dashed border-slate-200">
                Đợt kiểm kê này chưa có danh mục ô kệ nào được phân công.
              </div>
            ) : (
              <div className="space-y-2 max-h-[480px] overflow-y-auto pr-1">
                {auditItems.map((item, idx) => {
                  const isSelected = activeItem?.id === item.id;
                  const isCounted = item.countedQty != null || item.status !== 'PENDING';

                  return (
                    <div
                      key={item.id}
                      onClick={() => {
                        setSelectedItemId(item.id);
                        // Nếu cần đếm lại Vòng 2 thì xóa trắng số liệu cũ để giữ tính khách quan kiểm mù
                        setCountedQty(
                          item.recountRequired || item.countedQty == null ? '' : String(item.countedQty)
                        );
                        setTimeout(() => {
                          const el = document.getElementById('blind-count-active-form');
                          if (el) el.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
                        }, 60);
                      }}
                      className={`p-3 rounded-xl border transition cursor-pointer flex items-center justify-between gap-3 ${
                        isSelected
                          ? 'bg-indigo-50/70 border-indigo-400 ring-2 ring-indigo-200'
                          : isCounted
                          ? 'bg-slate-50/60 border-slate-200 hover:border-slate-300'
                          : 'bg-white border-slate-200 hover:border-indigo-300'
                      }`}
                    >
                      <div className="flex items-start gap-2.5 min-w-0">
                        <div
                          className={`w-6 h-6 rounded-lg text-2xs font-extrabold flex items-center justify-center shrink-0 mt-0.5 ${
                            isCounted
                              ? 'bg-emerald-100 text-emerald-800 border border-emerald-300'
                              : 'bg-slate-100 text-slate-600 border border-slate-200'
                          }`}
                        >
                          {idx + 1}
                        </div>

                        <div className="min-w-0 space-y-0.5">
                          <div className="flex items-center gap-2 flex-wrap">
                            <span className="text-xs font-mono font-extrabold text-slate-900">
                              {item.locationBarcode}
                            </span>
                            {item.zoneCode && (
                              <span className="text-2xs px-1.5 py-0.2 bg-slate-100 text-slate-600 rounded font-semibold">
                                {item.zoneCode}
                              </span>
                            )}
                          </div>
                          <p className="text-xs text-slate-700 font-semibold truncate">
                            {item.productName}
                          </p>
                          <p className="text-2xs text-slate-400 font-mono">
                            SKU: {item.sku} • Lô: <span className="text-indigo-700 font-bold">{item.batchNumber || '—'}</span> • ĐVT: {item.unit}
                            {currentAudit?.isBlindCount === false && item.systemQty != null && (
                              <>
                                {' '}• Tồn sổ sách:{' '}
                                <span className="text-blue-700 font-bold">
                                  {item.systemQty} {item.unit}
                                </span>
                              </>
                            )}
                          </p>
                        </div>
                      </div>

                      <div className="text-right shrink-0">
                        {item.recountRequired ? (
                          <span className="inline-flex items-center gap-1 text-2xs px-2.5 py-0.5 rounded-full font-extrabold bg-amber-50 text-amber-800 border border-amber-300">
                            <RotateCcw className="w-3 h-3 text-amber-600" />
                            Cần đếm lại V2
                          </span>
                        ) : item.isVerified && item.secondCountQty != null ? (
                          <span className="inline-flex items-center gap-1 text-2xs px-2.5 py-0.5 rounded-full font-extrabold bg-emerald-50 text-emerald-700 border border-emerald-200">
                            <CheckCircle2 className="w-3 h-3 text-emerald-600" />
                            V2: {item.countedQty} {item.unit}
                          </span>
                        ) : isCounted ? (
                          <div>
                            <span className="inline-flex items-center gap-1 text-2xs px-2.5 py-0.5 rounded-full font-extrabold bg-blue-50 text-blue-700 border border-blue-200">
                              <CheckCircle2 className="w-3 h-3 text-blue-600" />
                              {item.countedQty === 0 ? `Đếm = 0 ${item.unit}` : `${item.countedQty} ${item.unit}`}
                            </span>
                            <p className="text-3xs text-slate-400 font-medium mt-0.5">
                              Đã lưu kết quả đếm
                            </p>
                          </div>
                        ) : (
                          <span className="text-2xs px-2.5 py-0.5 rounded-full font-bold bg-slate-100 text-slate-600 border border-slate-200">
                            Chờ kiểm đếm
                          </span>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>

        {/* Cột Phải: Form Kiểm Đếm Cho Vị Trí Đang Chọn (Sticky trên Desktop) */}
        <div className="space-y-4 lg:sticky lg:top-4">
          {activeItem ? (
            <form id="blind-count-active-form" onSubmit={handleSubmitCount} className="space-y-3">
              <div className="p-4 rounded-2xl bg-white border border-slate-200 shadow-xs space-y-3">
                <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
                  <span className="text-2xs font-extrabold uppercase text-indigo-600 tracking-wider flex items-center gap-1">
                    {isActiveRecountTask ? (
                      <>
                        <RotateCcw className="w-3.5 h-3.5 text-amber-600" />
                        <span className="text-amber-700">Đếm Lại Vòng 2</span>
                      </>
                    ) : (
                      <>
                        <MapPin className="w-3.5 h-3.5" /> Vị Trí Đang Kiểm Đếm
                      </>
                    )}
                  </span>
                  <button
                    type="button"
                    onClick={onOpenScanner}
                    className="flex items-center gap-1 text-xs font-bold text-indigo-600 hover:text-indigo-800 bg-indigo-50 px-2.5 py-1 rounded-lg border border-indigo-200 cursor-pointer"
                  >
                    <ScanLine className="w-3.5 h-3.5" /> Quét mã vạch
                  </button>
                </div>

                <div className="p-3 bg-slate-50 rounded-xl border border-slate-200 space-y-2">
                  <div className="flex items-center justify-between">
                    <div>
                      <span className="text-2xs text-slate-400 font-bold uppercase">Mã Ô Kệ (Bin)</span>
                      <p className="text-sm font-mono font-extrabold text-slate-900">
                        {activeItem.locationBarcode}
                      </p>
                    </div>
                    <div className="text-right">
                      <span className="text-2xs text-slate-400 font-bold uppercase">Khu Vực</span>
                      <p className="text-xs font-bold text-slate-700">
                        {activeItem.zoneCode || 'ZONE_A'}
                      </p>
                    </div>
                  </div>

                  <div className="pt-2 border-t border-slate-200/80 flex items-center gap-2">
                    <Package className="w-4 h-4 text-slate-400 shrink-0" />
                    <div className="min-w-0">
                      <p className="text-xs font-bold text-slate-900 leading-tight">
                        {activeItem.productName}
                      </p>
                      <p className="text-2xs text-slate-500 font-mono">
                        Mã SKU: {activeItem.sku} | Lô: <strong className="text-indigo-700">{activeItem.batchNumber || '—'}</strong>{activeItem.expiryDate ? ` (HSD: ${activeItem.expiryDate})` : ''} | ĐVT: {activeItem.unit}
                      </p>
                    </div>
                  </div>

                  {currentAudit?.isBlindCount === false && activeItem.systemQty != null && (
                    <div className="pt-2 border-t border-slate-200/80 flex items-center justify-between text-xs">
                      <span className="font-semibold text-slate-600">Tồn sổ sách hệ thống:</span>
                      <span className="font-mono font-extrabold text-blue-700 bg-blue-50 px-2.5 py-0.5 rounded-md border border-blue-200">
                        {activeItem.systemQty} {activeItem.unit}
                      </span>
                    </div>
                  )}
                </div>

                {/* Input Số Lượng Đếm Được */}
                <div className="space-y-1.5 pt-1">
                  <div className="flex items-center justify-between gap-2">
                    <label className="text-2xs font-extrabold uppercase text-slate-600 tracking-wider block">
                      Số Lượng Thực Tế Đếm Được ({activeItem.unit}):
                    </label>
                    {currentAudit?.isBlindCount === false && activeItem.systemQty != null && (
                      <div className="flex items-center gap-1.5">
                        {countedQty !== '' && !isNaN(parseInt(countedQty, 10)) && (() => {
                          const diff = parseInt(countedQty, 10) - activeItem.systemQty!;
                          return (
                            <span
                              className={`text-2xs font-mono font-bold px-2 py-0.5 rounded border ${
                                diff === 0
                                  ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
                                  : diff < 0
                                  ? 'bg-rose-50 text-rose-700 border-rose-200'
                                  : 'bg-amber-50 text-amber-700 border-amber-200'
                              }`}
                            >
                              {diff === 0 ? 'Khớp' : `Lệch ${diff > 0 ? `+${diff}` : diff}`}
                            </span>
                          );
                        })()}
                        <button
                          type="button"
                          onClick={() => setCountedQty(String(activeItem.systemQty))}
                          className="text-2xs font-bold px-2 py-0.5 rounded bg-slate-100 hover:bg-blue-50 text-slate-700 hover:text-blue-700 border border-slate-300 transition cursor-pointer"
                        >
                          Khớp ({activeItem.systemQty})
                        </button>
                      </div>
                    )}
                  </div>
                  <div className="relative">
                    <input
                      type="number"
                      value={countedQty}
                      onChange={(e) => setCountedQty(e.target.value)}
                      placeholder="Nhập số lượng đếm được..."
                      className="w-full px-4 py-3 bg-slate-50 border border-slate-300 rounded-xl text-lg font-bold font-mono text-center text-slate-900 focus:outline-none focus:border-emerald-600 focus:bg-white"
                      min="0"
                      autoFocus
                    />
                  </div>

                  {/* Phím bấm nhanh điều chỉnh số lượng */}
                  <div className="grid grid-cols-5 gap-1.5 pt-1">
                    <button
                      type="button"
                      onClick={() => handleQuickQtyAdjust(-5)}
                      className="py-2.5 min-h-[42px] bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-bold transition cursor-pointer"
                    >
                      -5
                    </button>
                    <button
                      type="button"
                      onClick={() => handleQuickQtyAdjust(-1)}
                      className="py-2.5 min-h-[42px] bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-lg text-xs font-bold transition cursor-pointer"
                    >
                      -1
                    </button>
                    <button
                      type="button"
                      onClick={() => handleQuickQtyAdjust(+1)}
                      className="py-2.5 min-h-[42px] bg-emerald-50 hover:bg-emerald-100 text-emerald-800 border border-emerald-200 rounded-lg text-xs font-bold transition cursor-pointer"
                    >
                      +1
                    </button>
                    <button
                      type="button"
                      onClick={() => handleQuickQtyAdjust(+5)}
                      className="py-2.5 min-h-[42px] bg-emerald-50 hover:bg-emerald-100 text-emerald-800 border border-emerald-200 rounded-lg text-xs font-bold transition cursor-pointer"
                    >
                      +5
                    </button>
                    <button
                      type="button"
                      onClick={() => handleQuickQtyAdjust(+10)}
                      className="py-2.5 min-h-[42px] bg-emerald-50 hover:bg-emerald-100 text-emerald-800 border border-emerald-200 rounded-lg text-xs font-bold transition cursor-pointer"
                    >
                      +10
                    </button>
                  </div>
                </div>

                {/* Ghi chú */}
                <div className="space-y-1">
                  <label className="text-2xs font-extrabold uppercase text-slate-500 tracking-wider block">
                    Ghi Chú Kiểm Đếm (Tùy Chọn):
                  </label>
                  <input
                    type="text"
                    value={notes}
                    onChange={(e) => setNotes(e.target.value)}
                    placeholder="VD: Hộp nguyên seal, không móp méo..."
                    className="w-full px-3 py-2 bg-slate-50 border border-slate-200 rounded-xl text-xs text-slate-700 focus:outline-none focus:border-indigo-400"
                  />
                </div>

                {/* Nút Submit */}
                <button
                  type="submit"
                  disabled={
                    submitting ||
                    countedQty === '' ||
                    isSameRound1Counter ||
                    currentAudit?.status === 'APPROVED' ||
                    (currentAudit?.status === 'COMPLETED' && !isActiveRecountTask)
                  }
                  className={`w-full py-3.5 rounded-2xl disabled:bg-slate-200 disabled:text-slate-400 text-white font-extrabold text-sm shadow-md transition-all active:scale-98 flex items-center justify-center gap-2 cursor-pointer ${
                    isActiveRecountTask
                      ? 'bg-amber-600 hover:bg-amber-700 shadow-amber-200'
                      : 'bg-emerald-600 hover:bg-emerald-700 shadow-emerald-200'
                  }`}
                >
                  {isActiveRecountTask ? <RotateCcw className="w-4 h-4" /> : <ClipboardCheck className="w-4 h-4" />}
                  <span>
                    {currentAudit?.status === 'APPROVED'
                      ? 'Đợt Kiểm Kê Đã Chốt Sổ Cái'
                      : isSameRound1Counter
                      ? 'Chờ Người Khác Đếm Lại V2'
                      : isActiveRecountTask
                      ? submitting
                        ? 'Đang Lưu Kết Quả Vòng 2...'
                        : 'Xác Nhận Đếm Lại Vòng 2'
                      : currentAudit?.status === 'COMPLETED'
                      ? 'Đợt Kiểm Kê Đã Chốt Số Liệu V1'
                      : submitting
                      ? 'Đang Ghi Nhận Kiểm Đếm...'
                      : activeItem.countedQty != null
                      ? 'Cập Nhật Lại Số Lượng Đếm'
                      : 'Xác Nhận & Lưu Kết Quả'}
                  </span>
                </button>
              </div>
            </form>
          ) : (
            <div className="p-8 text-center bg-white rounded-2xl border border-slate-200 space-y-2">
              <CheckCircle2 className="w-10 h-10 text-emerald-500 mx-auto" />
              <h4 className="text-sm font-bold text-slate-800">
                Đã hoàn thành toàn bộ nhiệm vụ kiểm đếm!
              </h4>
              <p className="text-xs text-slate-500">
                Tất cả vị trí trong đợt kiểm kê đã được ghi nhận. Số liệu đã được đồng bộ lên máy chủ để
                Trưởng kho xem xét và phê duyệt.
              </p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
