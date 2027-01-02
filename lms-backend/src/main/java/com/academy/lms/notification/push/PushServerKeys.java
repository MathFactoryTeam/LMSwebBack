package com.academy.lms.notification.push;

import java.security.KeyPair;
import org.springframework.stereotype.Component;

/**
 * 서버 서명 키를 꺼낸다. 없으면 처음 한 번 만들어 DB에 저장한다.
 * 사람이 키를 만들거나 옮길 필요가 없고, 서버를 다시 띄워도 같은 키라 기기 등록이 유지된다.
 */
@Component
public class PushServerKeys {

    private final PushServerKeyRepository repository;
    private volatile VapidKey cached;

    public PushServerKeys(PushServerKeyRepository repository) {
        this.repository = repository;
    }

    public VapidKey get() {
        VapidKey key = cached;
        return key != null ? key : load();
    }

    private synchronized VapidKey load() {
        if (cached == null) {
            PushServerKey row = repository.findById(PushServerKey.ID).orElseGet(this::create);
            cached = VapidKey.decode(row.getPublicKey(), row.getPrivateKey());
        }
        return cached;
    }

    private PushServerKey create() {
        KeyPair pair = WebPushCrypto.generateKeyPair();
        VapidKey key = VapidKey.of(pair);
        return repository.saveAndFlush(new PushServerKey(key.publicKey(), key.encodedPrivateKey()));
    }
}
