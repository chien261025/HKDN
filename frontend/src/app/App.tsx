import React, { useState, useEffect } from 'react';
import { BrowserRouter, useLocation, Navigate } from 'react-router-dom';
import { LoginPage } from '../features/auth/pages/LoginPage';
import { ProtectedRoute } from '../features/auth/components/ProtectedRoute';
import { PublicOnlyRoute } from '../features/auth/components/PublicOnlyRoute';
import { authService } from '../features/auth/services/authService';
import { OperatorPortalPage } from '../features/operator/pages/OperatorPortalPage';
import { CameraBarcodeScanner } from '../components/scanner/CameraBarcodeScanner';
import { UserProfileModal } from '../features/users/components/UserProfileModal';
import { AppSidebar } from './components/AppSidebar';
import { AppHeader } from './components/AppHeader';
import { AppRoutes } from './components/AppRoutes';
import { NotificationProvider } from '../features/notifications/context/NotificationContext';
import { ToastNotificationContainer } from '../features/notifications/components/ToastNotificationContainer';
import { IdleTimeoutGuard } from '../features/auth/components/IdleTimeoutGuard';
import { FloatingGeminiWidget } from '../features/smartquery/components/FloatingGeminiWidget';
import { STORAGE_KEYS } from '../constants';

const AppContent: React.FC = () => {
  const [showScanner, setShowScanner] = useState(false);
  const [isProfileModalOpen, setIsProfileModalOpen] = useState(false);
  const location = useLocation();

  // Trạng thái thu gọn/mở rộng thanh menu bên trái (lưu vào localStorage)
  const [isSidebarCollapsed, setIsSidebarCollapsed] = useState<boolean>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.SIDEBAR_COLLAPSED);
    return saved === 'true';
  });

  const [isMobileSidebarOpen, setIsMobileSidebarOpen] = useState(false);

  // Close mobile drawer on route navigation and check session active status in real-time
  useEffect(() => {
    setIsMobileSidebarOpen(false);

    let isVerifying = false;
    const verifySession = () => {
      const token = localStorage.getItem(STORAGE_KEYS.TOKEN);
      if (token && location.pathname !== '/login' && !isVerifying) {
        isVerifying = true;
        Promise.all([
          authService.checkSessionStatus(),
          authService.refreshMyPermissions(),
        ])
          .then(([status]) => {
            if (!status.active) {
              localStorage.removeItem(STORAGE_KEYS.TOKEN);
              localStorage.removeItem(STORAGE_KEYS.SESSION);
              window.location.href = '/login?expired=true';
            }
          })
          .catch(() => {})
          .finally(() => {
            isVerifying = false;
          });
      }
    };

    const syncPermissionsOnly = () => {
      const token = localStorage.getItem(STORAGE_KEYS.TOKEN);
      if (token && location.pathname !== '/login') {
        authService.refreshMyPermissions().catch(() => {});
      }
    };

    // Đồng bộ ngay quyền RBAC mới nhất khi vào trang hoặc chuyển route
    syncPermissionsOnly();

    // Kiểm tra ngay lập tức khi người dùng click/focus vào tab
    window.addEventListener('focus', verifySession);
    window.addEventListener('smart_wms_force_perm_sync', syncPermissionsOnly);

    // Đồng bộ đa tab: tự động văng ngay nếu tab khác hủy token
    const handleStorageChange = (e: StorageEvent) => {
      if (e.key === STORAGE_KEYS.TOKEN && !e.newValue) {
        window.location.href = '/login?expired=true';
      }
    };
    window.addEventListener('storage', handleStorageChange);

    // Nhịp tim Heartbeat kiểm tra phiên & quyền thời gian thực định kỳ (mỗi 15s)
    const interval = setInterval(verifySession, 15000);

    return () => {
      window.removeEventListener('focus', verifySession);
      window.removeEventListener('smart_wms_force_perm_sync', syncPermissionsOnly);
      window.removeEventListener('storage', handleStorageChange);
      clearInterval(interval);
    };
  }, [location.pathname]);

  const toggleSidebar = () => {
    setIsSidebarCollapsed((prev) => {
      const next = !prev;
      localStorage.setItem(STORAGE_KEYS.SIDEBAR_COLLAPSED, String(next));
      return next;
    });
  };

  // 1. Màn hình công khai (/login): Bọc PublicOnlyRoute
  if (location.pathname === '/register') {
    return <Navigate to="/login" replace />;
  }
  if (location.pathname === '/login') {
    return (
      <PublicOnlyRoute>
        <LoginPage />
      </PublicOnlyRoute>
    );
  }

  // 2. Kiểm tra Auth Guard cho TẤT CẢ các route nội bộ
  const session = authService.getCurrentSession();
  const token = localStorage.getItem(STORAGE_KEYS.TOKEN);
  const isExpired = session?.expiresAt ? new Date(session.expiresAt).getTime() <= Date.now() : true;

  if (!session || !token || isExpired) {
    if (token || session) {
      localStorage.removeItem(STORAGE_KEYS.TOKEN);
      localStorage.removeItem(STORAGE_KEYS.SESSION);
    }
    return <Navigate to="/login" replace state={{ from: location, expired: isExpired && !!session }} />;
  }

  // 3. Nếu là Thủ kho PDA và đang ở /operator: hiển thị trực tiếp giao diện Mobile PDA
  if (location.pathname === '/operator') {
    return (
      <ProtectedRoute allowedRoles={['ROLE_OPERATOR', 'ROLE_ADMIN', 'ROLE_WAREHOUSE_MANAGER']}>
        <OperatorPortalPage />
      </ProtectedRoute>
    );
  }

  // 4. Nếu người dùng là ROLE_OPERATOR nhưng truy cập các trang Dashboard Web: tự động chuyển về /operator
  if (session.role === 'ROLE_OPERATOR') {
    return <Navigate to="/operator" replace />;
  }

  const handleLogout = () => {
    authService.logout();
  };

  return (
    <div className="flex h-screen print:h-auto print:overflow-visible bg-slate-50 text-slate-900 font-sans overflow-hidden relative">
      {/* Sidebar Navigation */}
      <AppSidebar
        isSidebarCollapsed={isSidebarCollapsed}
        onToggleSidebar={toggleSidebar}
        isMobileOpen={isMobileSidebarOpen}
        onCloseMobile={() => setIsMobileSidebarOpen(false)}
        onOpenScanner={() => setShowScanner(true)}
        session={session}
      />

      {/* Main Content Arena */}
      <div className="flex-1 flex flex-col overflow-hidden print:overflow-visible print:h-auto relative z-10 bg-[#F6F8FC] min-w-0">
        {/* Top Header Bar */}
        <AppHeader
          isSidebarCollapsed={isSidebarCollapsed}
          onToggleSidebar={toggleSidebar}
          onToggleMobileSidebar={() => setIsMobileSidebarOpen((prev) => !prev)}
          session={session}
          onOpenProfile={() => setIsProfileModalOpen(true)}
          onLogout={handleLogout}
        />

        {/* Dynamic Route View */}
        <main className="flex-1 overflow-y-auto print:overflow-visible print:h-auto print:p-0 p-4 sm:p-6 lg:p-8 bg-[#F6F8FC] relative">
          <AppRoutes onOpenScanner={() => setShowScanner(true)} />
        </main>
      </div>

      {/* Profile & Change Password Modal */}
      <UserProfileModal
        isOpen={isProfileModalOpen}
        onClose={() => setIsProfileModalOpen(false)}
        session={session}
      />

      {/* Barcode Scanner Modal */}
      {showScanner && (
        <CameraBarcodeScanner
          onScanSuccess={(code) => {
            alert(`Đã nhận diện mã vạch Barcode: ${code}`);
            setShowScanner(false);
          }}
          onClose={() => setShowScanner(false)}
        />
      )}

      {/* Global Context-Aware Gemini AI Assistant (Admin & Manager only) */}
      <FloatingGeminiWidget session={session} />
    </div>
  );
};

export const App: React.FC = () => {
  return (
    <BrowserRouter>
      <NotificationProvider>
        <AppContent />
        <IdleTimeoutGuard />
        <ToastNotificationContainer />
      </NotificationProvider>
    </BrowserRouter>
  );
};

export default App;
