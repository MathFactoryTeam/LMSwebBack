package com.academy.lms.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class ChatDtos {

    private ChatDtos() {
    }

    /** 실제 입력 길이 제한(기본 2,000자)은 서버에서 자른다. 여기서는 터무니없이 긴 요청만 막는다 */
    public record ChatRequest(@NotBlank @Size(max = 10000) String message) {
    }

    public record ChatUsageView(int used, int limit) {
    }
}
