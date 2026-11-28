package com.academy.lms.chat;

import com.academy.lms.global.config.AppProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Anthropic Messages API 스트리밍 호출.
 * 응답은 SSE 형식이며, content_block_delta 이벤트의 text_delta 만 꺼내서 넘긴다.
 */
@Component
@ConditionalOnProperty(name = "app.chat.provider", havingValue = "anthropic", matchIfMissing = true)
public class AnthropicLlmClient implements LlmClient {

    private static final String API_VERSION = "2023-06-01";

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AppProperties.Chat properties;

    public AnthropicLlmClient(ObjectMapper objectMapper, AppProperties.Chat properties) {
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public void stream(String systemPrompt, String userMessage, Consumer<String> onText) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.apiUrl()))
                .timeout(Duration.ofSeconds(60))
                .header("x-api-key", properties.apiKey())
                .header("anthropic-version", API_VERSION)
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(systemPrompt, userMessage)))
                .build();
        try {
            HttpResponse<Stream<String>> response = httpClient.send(request, HttpResponse.BodyHandlers.ofLines());
            try (Stream<String> lines = response.body()) {
                if (response.statusCode() != 200) {
                    String body = lines.limit(20).collect(Collectors.joining("\n"));
                    throw new LlmException("LLM 응답 오류 " + response.statusCode() + ": " + body);
                }
                lines.forEach(line -> handleLine(line, onText));
            }
        } catch (IOException e) {
            throw new LlmException("LLM 호출 실패", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("LLM 호출이 중단되었습니다", e);
        }
    }

    private void handleLine(String line, Consumer<String> onText) {
        if (!line.startsWith("data:")) {
            return;
        }
        String data = line.substring(5).trim();
        if (data.isEmpty()) {
            return;
        }
        JsonNode event;
        try {
            event = objectMapper.readTree(data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String type = event.path("type").asText();
        if ("content_block_delta".equals(type) && "text_delta".equals(event.path("delta").path("type").asText())) {
            onText.accept(event.path("delta").path("text").asText());
        } else if ("error".equals(type)) {
            throw new LlmException("LLM 스트림 오류: " + event.path("error").path("message").asText());
        }
    }

    private String requestBody(String systemPrompt, String userMessage) {
        Map<String, Object> body = Map.of(
                "model", properties.model(),
                "max_tokens", properties.maxTokens(),
                "system", systemPrompt,
                "stream", true,
                "messages", List.of(Map.of("role", "user", "content", userMessage)));
        try {
            return objectMapper.writeValueAsString(body);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
