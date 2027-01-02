package com.academy.lms.notification;

import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.common.PageResponse;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.notification.NotificationDtos.NotificationView;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher events;
    private final HotCaches caches;
    private final ReadTx readTx;

    public NotificationService(NotificationRepository notificationRepository, ApplicationEventPublisher events,
                               HotCaches caches, ReadTx readTx) {
        this.notificationRepository = notificationRepository;
        this.events = events;
        this.caches = caches;
        this.readTx = readTx;
    }

    /**
     * 업무 데이터(제출, 질문 등)와 같은 트랜잭션에서 호출한다.
     * 그래서 "저장은 됐는데 알림은 없음" 같은 불일치가 생기지 않는다.
     */
    public Notification notify(Long recipientId, NotificationType type, TargetType targetType, Long targetId,
                               String message, EmailPolicy emailPolicy) {
        Notification notification = notificationRepository.save(
                Notification.create(recipientId, type, targetType, targetId, message, emailPolicy));
        if (emailPolicy == EmailPolicy.IMMEDIATE) {
            events.publishEvent(new NotificationCreatedEvent(notification.getId()));
        }
        events.publishEvent(new NotificationSavedEvent(notification.getId(), recipientId, type, targetType, targetId,
                message));
        caches.onNotificationChanged(recipientId);
        return notification;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationView> list(AuthMember me, boolean unreadOnly, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        Page<Notification> result = unreadOnly
                ? notificationRepository.findByRecipientIdAndSeenOrderByCreatedAtDesc(me.id(), false, pageable)
                : notificationRepository.findByRecipientIdOrderByCreatedAtDesc(me.id(), pageable);
        return PageResponse.from(result.map(NotificationView::from));
    }

    /** 종 아이콘 숫자. 새로고침마다 불리므로 캐시하고, 알림이 생기거나 읽으면 커밋 뒤 지운다 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public long unreadCount(AuthMember me) {
        return caches.unreadCount().get(me.id(),
                id -> readTx.run(() -> notificationRepository.countByRecipientIdAndSeen(id, false)));
    }

    public void markRead(Long notificationId, AuthMember me) {
        Notification notification = notificationRepository.findByIdAndRecipientId(notificationId, me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        notification.markRead();
        caches.onNotificationChanged(me.id());
    }

    public int markAllRead(AuthMember me) {
        int updated = notificationRepository.markAllRead(me.id(), true, false);
        caches.onNotificationChanged(me.id());
        return updated;
    }
}
