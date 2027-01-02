package com.academy.lms.notification.push;

import com.academy.lms.global.common.CreatedAtEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.springframework.data.domain.Persistable;

/** 웹 푸시 서명 키 (VAPID). 한 행만 있다. private_key 는 API 로 내보내지 않는다 */
@Entity
@Table(name = "push_server_key")
public class PushServerKey extends CreatedAtEntity implements Persistable<Integer> {

    static final int ID = 1;

    @Id
    @Column(name = "key_id")
    private Integer id;

    @Column(name = "public_key", nullable = false, length = 200)
    private String publicKey;

    @Column(name = "private_key", nullable = false, length = 500)
    private String privateKey;

    protected PushServerKey() {
    }

    PushServerKey(String publicKey, String privateKey) {
        this.id = ID;
        this.publicKey = publicKey;
        this.privateKey = privateKey;
    }

    @Override
    public Integer getId() {
        return id;
    }

    /** ID 를 직접 정하므로, 저장된 적이 있는지는 생성 시각으로 구분한다 */
    @Override
    public boolean isNew() {
        return getCreatedAt() == null;
    }

    String getPublicKey() {
        return publicKey;
    }

    String getPrivateKey() {
        return privateKey;
    }
}
