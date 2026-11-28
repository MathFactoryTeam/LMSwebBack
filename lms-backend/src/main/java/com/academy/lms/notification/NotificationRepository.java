package com.academy.lms.notification;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 알림함 조회는 ix_notification_inbox(recipient_id, is_read, created_at),
 * 메일 스케줄러는 ix_notification_mail(email_policy, emailed_at) 인덱스를 탄다.
 * 불리언은 NUMBER(1)로 변환해 저장하므로 리터럴 대신 파라미터로 비교한다.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientIdOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndSeenOrderByCreatedAtDesc(Long recipientId, boolean seen,
                                                                    Pageable pageable);

    long countByRecipientIdAndSeen(Long recipientId, boolean seen);

    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    @Modifying
    @Query("update Notification n set n.seen = :seen where n.recipientId = :recipientId and n.seen = :unseen")
    int markAllRead(@Param("recipientId") Long recipientId, @Param("seen") boolean seen,
                    @Param("unseen") boolean unseen);

    // ---- 메일 발송 선점: emailed_at 이 비어 있을 때만 채워서, 같은 알림이 두 번 나가지 않게 한다 ----

    @Modifying
    @Query("update Notification n set n.emailedAt = :claimAt where n.id = :id and n.emailedAt is null")
    int claimOne(@Param("id") Long id, @Param("claimAt") LocalDateTime claimAt);

    @Modifying
    @Query("update Notification n set n.emailedAt = null where n.id = :id")
    int releaseOne(@Param("id") Long id);

    @Query("""
            select distinct n.recipientId from Notification n
            where n.emailPolicy <> :none and n.emailedAt is null and n.createdAt <= :cutoff
            """)
    List<Long> findRecipientsWithUnsentMail(@Param("none") EmailPolicy none, @Param("cutoff") LocalDateTime cutoff);

    @Modifying
    @Query("""
            update Notification n set n.emailedAt = :claimAt
            where n.recipientId = :recipientId and n.emailPolicy <> :none
              and n.emailedAt is null and n.createdAt <= :cutoff
            """)
    int claimForRecipient(@Param("recipientId") Long recipientId, @Param("none") EmailPolicy none,
                          @Param("cutoff") LocalDateTime cutoff, @Param("claimAt") LocalDateTime claimAt);

    List<Notification> findByRecipientIdAndEmailedAtOrderByCreatedAtAsc(Long recipientId, LocalDateTime emailedAt);

    @Modifying
    @Query("update Notification n set n.emailedAt = null where n.recipientId = :recipientId and n.emailedAt = :claimAt")
    int releaseForRecipient(@Param("recipientId") Long recipientId, @Param("claimAt") LocalDateTime claimAt);
}
