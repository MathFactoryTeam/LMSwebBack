package com.academy.lms.chat;

import com.academy.lms.chat.ChatDtos.ChatUsageView;
import com.academy.lms.global.config.AppProperties;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 챗봇에는 학생 개인 정보나 다른 학생 데이터를 넣지 않는다. 일반 학습 도우미 역할만 준다.
 * 사용 횟수 확인 → LLM 스트리밍 호출 → 받은 글자를 SSE로 그대로 흘려보낸다.
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final long EMITTER_TIMEOUT_MS = Duration.ofSeconds(90).toMillis();

    private final ChatQuotaService quotaService;
    private final LlmClient llmClient;
    private final AppProperties.Chat properties;
    private final ThreadPoolTaskExecutor executor;

    public ChatService(ChatQuotaService quotaService, LlmClient llmClient, AppProperties.Chat properties,
                       @Qualifier("chatExecutor") ThreadPoolTaskExecutor executor) {
        this.quotaService = quotaService;
        this.llmClient = llmClient;
        this.properties = properties;
        this.executor = executor;
    }

    public SseEmitter chat(AuthMember me, String message) {
        String input = message.strip();
        if (input.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT);
        }
        if (input.length() > properties.maxInputLength()) {
            input = input.substring(0, properties.maxInputLength());
        }
        quotaService.consume(me.id());

        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        String question = input;
        try {
            executor.execute(() -> streamAnswer(emitter, question));
        } catch (TaskRejectedException e) {
            throw new BusinessException(ErrorCode.CHAT_BUSY);
        }
        return emitter;
    }

    public ChatUsageView usage(AuthMember me) {
        return quotaService.usage(me.id());
    }

    private void streamAnswer(SseEmitter emitter, String question) {
        try {
            llmClient.stream(properties.systemPrompt(), question, text -> send(emitter, "delta", text));
            send(emitter, "done", "");
            emitter.complete();
        } catch (ClientDisconnectedException e) {
            // 학생이 화면을 닫아 연결이 끊긴 경우. LLM 스트림 읽기도 여기서 멈춘다
            log.debug("챗봇 연결이 끊겼습니다: {}", e.getMessage());
            emitter.complete();
        } catch (RuntimeException e) {
            log.warn("챗봇 응답 실패", e);
            try {
                emitter.send(SseEmitter.event().name("error").data("답변을 만들지 못했습니다. 잠시 후 다시 시도해 주세요."));
            } catch (IOException ignored) {
                // 이미 끊긴 연결
            }
            emitter.complete();
        }
    }

    private static void send(SseEmitter emitter, String event, String data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException e) {
            throw new ClientDisconnectedException(e);
        }
    }

    private static class ClientDisconnectedException extends RuntimeException {

        ClientDisconnectedException(IOException cause) {
            super(cause.getMessage(), cause);
        }
    }
}
