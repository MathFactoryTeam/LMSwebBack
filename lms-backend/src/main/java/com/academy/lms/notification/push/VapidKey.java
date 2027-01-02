package com.academy.lms.notification.push;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;

/** 푸시 서버에 "이 LMS가 보낸 알림"임을 증명하는 서명 (RFC 8292) */
public record VapidKey(String publicKey, PrivateKey privateKey) {

    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();

    static VapidKey of(KeyPair pair) {
        return new VapidKey(URL.encodeToString(WebPushCrypto.encodePoint((ECPublicKey) pair.getPublic())),
                pair.getPrivate());
    }

    static VapidKey decode(String publicKey, String encodedPrivateKey) {
        try {
            PrivateKey key = KeyFactory.getInstance("EC")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encodedPrivateKey)));
            return new VapidKey(publicKey, key);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("푸시 서명 키를 읽을 수 없습니다.", e);
        }
    }

    String encodedPrivateKey() {
        return Base64.getEncoder().encodeToString(privateKey.getEncoded());
    }

    /** audience: 푸시 서버 주소 (https://web.push.apple.com), subject: 문제가 있을 때 연락할 사이트 주소 */
    String authorization(String audience, String subject, Instant expiresAt) {
        String header = encode("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
        String claims = encode("{\"aud\":\"%s\",\"exp\":%d,\"sub\":\"%s\"}"
                .formatted(audience, expiresAt.getEpochSecond(), subject));
        String unsigned = header + "." + claims;
        try {
            Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
            signature.initSign(privateKey);
            signature.update(unsigned.getBytes(StandardCharsets.US_ASCII));
            return "vapid t=%s.%s, k=%s".formatted(unsigned, URL.encodeToString(signature.sign()), publicKey);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("푸시 서명에 실패했습니다.", e);
        }
    }

    private static String encode(String json) {
        return URL.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    /** 로그에 개인 키가 찍히지 않게 한다 */
    @Override
    public String toString() {
        return "VapidKey[publicKey=" + publicKey + "]";
    }
}
