package com.academy.lms.notification.push;

import com.academy.lms.global.config.AppProperties;
import com.academy.lms.notification.push.PushDtos.PushMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Apple, Google 등의 푸시 서버로 보낸다. 추가 가입이나 비용이 없다 */
@Component
@ConditionalOnProperty(name = "app.push.provider", havingValue = "webpush")
public class WebPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(WebPushSender.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** 휴대폰이 꺼져 있으면 하루까지 보관했다가 전달한다 */
    private static final Duration TTL = Duration.ofDays(1);

    private final PushServerKeys keys;
    private final ObjectMapper objectMapper;
    private final String subject;
    private final Clock clock;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public WebPushSender(PushServerKeys keys, ObjectMapper objectMapper, AppProperties.Mail mail, Clock clock) {
        this.keys = keys;
        this.objectMapper = objectMapper;
        this.subject = mail.frontendUrl();
        this.clock = clock;
    }

    @Override
    public Result send(PushSubscription device, PushMessage message) {
        URI uri = URI.create(device.getEndpoint());
        try {
            byte[] body = WebPushCrypto.encrypt(objectMapper.writeValueAsBytes(message),
                    Base64.getUrlDecoder().decode(device.getP256dh()), Base64.getUrlDecoder().decode(device.getAuth()));
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(TIMEOUT)
                    .header("TTL", String.valueOf(TTL.toSeconds()))
                    .header("Urgency", "high")
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("Authorization", keys.get().authorization("https://" + uri.getHost(), subject,
                            clock.instant().plus(Duration.ofHours(12))))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return Result.SENT;
            }
            if (status == 404 || status == 410) {
                return Result.GONE;
            }
            // 주소 전체는 기기 비밀 값이라 남기지 않는다
            log.warn("푸시 발송 실패 host={} status={} body={}", uri.getHost(), status, shorten(response.body()));
            return status == 429 || status >= 500 ? Result.RETRY : Result.FAILED;
        } catch (IOException e) {
            log.warn("푸시 서버 연결 실패 host={} {}", uri.getHost(), e.toString());
            return Result.RETRY;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.FAILED;
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.warn("푸시 암호화 실패 subscriptionId={} {}", device.getId(), e.toString());
            return Result.FAILED;
        }
    }

    private static String shorten(String body) {
        return body == null ? "" : body.substring(0, Math.min(body.length(), 200));
    }
}
