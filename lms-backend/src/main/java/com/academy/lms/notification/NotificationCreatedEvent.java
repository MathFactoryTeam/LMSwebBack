package com.academy.lms.notification;

/** 즉시 메일 대상 알림이 만들어졌다는 이벤트. 커밋 이후에만 처리된다 */
public record NotificationCreatedEvent(Long notificationId) {
}
