package com.academy.lms.notification;

import com.academy.lms.global.common.PageResponse;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.notification.NotificationDtos.NotificationView;
import com.academy.lms.notification.NotificationDtos.ReadAllResult;
import com.academy.lms.notification.NotificationDtos.UnreadCount;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 종 아이콘의 숫자는 unread-count 를 30초 간격으로 조회해 갱신한다 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public PageResponse<NotificationView> list(@AuthenticationPrincipal AuthMember me,
                                               @RequestParam(defaultValue = "false") boolean unreadOnly,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return notificationService.list(me, unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal AuthMember me) {
        return new UnreadCount(notificationService.unreadCount(me));
    }

    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<Void> markRead(@AuthenticationPrincipal AuthMember me, @PathVariable Long notificationId) {
        notificationService.markRead(notificationId, me);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/read-all")
    public ReadAllResult markAllRead(@AuthenticationPrincipal AuthMember me) {
        return new ReadAllResult(notificationService.markAllRead(me));
    }
}
