package com.academy.lms.notification.mail;

import com.academy.lms.global.config.AppProperties;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.Notification;
import com.academy.lms.notification.NotificationRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

/**
 * 선생님 메일 발송.
 * 1) emailed_at 을 조건부 UPDATE로 먼저 선점한다 (즉시 발송과 묶음 발송이 같은 알림을 두 번 보내지 않게)
 * 2) 트랜잭션 밖에서 메일을 보낸다 (외부 호출 동안 DB 커넥션을 붙잡지 않게)
 * 3) 실패하면 선점을 풀어서 다음 스케줄러 실행 때 다시 보낸다
 */
@Service
public class NotificationMailService {

    private static final Logger log = LoggerFactory.getLogger(NotificationMailService.class);
    /** 즉시 발송 경로가 먼저 처리할 시간을 준다 */
    private static final Duration DIGEST_GRACE = Duration.ofMinutes(1);
    private static final int MAX_LINES = 20;

    private final NotificationRepository notificationRepository;
    private final MemberRepository memberRepository;
    private final MailSender mailSender;
    private final AppProperties.Mail properties;
    private final TransactionTemplate tx;
    private final Clock clock;

    public NotificationMailService(NotificationRepository notificationRepository, MemberRepository memberRepository,
                                   MailSender mailSender, AppProperties.Mail properties,
                                   PlatformTransactionManager transactionManager, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.memberRepository = memberRepository;
        this.mailSender = mailSender;
        this.properties = properties;
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 질문 알림: 커밋 직후 비동기로 한 통 */
    public void sendImmediate(Long notificationId) {
        LocalDateTime claimAt = claimTime();
        Integer claimed = tx.execute(status -> notificationRepository.claimOne(notificationId, claimAt));
        if (claimed == null || claimed == 0) {
            return;
        }
        Notification notification = tx.execute(status -> notificationRepository.findById(notificationId).orElse(null));
        if (notification == null) {
            return;
        }
        Optional<String> email = teacherEmail(notification.getRecipientId());
        if (email.isEmpty()) {
            return;
        }
        try {
            mailSender.send(email.get(), "[여정의 아카이브] " + notification.getMessage(), body(List.of(notification)));
        } catch (RuntimeException e) {
            log.warn("즉시 메일 발송 실패, 묶음 발송에서 다시 시도합니다. notificationId={}", notificationId, e);
            tx.executeWithoutResult(status -> notificationRepository.releaseOne(notificationId));
        }
    }

    /** 제출 알림(과 즉시 발송에 실패한 질문 알림): 선생님별로 한 통씩 묶어서 */
    public void sendDigests() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime cutoff = now.minus(DIGEST_GRACE);
        LocalDateTime claimAt = claimTime();
        List<Long> recipients = tx.execute(status ->
                notificationRepository.findRecipientsWithUnsentMail(EmailPolicy.NONE, cutoff));
        if (recipients == null) {
            return;
        }
        for (Long recipientId : recipients) {
            Integer claimed = tx.execute(status ->
                    notificationRepository.claimForRecipient(recipientId, EmailPolicy.NONE, cutoff, claimAt));
            if (claimed == null || claimed == 0) {
                continue;
            }
            List<Notification> items = tx.execute(status ->
                    notificationRepository.findByRecipientIdAndEmailedAtOrderByCreatedAtAsc(recipientId, claimAt));
            Optional<String> email = teacherEmail(recipientId);
            if (items == null || items.isEmpty() || email.isEmpty()) {
                continue;
            }
            try {
                mailSender.send(email.get(), "[여정의 아카이브] 새 알림 %d건".formatted(items.size()), body(items));
            } catch (RuntimeException e) {
                log.warn("묶음 메일 발송 실패, 다음 실행에서 다시 시도합니다. recipientId={}", recipientId, e);
                tx.executeWithoutResult(status -> notificationRepository.releaseForRecipient(recipientId, claimAt));
            }
        }
    }

    private Optional<String> teacherEmail(Long memberId) {
        Optional<String> email = tx.execute(status -> memberRepository.findById(memberId)
                .map(Member::getEmail)
                .filter(StringUtils::hasText));
        if (email == null || email.isEmpty()) {
            log.warn("메일 주소가 없는 회원이라 메일을 건너뜁니다. memberId={}", memberId);
            return Optional.empty();
        }
        return email;
    }

    private String body(List<Notification> items) {
        StringBuilder sb = new StringBuilder();
        items.stream().limit(MAX_LINES).forEach(n -> sb.append("- ").append(n.getMessage()).append('\n'));
        if (items.size() > MAX_LINES) {
            sb.append("외 ").append(items.size() - MAX_LINES).append("건\n");
        }
        sb.append('\n').append("확인하기: ").append(properties.frontendUrl()).append("/notifications\n");
        return sb.toString();
    }

    /** DB TIMESTAMP 정밀도(마이크로초)에 맞춰 잘라야 같은 값으로 다시 찾을 수 있다 */
    private LocalDateTime claimTime() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }
}
