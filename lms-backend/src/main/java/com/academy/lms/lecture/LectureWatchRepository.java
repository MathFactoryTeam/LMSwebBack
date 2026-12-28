package com.academy.lms.lecture;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LectureWatchRepository extends JpaRepository<LectureWatch, Long> {

    List<LectureWatch> findByLectureId(Long lectureId);

    /** 이탈과 머문 시간이 동시에 와도 빠지지 않게 줄을 잠그고 고친다 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from LectureWatch w where w.lectureId = :lectureId and w.studentId = :studentId")
    Optional<LectureWatch> findForUpdate(@Param("lectureId") Long lectureId, @Param("studentId") Long studentId);

    @Modifying
    @Query("delete from LectureWatch w where w.lectureId = :lectureId")
    int deleteByLecture(@Param("lectureId") Long lectureId);
}
