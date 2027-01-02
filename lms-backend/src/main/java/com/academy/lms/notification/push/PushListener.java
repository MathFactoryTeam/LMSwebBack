package com.academy.lms.notification.push;

import com.academy.lms.notification.NotificationSavedEvent;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** 저장이 커밋된 뒤, 학생 요청과 별개의 스레드에서 보낸다. 알림이 실패해도 질문과 제출은 그대로 저장된다 */
@Component
public class PushListener {

    private final PushService pushService;

    public PushListener(PushService pushService) {
        this.pushService = pushService;
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSaved(NotificationSavedEvent event) {
        pushService.deliver(event);
    }
}
