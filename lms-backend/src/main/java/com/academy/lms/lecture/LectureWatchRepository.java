package com.academy.lms.lecture;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LectureWatchRepository extends JpaRepository<LectureWatch, Long> {

    List<LectureWatch> findByLectureId(Long lectureId);

    @Modifying
    @Query("update LectureWatch w set w.lastPlayedAt = :now where w.lectureId = :lectureId and w.studentId = :studentId")
    int played(@Param("lectureId") Long lectureId, @Param("studentId") Long studentId, @Param("now") LocalDateTime now);

    /** 횟수는 DB에서 더한다 (동시에 와도 빠지지 않게) */
    @Modifying
    @Query("""
            update LectureWatch w set w.leaveCount = w.leaveCount + 1, w.lastLeftAt = :now
            where w.lectureId = :lectureId and w.studentId = :studentId""")
    int left(@Param("lectureId") Long lectureId, @Param("studentId") Long studentId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("delete from LectureWatch w where w.lectureId = :lectureId")
    int deleteByLecture(@Param("lectureId") Long lectureId);
}
