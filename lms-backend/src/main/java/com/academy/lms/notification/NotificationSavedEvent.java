package com.academy.lms.notification;

/** 사이트 알림이 저장됐다는 이벤트. 커밋 이후 휴대폰 알림을 보낼 때 쓴다 */
public record NotificationSavedEvent(Long notificationId, Long recipientId, NotificationType type,
                                     TargetType targetType, Long targetId, String message) {
}
