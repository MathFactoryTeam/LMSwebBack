package com.academy.lms.chat;

import java.util.function.Consumer;

/** 외부 LLM 호출. 제공자를 바꾸려면 이 인터페이스의 구현만 바꾸면 된다 */
public interface LlmClient {

    /** 답변을 받는 대로 onText 로 흘려보낸다. 끝날 때까지 블로킹한다 */
    void stream(String systemPrompt, String userMessage, Consumer<String> onText);

    class LlmException extends RuntimeException {

        public LlmException(String message) {
            super(message);
        }

        public LlmException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
