package com.academy.lms.chat;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** 학생별 하루 챗봇 호출 수 */
@Entity
@Table(name = "chat_usage")
public class ChatUsage {

    @EmbeddedId
    private ChatUsageId id;

    @Column(name = "request_count", nullable = false)
    private int requestCount;

    protected ChatUsage() {
    }

    private ChatUsage(ChatUsageId id, int requestCount) {
        this.id = id;
        this.requestCount = requestCount;
    }

    public static ChatUsage first(Long memberId, LocalDate date) {
        return new ChatUsage(new ChatUsageId(memberId, date), 1);
    }

    public ChatUsageId getId() {
        return id;
    }

    public int getRequestCount() {
        return requestCount;
    }
}
