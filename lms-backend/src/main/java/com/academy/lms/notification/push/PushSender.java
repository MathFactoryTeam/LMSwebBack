package com.academy.lms.notification.push;

import com.academy.lms.notification.push.PushDtos.PushMessage;

public interface PushSender {

    enum Result {
        SENT,
        /** 기기에서 알림을 껐거나 앱을 지웠다. 등록을 지워야 한다 */
        GONE,
        /** 잠시 뒤 다시 보내면 될 수 있다 */
        RETRY,
        FAILED
    }

    Result send(PushSubscription device, PushMessage message);
}
