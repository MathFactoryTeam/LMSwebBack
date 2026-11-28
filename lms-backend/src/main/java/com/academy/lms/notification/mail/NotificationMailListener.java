package com.academy.lms.notification.mail;

import com.academy.lms.notification.NotificationCreatedEvent;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 질문 저장이 커밋된 뒤에만 메일을 보낸다. 저장이 실패하면 메일도 나가지 않는다 */
@Component
public class NotificationMailListener {

    private final NotificationMailService mailService;

    public NotificationMailListener(NotificationMailService mailService) {
        this.mailService = mailService;
    }

    @Async("mailExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCreated(NotificationCreatedEvent event) {
        mailService.sendImmediate(event.notificationId());
    }
}
