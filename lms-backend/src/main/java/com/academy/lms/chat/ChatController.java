package com.academy.lms.chat;

import com.academy.lms.chat.ChatDtos.ChatRequest;
import com.academy.lms.chat.ChatDtos.ChatUsageView;
import com.academy.lms.global.security.AuthMember;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 학생만 쓸 수 있다 (SecurityConfig). 응답은 delta, done, error 이벤트로 이루어진 SSE 스트림 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping
    public SseEmitter chat(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody ChatRequest request) {
        return chatService.chat(me, request.message());
    }

    @GetMapping("/usage")
    public ChatUsageView usage(@AuthenticationPrincipal AuthMember me) {
        return chatService.usage(me);
    }
}
