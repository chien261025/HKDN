import { authService } from '../../auth/services/authService';
import { NotificationMessage } from '../types';

/**
 * Chuẩn hóa đường dẫn điều hướng khi người dùng bấm vào Thông báo (trên Chuông hoặc Toast).
 * - Nếu là Thủ kho (ROLE_OPERATOR): tự động mở đúng Tab PDA (/operator?tab=...) kèm mã chứng từ.
 * - Nếu là Quản lý / Admin: mở thẳng màn hình nghiệp vụ kèm query param để mở modal / cuộn tới đúng phiếu.
 */
export function resolveNotificationTarget(
  notification: Pick<NotificationMessage, 'type' | 'link' | 'referenceCode'>
): string {
  const rawLink = notification.link || '';
  const refCode = notification.referenceCode || '';
  const type = notification.type || '';
  const session = authService.getCurrentSession();
  const isOperator = session?.role === 'ROLE_OPERATOR';

  const extractQueryValue = (key: string): string | null => {
    const qIdx = rawLink.indexOf('?');
    if (qIdx === -1) return null;
    const params = new URLSearchParams(rawLink.slice(qIdx + 1));
    return params.get(key);
  };

  const isAudit =
    type.includes('AUDIT') ||
    rawLink.includes('/audit') ||
    refCode.startsWith('AUD-') ||
    refCode.startsWith('ADJ-');

  const isOutbound =
    type.includes('OUTBOUND') ||
    rawLink.includes('/outbound') ||
    refCode.startsWith('SO-') ||
    refCode.startsWith('RTV-');

  const isInbound =
    type.includes('INBOUND') ||
    rawLink.includes('/inbound') ||
    refCode.startsWith('PO-');

  const isTransfer =
    type.includes('TRANSFER') ||
    rawLink.includes('/transfers');

  if (isOperator) {
    if (isAudit) {
      const linkAudit = extractQueryValue('auditCode');
      const code = linkAudit || (refCode.startsWith('ADJ-AUD-') ? refCode.slice(4) : refCode);
      return code ? `/operator?tab=AUDIT&auditCode=${encodeURIComponent(code)}` : '/operator?tab=AUDIT';
    }
    if (isOutbound) {
      const code = extractQueryValue('soCode') || refCode;
      return code ? `/operator?tab=PICKING&soCode=${encodeURIComponent(code)}` : '/operator?tab=PICKING';
    }
    if (isInbound) {
      const code = extractQueryValue('poCode') || refCode;
      return code ? `/operator?tab=STAGING&poCode=${encodeURIComponent(code)}` : '/operator?tab=STAGING';
    }
    if (isTransfer) {
      return '/operator?tab=TRANSFER';
    }
    return '/operator';
  }

  // Admin / Warehouse Manager
  if (isAudit) {
    if (rawLink.includes('auditCode=')) {
      return rawLink;
    }
    const code = refCode.startsWith('ADJ-AUD-') ? refCode.slice(4) : refCode;
    return code ? `/audit?auditCode=${encodeURIComponent(code)}` : '/audit';
  }

  if (isOutbound) {
    if (rawLink.includes('soCode=')) {
      return rawLink;
    }
    const code = extractQueryValue('soCode') || refCode;
    return code ? `/outbound?soCode=${encodeURIComponent(code)}` : (rawLink || '/outbound');
  }

  if (isInbound) {
    if (rawLink.includes('poCode=')) {
      return rawLink;
    }
    const code = extractQueryValue('poCode') || refCode;
    return code ? `/inbound?poCode=${encodeURIComponent(code)}` : (rawLink || '/inbound');
  }

  return rawLink;
}

