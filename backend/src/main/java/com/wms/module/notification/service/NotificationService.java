package com.wms.module.notification.service;

import com.wms.module.notification.dto.NotificationMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.wms.module.identity.service.WarehouseAccessService warehouseAccessService;

    // Bộ nhớ đệm lưu trữ 50 thông báo gần nhất
    private final List<NotificationMessage> recentNotifications = new CopyOnWriteArrayList<>();

    // Theo dõi trạng thái đã đọc theo từng tài khoản đăng nhập (tránh user này đánh dấu đọc làm mất thông báo của user khác)
    private final Map<String, Set<String>> readIdsByUsername = new ConcurrentHashMap<>();

    private static final int MAX_SSE_PER_USER = 6;

    private record SseSubscriber(
            String username,
            long createdAtMs,
            SseEmitter emitter,
            boolean isAdmin,
            boolean isOperatorOnly,
            Set<Long> allowedWarehouseIds) {}

    // Danh sách các kết nối Server-Sent Events (SSE) mở kèm phạm vi kho/vai trò tại thời điểm kết nối
    private final Set<SseSubscriber> sseSubscribers = ConcurrentHashMap.newKeySet();

    public void broadcast(NotificationMessage notification) {
        if (notification.getId() == null) {
            notification.setId(UUID.randomUUID().toString());
        }
        if (notification.getTimestamp() == null) {
            notification.setTimestamp(Instant.now());
        }

        // Lưu vào đầu danh sách, giữ tối đa 50 phần tử
        recentNotifications.add(0, notification);
        while (recentNotifications.size() > 50) {
            recentNotifications.remove(recentNotifications.size() - 1);
        }

        log.info("Phat thong bao Real-time: [{}] {} - {}", notification.getType(), notification.getTitle(), notification.getMessage());

        // Gửi qua SSE cho từng client phù hợp phạm vi kho & vai trò
        List<SseSubscriber> deadSubscribers = new ArrayList<>();
        for (SseSubscriber sub : sseSubscribers) {
            if (!canSubscriberSee(sub.isAdmin(), sub.isOperatorOnly(), sub.allowedWarehouseIds(), notification)) {
                continue;
            }
            try {
                sub.emitter().send(SseEmitter.event()
                        .name("notification")
                        .data(notification));
            } catch (IOException | RuntimeException e) {
                deadSubscribers.add(sub);
            }
        }
        sseSubscribers.removeAll(deadSubscribers);
    }

    public List<NotificationMessage> getRecentNotifications() {
        String userKey = currentUserKey();
        Set<String> readSet = readIdsByUsername.getOrDefault(userKey, Set.of());
        boolean isAdmin = warehouseAccessService == null || warehouseAccessService.isAdmin();
        boolean isOperatorOnly = warehouseAccessService != null && warehouseAccessService.isOperatorOnly();
        Set<Long> allowedWh = (!isAdmin && warehouseAccessService != null)
                ? warehouseAccessService.getAllowedWarehouseIds().orElse(null)
                : null;

        return recentNotifications.stream()
                .filter(n -> canSubscriberSee(isAdmin, isOperatorOnly, allowedWh, n))
                .map(n -> copyWithReadState(n, readSet.contains(n.getId()) || n.isRead()))
                .toList();
    }

    public void markAsRead(String id) {
        if (id == null) return;
        readIdsByUsername.computeIfAbsent(currentUserKey(), k -> ConcurrentHashMap.newKeySet()).add(id);
    }

    public void markAllAsRead() {
        Set<String> set = readIdsByUsername.computeIfAbsent(currentUserKey(), k -> ConcurrentHashMap.newKeySet());
        for (NotificationMessage n : getRecentNotifications()) {
            if (n.getId() != null) {
                set.add(n.getId());
            }
        }
    }

    public long getUnreadCount() {
        return getRecentNotifications().stream().filter(n -> !n.isRead()).count();
    }

    public SseEmitter subscribeSse() {
        SseEmitter emitter = new SseEmitter(180_000L); // 3 phút timeout
        String userKey = currentUserKey();
        boolean isAdmin = warehouseAccessService == null || warehouseAccessService.isAdmin();
        boolean isOperatorOnly = warehouseAccessService != null && warehouseAccessService.isOperatorOnly();
        Set<Long> allowedWh = (!isAdmin && warehouseAccessService != null)
                ? warehouseAccessService.getAllowedWarehouseIds().orElse(null)
                : null;

        try {
            // Gửi sự kiện khởi tạo trước khi đưa vào tập subscriber dùng chung để tránh race condition khi burst kết nối
            emitter.send(SseEmitter.event().name("INIT").data("Connected to Smart WMS Real-Time Notification Stream"));
        } catch (IOException | RuntimeException e) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
            return emitter;
        }

        // Giới hạn tối đa số luồng SSE đồng thời trên mỗi tài khoản (khớp giới hạn 6 luồng/origin của trình duyệt)
        List<SseSubscriber> existingForUser = sseSubscribers.stream()
                .filter(s -> Objects.equals(s.username(), userKey))
                .sorted(Comparator.comparingLong(SseSubscriber::createdAtMs))
                .toList();
        if (existingForUser.size() >= MAX_SSE_PER_USER) {
            int toEvict = existingForUser.size() - MAX_SSE_PER_USER + 1;
            for (int i = 0; i < toEvict; i++) {
                SseSubscriber oldest = existingForUser.get(i);
                if (sseSubscribers.remove(oldest)) {
                    try {
                        oldest.emitter().complete();
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        SseSubscriber subscriber = new SseSubscriber(
                userKey, System.currentTimeMillis(), emitter, isAdmin, isOperatorOnly, allowedWh);
        sseSubscribers.add(subscriber);

        emitter.onCompletion(() -> sseSubscribers.remove(subscriber));
        emitter.onTimeout(() -> {
            sseSubscribers.remove(subscriber);
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        });
        emitter.onError(e -> {
            sseSubscribers.remove(subscriber);
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        });

        return emitter;
    }

    private boolean canSubscriberSee(boolean isAdmin, boolean isOperatorOnly, Set<Long> allowedWh, NotificationMessage n) {
        if (isOperatorOnly && (Boolean.TRUE.equals(n.getBlindProtected())
                || "AUDIT_DISCREPANCY".equalsIgnoreCase(n.getType())
                || "OUTBOUND_ALLOCATION_REQUESTED".equalsIgnoreCase(n.getType()))) {
            return false;
        }
        if (!isAdmin && n.getWarehouseId() != null && allowedWh != null && !allowedWh.contains(n.getWarehouseId())) {
            return false;
        }
        return true;
    }

    private String currentUserKey() {
        return com.wms.module.identity.util.SecurityUtils.getCurrentUsername().orElse("anonymous");
    }

    private NotificationMessage copyWithReadState(NotificationMessage n, boolean read) {
        return NotificationMessage.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .severity(n.getSeverity())
                .referenceCode(n.getReferenceCode())
                .link(n.getLink())
                .warehouseId(n.getWarehouseId())
                .blindProtected(n.getBlindProtected())
                .timestamp(n.getTimestamp())
                .isRead(read)
                .build();
    }
}
