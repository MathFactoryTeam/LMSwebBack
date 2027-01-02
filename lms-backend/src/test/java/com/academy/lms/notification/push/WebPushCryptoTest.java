package com.academy.lms.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECPrivateKeySpec;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class WebPushCryptoTest {

    private static final Base64.Decoder URL = Base64.getUrlDecoder();

    /** RFC 8291 부록 A 의 예제와 결과가 한 바이트도 다르지 않아야 한다 */
    @Test
    void matchesRfc8291Example() throws Exception {
        KeyPair sender = new KeyPair(
                WebPushCrypto.decodePoint(URL.decode(
                        "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")),
                KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(
                        new BigInteger(1, URL.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw")),
                        WebPushCrypto.p256())));
        byte[] body = WebPushCrypto.encrypt(
                "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8),
                URL.decode("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"),
                URL.decode("BTBZMqHH6r4Tts7J_aSIgg"), sender, URL.decode("DGv6ra1nlYgDCS1FRnbzlw"));

        assertThat(Base64.getUrlEncoder().withoutPadding().encodeToString(body)).isEqualTo(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK"
                        + "6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void vapidTokenIsSignedByStoredKey() throws Exception {
        KeyPair pair = WebPushCrypto.generateKeyPair();
        VapidKey original = VapidKey.of(pair);
        VapidKey restored = VapidKey.decode(original.publicKey(), original.encodedPrivateKey());

        String header = restored.authorization("https://web.push.apple.com", "https://example.com",
                Instant.ofEpochSecond(1_900_000_000));
        String token = header.substring("vapid t=".length(), header.indexOf(", k="));
        String[] parts = token.split("\\.");
        assertThat(new String(URL.decode(parts[1]), StandardCharsets.UTF_8)).isEqualTo(
                "{\"aud\":\"https://web.push.apple.com\",\"exp\":1900000000,\"sub\":\"https://example.com\"}");
        assertThat(header).endsWith(", k=" + original.publicKey());

        ECPublicKey publicKey = WebPushCrypto.decodePoint(URL.decode(original.publicKey()));
        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(publicKey);
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(URL.decode(parts[2]))).isTrue();
    }
}
