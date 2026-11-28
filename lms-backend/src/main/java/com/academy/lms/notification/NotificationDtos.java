package com.academy.lms.notification;

import java.time.LocalDateTime;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationView(
            Long id,
            NotificationType type,
            TargetType targetType,
            Long targetId,
            String message,
            boolean read,
            LocalDateTime createdAt) {

        public static NotificationView from(Notification notification) {
            return new NotificationView(notification.getId(), notification.getType(), notification.getTargetType(),
                    notification.getTargetId(), notification.getMessage(), notification.isRead(),
                    notification.getCreatedAt());
        }
    }

    public record UnreadCount(long count) {
    }

    public record ReadAllResult(int updated) {
    }
}
