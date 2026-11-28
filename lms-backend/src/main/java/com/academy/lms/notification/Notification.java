package com.academy.lms.notification;

import com.academy.lms.global.common.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.type.NumericBooleanConverter;

@Entity
@Table(name = "notification")
public class Notification extends CreatedAtEntity {

    private static final int MAX_MESSAGE_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_id")
    private Long id;

    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, length = 30)
    private NotificationType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", length = 20)
    private TargetType targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(nullable = false, length = MAX_MESSAGE_LENGTH)
    private String message;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "is_read", nullable = false)
    private boolean seen;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_policy", nullable = false, length = 20)
    private EmailPolicy emailPolicy;

    /** 메일 발송을 선점한 시각. 값이 있으면 다른 발송 경로가 다시 보내지 않는다 */
    @Column(name = "emailed_at")
    private LocalDateTime emailedAt;

    protected Notification() {
    }

    private Notification(Long recipientId, NotificationType type, TargetType targetType, Long targetId,
                         String message, EmailPolicy emailPolicy) {
        this.recipientId = recipientId;
        this.type = type;
        this.targetType = targetType;
        this.targetId = targetId;
        this.message = message.length() > MAX_MESSAGE_LENGTH ? message.substring(0, MAX_MESSAGE_LENGTH) : message;
        this.emailPolicy = emailPolicy;
    }

    public static Notification create(Long recipientId, NotificationType type, TargetType targetType,
                                      Long targetId, String message, EmailPolicy emailPolicy) {
        return new Notification(recipientId, type, targetType, targetId, message, emailPolicy);
    }

    public void markRead() {
        this.seen = true;
    }

    public Long getId() {
        return id;
    }

    public Long getRecipientId() {
        return recipientId;
    }

    public NotificationType getType() {
        return type;
    }

    public TargetType getTargetType() {
        return targetType;
    }

    public Long getTargetId() {
        return targetId;
    }

    public String getMessage() {
        return message;
    }

    public boolean isRead() {
        return seen;
    }

    public EmailPolicy getEmailPolicy() {
        return emailPolicy;
    }

    public LocalDateTime getEmailedAt() {
        return emailedAt;
    }
}
