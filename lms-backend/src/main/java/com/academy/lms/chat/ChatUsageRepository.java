package com.academy.lms.chat;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChatUsageRepository extends JpaRepository<ChatUsage, ChatUsageId> {

    /** 한도 안일 때만 1 올린다. 확인과 증가가 UPDATE 한 번에 끝나서 동시 요청에도 한도를 넘지 않는다 */
    @Modifying
    @Query("""
            update ChatUsage u set u.requestCount = u.requestCount + 1
            where u.id.memberId = :memberId and u.id.usageDate = :date and u.requestCount < :limit
            """)
    int increment(@Param("memberId") Long memberId, @Param("date") LocalDate date, @Param("limit") int limit);
}
