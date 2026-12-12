import { useEffect, useState } from 'react';
import { AuthSession } from '../types';
import { authService } from '../services/authService';
import { isRouteAllowedForRole } from '../../users/data/rbacModulesData';

const MASK_PRICE_STORAGE_KEY = 'smart_wms_force_mask_price';

/**
 * Kiểm tra xem người dùng hiện tại có quyền xem giá vốn / giá bán hay không.
 * - ROLE_OPERATOR (Nhân viên tác nghiệp kho): Luôn bị che giá vốn (trả về false).
 * - Các vai trò Quản lý / Admin / Kế toán: Được xem giá vốn, trừ khi tự bật chế độ Bảo mật hiển thị.
 */
export const canViewCostPrice = (customSession?: AuthSession | null): boolean => {
  // 1. Kiểm tra cờ cưỡng chế ẩn giá (Chế độ Trình chiếu / Bảo vệ màn hình)
  if (isPriceMaskedGlobally()) {
    return false;
  }

  // 2. Lấy phiên làm việc hiện tại
  const session = customSession !== undefined ? customSession : authService.getCurrentSession();
  if (!session) {
    return false;
  }

  // 3. Nhân viên tác nghiệp kho (ROLE_OPERATOR) không được thấy giá vốn
  if (session.role === 'ROLE_OPERATOR') {
    return false;
  }

  // 4. Quản trị viên luôn giữ quyền xem giá (trừ khi bật Mask Giá toàn cục)
  if (session.role === 'ROLE_ADMIN') {
    return true;
  }

  // 5. Kiểm tra danh sách permissions động từ RBAC Matrix
  if (Array.isArray(session.permissions)) {
    return session.permissions.includes('PRICE_VIEW');
  }

  return false;
};

const OPERATOR_FORBIDDEN_CODES = new Set([
  'USER_VIEW',
  'USER_MANAGE',
  'SECURITY_AUDIT',
  'PO_CREATE',
  'SO_CREATE',
  'STOCK_LEDGER_VIEW',
  'AUDIT_CREATE',
  'AUDIT_APPROVE',
  'REPORT_VIEW',
  'PRICE_VIEW',
]);

const ADMIN_ONLY_CODES = new Set(['USER_MANAGE', 'SECURITY_AUDIT']);

/**
 * Kiểm tra một mã quyền (RBAC Permission Code) theo dữ liệu động từ DB và trần vai trò.
 */
export const hasPermission = (permissionCode: string, customSession?: AuthSession | null): boolean => {
  const session = customSession !== undefined ? customSession : authService.getCurrentSession();
  if (!session) {
    return false;
  }
  if (session.role === 'ROLE_ADMIN') {
    return true;
  }
  if (ADMIN_ONLY_CODES.has(permissionCode)) {
    return false;
  }
  if (session.role === 'ROLE_OPERATOR' && OPERATOR_FORBIDDEN_CODES.has(permissionCode)) {
    return false;
  }
  if (Array.isArray(session.permissions)) {
    return session.permissions.includes(permissionCode);
  }
  return false;
};

export const hasAnyPermission = (permissionCodes: string[], customSession?: AuthSession | null): boolean => {
  return permissionCodes.some((code) => hasPermission(code, customSession));
};

/**
 * Kiểm tra quyền truy cập Route kết hợp Trần Vai Trò (Role Ceiling) và RBAC Permission động.
 */
export const hasRouteAccess = (routePath: string, customSession?: AuthSession | null): boolean => {
  const session = customSession !== undefined ? customSession : authService.getCurrentSession();
  if (!session) {
    return false;
  }
  if (!isRouteAllowedForRole(routePath, session.role)) {
    return false;
  }
  if (session.role === 'ROLE_ADMIN') {
    return true;
  }

  if (!Array.isArray(session.permissions)) {
    return true;
  }

  if (routePath === '/users' || routePath.startsWith('/users/')) {
    return hasPermission('USER_VIEW', session);
  }
  if (routePath === '/inbound' || routePath.startsWith('/inbound/')) {
    return hasPermission('PO_VIEW', session);
  }
  if (routePath === '/outbound' || routePath.startsWith('/outbound/')) {
    return hasPermission('SO_VIEW', session);
  }
  if (routePath === '/inventory' || routePath.startsWith('/inventory/')) {
    return hasAnyPermission(['INVENTORY_VIEW', 'STOCK_LEDGER_VIEW', 'INVENTORY_TRANSFER'], session);
  }
  if (routePath === '/audit' || routePath.startsWith('/audit/')) {
    return hasPermission('AUDIT_VIEW', session);
  }
  if (routePath === '/reports' || routePath.startsWith('/reports/')) {
    return hasPermission('REPORT_VIEW', session);
  }

  return true;
};

/**
 * React hook tự động re-render component khi ADMIN cập nhật Ma trận RBAC hoặc Mask Giá.
 */
export const useRbacPermissions = () => {
  const [, setVersion] = useState(0);

  useEffect(() => {
    const bump = () => setVersion((v) => v + 1);
    const onStorage = (e: StorageEvent) => {
      if (e.key === 'smart_wms_session' || e.key === MASK_PRICE_STORAGE_KEY) {
        bump();
      }
    };
    window.addEventListener('smart_wms_rbac_updated', bump);
    window.addEventListener('smart_wms_price_mask_changed', bump);
    window.addEventListener('storage', onStorage);
    return () => {
      window.removeEventListener('smart_wms_rbac_updated', bump);
      window.removeEventListener('smart_wms_price_mask_changed', bump);
      window.removeEventListener('storage', onStorage);
    };
  }, []);

  const session = authService.getCurrentSession();
  return {
    session,
    permissions: session?.permissions || [],
    hasPermission: (code: string) => hasPermission(code, session),
    hasAnyPermission: (codes: string[]) => hasAnyPermission(codes, session),
    hasRouteAccess: (routePath: string) => hasRouteAccess(routePath, session),
    canViewCostPrice: () => canViewCostPrice(session),
  };
};

/**
 * Kiểm tra trạng thái "Chế độ Bảo mật Giá vốn" đang lưu trong trình duyệt
 */
export const isPriceMaskedGlobally = (): boolean => {
  return localStorage.getItem(MASK_PRICE_STORAGE_KEY) === 'true';
};

/**
 * Bật / tắt chế độ Bảo mật Giá vốn (dành cho Quản lý / Admin khi muốn ẩn giá trên màn hình chung)
 */
export const setGlobalPriceMask = (masked: boolean): void => {
  if (masked) {
    localStorage.setItem(MASK_PRICE_STORAGE_KEY, 'true');
  } else {
    localStorage.removeItem(MASK_PRICE_STORAGE_KEY);
  }
  // Bắn event để các component lắng nghe và re-render tức thì
  window.dispatchEvent(new Event('smart_wms_price_mask_changed'));
};

/**
 * Format hiển thị số tiền hoặc chuỗi che dấu '***' theo quyền hạn
 */
export const formatMaskedPrice = (
  amount: number | undefined | null,
  canView: boolean,
  unit = '₫'
): string => {
  if (!canView) {
    return '***';
  }
  return `${(amount || 0).toLocaleString('vi-VN')} ${unit}`;
};

