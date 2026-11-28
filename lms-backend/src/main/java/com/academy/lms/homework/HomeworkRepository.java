package com.academy.lms.homework;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HomeworkRepository extends JpaRepository<Homework, Long> {

    String SUMMARY = """
            select new com.academy.lms.homework.HomeworkSummary(
                h.id, c.id, c.name, h.title, h.submissionType, h.maxPhotos, h.publishAt, h.dueAt, h.allowLate)
            from Homework h join h.classroom c
            """;

    @Query("select h from Homework h join fetch h.classroom c where h.id = :id")
    Optional<Homework> findWithClassroomById(@Param("id") Long id);

    @Query(SUMMARY + " where c.id = :classroomId order by h.dueAt desc")
    List<HomeworkSummary> findSummaries(@Param("classroomId") Long classroomId);

    @Query(SUMMARY + " where c.id = :classroomId and h.publishAt <= :now order by h.dueAt desc")
    List<HomeworkSummary> findPublishedSummaries(@Param("classroomId") Long classroomId,
                                                 @Param("now") LocalDateTime now);

    /** 학생 대시보드: 수강 중인 모든 반의 공개됐고 마감 전인 숙제 */
    @Query(SUMMARY + """
             where c.id in (select e.classroom.id from Enrollment e where e.student.id = :studentId)
               and c.deletedAt is null
               and h.publishAt <= :now and h.dueAt >= :now
             order by h.dueAt asc
            """)
    List<HomeworkSummary> findUpcomingForStudent(@Param("studentId") Long studentId,
                                                 @Param("now") LocalDateTime now);
}
