package com.academy.lms.notification.push;

import com.academy.lms.global.common.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 알림을 켠 기기 하나 */
@Entity
@Table(name = "push_subscription")
public class PushSubscription extends CreatedAtEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "subscription_id")
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, length = 1000)
    private String endpoint;

    @Column(nullable = false, length = 100)
    private String p256dh;

    @Column(nullable = false, length = 50)
    private String auth;

    protected PushSubscription() {
    }

    public PushSubscription(Long memberId, String endpoint, String p256dh, String auth) {
        this.endpoint = endpoint;
        register(memberId, p256dh, auth);
    }

    /** 같은 기기에서 다른 선생님이 알림을 켜면 그 선생님 기기로 바뀐다 */
    public void register(Long memberId, String p256dh, String auth) {
        this.memberId = memberId;
        this.p256dh = p256dh;
        this.auth = auth;
    }

    public Long getId() {
        return id;
    }

    public Long getMemberId() {
        return memberId;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getP256dh() {
        return p256dh;
    }

    public String getAuth() {
        return auth;
    }
}
