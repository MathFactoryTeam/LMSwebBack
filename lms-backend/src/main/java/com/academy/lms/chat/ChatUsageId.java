package com.academy.lms.chat;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;

@Embeddable
public class ChatUsageId implements Serializable {

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "usage_date", nullable = false)
    private LocalDate usageDate;

    protected ChatUsageId() {
    }

    public ChatUsageId(Long memberId, LocalDate usageDate) {
        this.memberId = memberId;
        this.usageDate = usageDate;
    }

    public Long getMemberId() {
        return memberId;
    }

    public LocalDate getUsageDate() {
        return usageDate;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ChatUsageId other)) {
            return false;
        }
        return Objects.equals(memberId, other.memberId) && Objects.equals(usageDate, other.usageDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(memberId, usageDate);
    }
}
