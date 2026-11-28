package com.academy.lms.notification.mail;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 10분마다 선생님별 묶음 메일을 보낸다. 서버가 한 대라 별도 분산 잠금은 두지 않는다 */
@Component
public class NotificationDigestJob {

    private final NotificationMailService mailService;

    public NotificationDigestJob(NotificationMailService mailService) {
        this.mailService = mailService;
    }

    @Scheduled(cron = "${app.mail.digest-cron:0 */10 * * * *}", zone = "Asia/Seoul")
    public void run() {
        mailService.sendDigests();
    }
}
