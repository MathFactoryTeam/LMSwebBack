package com.academy.lms.notification.push;

import com.academy.lms.notification.push.PushDtos.PushMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 로컬 개발용: 보내지 않고 로그로 남긴다 */
@Component
@ConditionalOnProperty(name = "app.push.provider", havingValue = "log")
public class LoggingPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public Result send(PushSubscription device, PushMessage message) {
        log.info("[푸시] memberId={} {}", device.getMemberId(), message);
        return Result.SENT;
    }
}
