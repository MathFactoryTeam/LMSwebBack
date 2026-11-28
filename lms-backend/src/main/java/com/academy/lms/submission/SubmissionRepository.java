package com.academy.lms.submission;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    /** ux_submission 인덱스를 탄다 */
    Optional<Submission> findByHomeworkIdAndStudentId(Long homeworkId, Long studentId);

    List<Submission> findByStudentIdAndHomeworkIdIn(Long studentId, Collection<Long> homeworkIds);

    List<Submission> findByHomeworkId(Long homeworkId);

    @Query("""
            select s from Submission s
            join fetch s.homework h
            join fetch h.classroom
            join fetch s.student
            where s.id = :id
            """)
    Optional<Submission> findDetailById(@Param("id") Long id);
}
