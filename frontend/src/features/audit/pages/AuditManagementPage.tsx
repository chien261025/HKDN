import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AuditHeader, AuditFilterStatus } from '../components/AuditHeader';
import { AuditSessionsList } from '../components/AuditSessionsList';
import { CreateAuditSessionModal } from '../components/CreateAuditSessionModal';
import { AuditDiscrepancyModal } from '../components/AuditDiscrepancyModal';
import { AuditCountingModal } from '../components/AuditCountingModal';
import { AuditSession, CreateAuditPayload } from '../types';
import { auditService } from '../services/auditService';
import { warehouseService } from '../../masterdata/services/warehouseService';
import { useNotifications } from '../../notifications/context/NotificationContext';
import { authService } from '../../auth/services/authService';
import { hasPermission } from '../../auth/utils/permissionUtils';

export const AuditManagementPage: React.FC = () => {
  const { addToast } = useNotifications();
  const [searchParams, setSearchParams] = useSearchParams();
  const [sessions, setSessions] = useState<AuditSession[]>([]);
  const [selectedWarehouse, setSelectedWarehouse] = useState<string>(() => warehouseService.getActiveWarehouseId() || 'ALL');
  const [statusFilter, setStatusFilter] = useState<AuditFilterStatus>('ALL');
  const [highlightedAuditCode, setHighlightedAuditCode] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [lastUpdated, setLastUpdated] = useState<string>(() => new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }));
  const [isCreateModalOpen, setIsCreateModalOpen] = useState(false);

  useEffect(() => {
    if (searchParams.get('create') === 'true' && hasPermission('AUDIT_CREATE')) {
      setIsCreateModalOpen(true);
    }
  }, [searchParams]);

  const [selectedSession, setSelectedSession] = useState<AuditSession | null>(null);
  const [countingSession, setCountingSession] = useState<AuditSession | null>(null);

  const urlAuditCode = searchParams.get('auditCode') || searchParams.get('adjCode');
  useEffect(() => {
    if (!urlAuditCode) return;

    const findMatch = (list: AuditSession[]) =>
      list.find(
        (s) =>
          s.auditCode === urlAuditCode ||
          s.adjustmentCode === urlAuditCode ||
          urlAuditCode.includes(s.auditCode) ||
          (s.adjustmentCode && urlAuditCode.includes(s.adjustmentCode))
      );

    const match = findMatch(sessions);
    if (match) {
      setStatusFilter('ALL');
      setHighlightedAuditCode(match.auditCode);
      setSelectedSession(match);
      return;
    }

    // Nếu đang lọc theo 1 chi nhánh khác (VD WH02) hoặc danh sách chưa tải đợt mới -> tải toàn hệ thống để tìm đúng phiếu
    let cancelled = false;
    auditService.getAuditSessions(undefined).then((allList) => {
      if (cancelled || allList.length === 0) return;
      const foundInAll = findMatch(allList);
      if (foundInAll) {
        setSelectedWarehouse('ALL');
        setSessions(allList);
        setStatusFilter('ALL');
        setHighlightedAuditCode(foundInAll.auditCode);
        setSelectedSession(foundInAll);
      }
    });

    return () => {
      cancelled = true;
    };
  }, [urlAuditCode, sessions]);

  const fetchSessions = async (whIdStr = selectedWarehouse, silent = false) => {
    if (!silent) setLoading(true);
    try {
      const match = String(whIdStr).match(/\d+/);
      const targetWhId = whIdStr === 'ALL' ? undefined : (match ? Number(match[0]) : undefined);
      const data = await auditService.getAuditSessions(targetWhId);
      setSessions(data);
      setLastUpdated(new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }));
      setSelectedSession((prev) => (prev ? data.find((s) => s.id === prev.id) || prev : null));
      setCountingSession((prev) => (prev ? data.find((s) => s.id === prev.id) || prev : null));
    } catch (err) {
      if (!silent) console.error('Lỗi tải danh sách đợt kiểm kê:', err);
    } finally {
      if (!silent) setLoading(false);
    }
  };

  const normalizeWhCode = (wh?: string): string => {
    if (!wh || wh === 'ALL') return 'ALL';
    const s = String(wh).trim();
    if (s.startsWith('WH')) return s;
    const num = parseInt(s, 10);
    return !isNaN(num) ? `WH0${num}` : s;
  };

  const handleWarehouseChange = (whIdStr: string) => {
    const norm = normalizeWhCode(whIdStr);
    setSelectedWarehouse(norm);
    warehouseService.setActiveWarehouseId(norm);
    window.dispatchEvent(new CustomEvent('smart_wms_warehouse_changed', { detail: norm }));
    fetchSessions(norm);
  };

  // Lắng nghe sự kiện đổi kho từ Global Header
  useEffect(() => {
    const handleWhChange = (e: any) => {
      const raw = e.detail || warehouseService.getActiveWarehouseId() || 'ALL';
      const newWh = normalizeWhCode(raw);
      setSelectedWarehouse(newWh);
      fetchSessions(newWh);
    };

    window.addEventListener('smart_wms_warehouse_changed', handleWhChange);
    return () => window.removeEventListener('smart_wms_warehouse_changed', handleWhChange);
  }, []);

  useEffect(() => {
    fetchSessions(selectedWarehouse);
  }, []);

  // Tự động đồng bộ tức thì qua SSE & cập nhật nền 4s/lần khi tab đang mở (không cần F5 khi Thủ kho nhập)
  useEffect(() => {
    const handleRealtime = (e: Event) => {
      const msg = (e as CustomEvent)?.detail;
      if (msg?.type?.includes('AUDIT')) {
        fetchSessions(selectedWarehouse, true);
      }
    };
    window.addEventListener('smart_wms_realtime_notification', handleRealtime);

    const timer = window.setInterval(() => {
      if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
        fetchSessions(selectedWarehouse, true);
      }
    }, 4000);

    return () => {
      window.removeEventListener('smart_wms_realtime_notification', handleRealtime);
      window.clearInterval(timer);
    };
  }, [selectedWarehouse]);

  const handleCreateSession = async (payload: CreateAuditPayload) => {
    const saved = await auditService.createAuditSession(payload);
    setSessions((prev) => [saved, ...prev]);
  };

  const handleRecordCount = async (itemId: number, countedQty: number, notes?: string) => {
    if (!countingSession) return;
    const updated = await auditService.recordItemCount(countingSession.id, itemId, countedQty, notes);
    setCountingSession(updated);
    setSessions((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
  };

  const handleApproveAdjustment = async (sessionId: string) => {
    try {
      const res = await auditService.reconcileAudit(sessionId);
      await fetchSessions();

      const updated = await auditService.getAuditById(sessionId);
      if (updated) {
        setSelectedSession(updated);
      } else {
        setSelectedSession((prev) =>
          prev
            ? {
                ...prev,
                status: 'RECONCILED',
                completedDate: new Date().toLocaleDateString('vi-VN'),
                reconciledBy: authService.getCurrentSession()?.fullName || 'Quản lý kho',
              }
            : null
        );
      }

      addToast({
        type: 'success',
        title: 'Phê Duyệt Cân Đối Thành Công',
        message: res.message || 'Đã duyệt kiểm kê và ghi nhận điều chỉnh tồn kho vào thẻ kho.',
        duration: 6000,
      });
    } catch (err: any) {
      const msg = err.response?.data?.message || 'Không thể phê duyệt cân đối đợt kiểm kê.';
      addToast({
        type: 'warning',
        title: 'Không Thể Phê Duyệt',
        message: msg,
        duration: 9000,
      });
      throw err;
    }
  };

  const handleRefreshCurrentSession = async () => {
    if (!selectedSession) return;
    const updated = await auditService.getAuditById(selectedSession.id);
    if (updated) setSelectedSession(updated);
    fetchSessions();
  };

  return (
    <div className="space-y-4 pb-8">
      {/* Header with Enterprise Interactive KPI Cards & Dynamic Unified Warehouse Scope */}
      <AuditHeader
        sessions={sessions}
        onOpenCreateModal={() => setIsCreateModalOpen(true)}
        selectedWarehouse={selectedWarehouse}
        onWarehouseChange={handleWarehouseChange}
        activeStatus={statusFilter}
        onStatusChange={(st) => setStatusFilter(st)}
        onRefresh={() => fetchSessions(selectedWarehouse)}
        loading={loading}
        lastUpdated={lastUpdated}
      />

      {/* Sessions Table with Synchronized Status Filter Tabs & Search */}
      <AuditSessionsList
        sessions={sessions}
        onSelectSession={(session) => setSelectedSession(session)}
        onOpenCountingModal={(session) => setCountingSession(session)}
        statusFilter={statusFilter}
        onStatusFilterChange={(st) => setStatusFilter(st)}
        highlightedAuditCode={highlightedAuditCode}
      />

      {/* Create Modal */}
      {isCreateModalOpen && (
        <CreateAuditSessionModal
          onClose={() => setIsCreateModalOpen(false)}
          onCreateSession={handleCreateSession}
        />
      )}

      {/* Physical Counting Simulation Modal */}
      {countingSession && (
        <AuditCountingModal
          session={countingSession}
          onClose={() => setCountingSession(null)}
          onRecordCount={handleRecordCount}
          onOpenReconcileModal={() => {
            setSelectedSession(countingSession);
            setCountingSession(null);
          }}
        />
      )}

      {/* Discrepancy & Reconciliation Modal */}
      {selectedSession && (
        <AuditDiscrepancyModal
          session={selectedSession}
          onClose={() => {
            setSelectedSession(null);
            if (searchParams.get('auditCode') || searchParams.get('adjCode')) {
              const next = new URLSearchParams(searchParams);
              next.delete('auditCode');
              next.delete('adjCode');
              setSearchParams(next, { replace: true });
            }
          }}
          onApproveAdjustment={handleApproveAdjustment}
          onRefreshSession={handleRefreshCurrentSession}
        />
      )}
    </div>
  );
};
