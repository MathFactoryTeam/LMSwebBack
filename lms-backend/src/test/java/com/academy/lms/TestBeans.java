package com.academy.lms;

import com.academy.lms.chat.LlmClient;
import com.academy.lms.notification.push.PushDtos.PushMessage;
import com.academy.lms.notification.push.PushSender;
import com.academy.lms.notification.push.PushSubscription;
import com.academy.lms.storage.FileStorage;
import com.academy.lms.storage.PresignedUpload;
import com.academy.lms.storage.StoredObject;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** S3와 LLM 대신 쓰는 메모리 구현 */
@TestConfiguration
public class TestBeans {

    public static final String UPLOAD_BASE = "https://test-bucket.local/";

    @Bean
    public InMemoryFileStorage fileStorage() {
        return new InMemoryFileStorage();
    }

    @Bean
    public LlmClient llmClient() {
        return (systemPrompt, userMessage, onText) -> {
            onText.accept("풀이 방향을 ");
            onText.accept("같이 생각해 봐요.");
        };
    }

    @Bean
    public RecordingPushSender pushSender() {
        return new RecordingPushSender();
    }

    /** 푸시 서버로 보내는 대신 기억해 둔다 */
    public static class RecordingPushSender implements PushSender {

        public record Sent(String endpoint, PushMessage message) {
        }

        public final List<Sent> sent = new CopyOnWriteArrayList<>();
        public final Set<String> gone = ConcurrentHashMap.newKeySet();

        @Override
        public Result send(PushSubscription device, PushMessage message) {
            if (gone.contains(device.getEndpoint())) {
                return Result.GONE;
            }
            sent.add(new Sent(device.getEndpoint(), message));
            return Result.SENT;
        }

        public List<PushMessage> to(String endpoint) {
            return sent.stream().filter(s -> s.endpoint().equals(endpoint)).map(Sent::message).toList();
        }
    }

    public static class InMemoryFileStorage implements FileStorage {

        private final Map<String, StoredObject> objects = new ConcurrentHashMap<>();

        @Override
        public PresignedUpload presignUpload(String key, String contentType, Duration ttl) {
            return new PresignedUpload(UPLOAD_BASE + key, "PUT", Map.of("Content-Type", contentType),
                    Instant.now().plus(ttl));
        }

        @Override
        public String presignView(String key, Duration ttl) {
            return "https://view.local/" + key;
        }

        @Override
        public Optional<StoredObject> head(String key) {
            return Optional.ofNullable(objects.get(key));
        }

        @Override
        public void delete(String key) {
            objects.remove(key);
        }

        /** 브라우저가 Presigned URL로 S3에 올린 것처럼 만든다 */
        public void simulateUpload(String uploadUrl, long sizeBytes, String contentType) {
            objects.put(uploadUrl.substring(UPLOAD_BASE.length()), new StoredObject(sizeBytes, contentType));
        }

        public boolean contains(String uploadUrl) {
            return objects.containsKey(uploadUrl.substring(UPLOAD_BASE.length()));
        }
    }
}
