package com.academy.lms.notification.push;

import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.notification.NotificationSavedEvent;
import com.academy.lms.notification.push.PushDtos.DeviceStatus;
import com.academy.lms.notification.push.PushDtos.PushMessage;
import com.academy.lms.notification.push.PushDtos.PushSettings;
import com.academy.lms.notification.push.PushDtos.PushSettingsRequest;
import com.academy.lms.notification.push.PushDtos.SubscribeRequest;
import com.academy.lms.notification.push.PushSender.Result;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 선생님 휴대폰 알림: 기기 등록, 설정, 발송 */
@Service
public class PushService {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private static final int MAX_DEVICES = 10;
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_WAIT_MILLIS = 3000;
    private static final String TITLE = "여정의 아카이브";

    private final PushSubscriptionRepository subscriptionRepository;
    private final PushPreferenceRepository preferenceRepository;
    private final PushServerKeys keys;
    private final PushSender sender;

    public PushService(PushSubscriptionRepository subscriptionRepository, PushPreferenceRepository preferenceRepository,
                       PushServerKeys keys, PushSender sender) {
        this.subscriptionRepository = subscriptionRepository;
        this.preferenceRepository = preferenceRepository;
        this.keys = keys;
        this.sender = sender;
    }

    public PushSettings settings(AuthMember me) {
        return toSettings(preference(me.id()));
    }

    @Transactional
    public PushSettings saveSettings(PushSettingsRequest request, AuthMember me) {
        PushPreference preference = preference(me.id());
        preference.update(request.questionOn(), request.submissionOn(), request.signupOn(), request.showDetail());
        return toSettings(preferenceRepository.save(preference));
    }

    /** 이 기기에서 알림 켜기. 여러 번 불러도 한 번만 등록된다 */
    @Transactional
    public void subscribe(SubscribeRequest request, AuthMember me) {
        validate(request);
        PushSubscription device = subscriptionRepository.findByEndpoint(request.endpoint())
                .orElseGet(() -> new PushSubscription(me.id(), request.endpoint(), request.p256dh(), request.auth()));
        device.register(me.id(), request.p256dh(), request.auth());
        try {
            subscriptionRepository.saveAndFlush(device);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.CONCURRENT_UPDATE);
        }
        List<PushSubscription> devices = subscriptionRepository.findByMemberIdOrderByIdAsc(me.id());
        if (devices.size() > MAX_DEVICES) {
            subscriptionRepository.deleteAll(devices.subList(0, devices.size() - MAX_DEVICES));
        }
    }

    public void unsubscribe(String endpoint, AuthMember me) {
        subscriptionRepository.deleteDevice(endpoint, me.id());
    }

    public DeviceStatus status(String endpoint, AuthMember me) {
        return new DeviceStatus(subscriptionRepository.findByEndpointAndMemberId(endpoint, me.id()).isPresent());
    }

    /** 이 기기로 시험 알림을 보낸다. 실패하면 화면에서 바로 알 수 있게 오류로 돌려준다 */
    public void sendTest(String endpoint, AuthMember me) {
        PushSubscription device = subscriptionRepository.findByEndpointAndMemberId(endpoint, me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        Result result = sender.send(device,
                new PushMessage(TITLE, "알림이 잘 도착했어요. 새 소식이 있으면 이렇게 알려 드릴게요.", "/notifications", "test"));
        if (result == Result.GONE) {
            subscriptionRepository.deleteDevice(endpoint, me.id());
        }
        if (result != Result.SENT) {
            throw new BusinessException(ErrorCode.PUSH_FAILED);
        }
    }

    /** 트랜잭션 없이 돈다: 외부 서버를 기다리는 동안 DB 커넥션을 붙잡지 않는다 */
    public void deliver(NotificationSavedEvent event) {
        List<PushSubscription> devices = subscriptionRepository.findByMemberIdOrderByIdAsc(event.recipientId());
        if (devices.isEmpty()) {
            return;
        }
        PushPreference preference = preference(event.recipientId());
        if (!preference.wants(event.type())) {
            return;
        }
        PushMessage message = new PushMessage(TITLE, body(event, preference.isShowDetail()), url(event),
                event.targetType() + "-" + event.targetId());
        for (PushSubscription device : devices) {
            Result result = sendWithRetry(device, message);
            if (result == Result.GONE) {
                subscriptionRepository.deleteDevice(device.getEndpoint(), device.getMemberId());
            } else if (result != Result.SENT) {
                log.warn("휴대폰 알림을 보내지 못했습니다. notificationId={} subscriptionId={}",
                        event.notificationId(), device.getId());
            }
        }
    }

    private Result sendWithRetry(PushSubscription device, PushMessage message) {
        Result result = sender.send(device, message);
        for (int attempt = 1; result == Result.RETRY && attempt < MAX_ATTEMPTS; attempt++) {
            try {
                Thread.sleep(RETRY_WAIT_MILLIS * attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Result.FAILED;
            }
            result = sender.send(device, message);
        }
        return result;
    }

    private static String body(NotificationSavedEvent event, boolean showDetail) {
        if (showDetail) {
            return event.message();
        }
        return switch (event.type()) {
            case QUESTION_CREATED -> "새 질문이 올라왔어요.";
            case SUBMISSION_RECEIVED -> "숙제가 제출됐어요.";
            case SIGNUP_REQUESTED -> "새 가입 요청이 있어요.";
            default -> "새 알림이 있어요.";
        };
    }

    /** n: 알림을 눌러 들어오면 사이트 알림도 읽은 것으로 바꾸기 위한 번호 */
    private static String url(NotificationSavedEvent event) {
        String path = switch (event.targetType()) {
            case QUESTION -> "/questions/" + event.targetId();
            case SUBMISSION -> "/submissions/" + event.targetId();
            case SIGNUP_REQUEST -> "/signup-requests";
        };
        return path + "?n=" + event.notificationId();
    }

    private static void validate(SubscribeRequest request) {
        try {
            WebPushCrypto.decodePoint(Base64.getUrlDecoder().decode(request.p256dh()));
            if (Base64.getUrlDecoder().decode(request.auth()).length == 16 && PushEndpoints.isAllowed(request.endpoint())) {
                return;
            }
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // 아래에서 같은 오류로 돌려준다
        }
        throw new BusinessException(ErrorCode.INVALID_INPUT, "이 브라우저에서는 알림을 켤 수 없어요.");
    }

    private PushPreference preference(Long memberId) {
        return preferenceRepository.findById(memberId).orElseGet(() -> new PushPreference(memberId));
    }

    private PushSettings toSettings(PushPreference p) {
        return new PushSettings(keys.get().publicKey(), p.isQuestionOn(), p.isSubmissionOn(), p.isSignupOn(),
                p.isShowDetail());
    }
}
