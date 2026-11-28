package com.academy.lms.signup;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SignupRequestRepository extends JpaRepository<SignupRequest, Long> {

    boolean existsByLoginIdAndStatus(String loginId, SignupStatus status);

    Optional<SignupRequest> findFirstByLoginIdAndStatusOrderByIdDesc(String loginId, SignupStatus status);

    @Query("select r from SignupRequest r join fetch r.classroom c where r.id = :id")
    Optional<SignupRequest> findWithClassroomById(@Param("id") Long id);

    @Query("""
            select r from SignupRequest r join fetch r.classroom c
            where r.status = :status and c.teacher.id = :teacherId and c.deletedAt is null
            order by r.createdAt asc
            """)
    List<SignupRequest> findForTeacher(@Param("teacherId") Long teacherId, @Param("status") SignupStatus status);

    @Query("""
            select r from SignupRequest r join fetch r.classroom c
            where r.status = :status and c.deletedAt is null
            order by r.createdAt asc
            """)
    List<SignupRequest> findAllByStatus(@Param("status") SignupStatus status);

    @Query("""
            select count(r) from SignupRequest r join r.classroom c
            where r.status = :status and c.teacher.id = :teacherId and c.deletedAt is null
            """)
    long countForTeacher(@Param("teacherId") Long teacherId, @Param("status") SignupStatus status);

    /** 반을 삭제하면 그 반에 걸린 대기 요청은 모두 거절 처리한다 */
    @Modifying
    @Query("""
            update SignupRequest r
            set r.status = :rejected, r.decidedBy = :teacherId, r.decidedAt = :now, r.passwordHash = null
            where r.classroom.id = :classroomId and r.status = :pending
            """)
    int rejectPendingInClassroom(@Param("classroomId") Long classroomId, @Param("teacherId") Long teacherId,
                                 @Param("now") LocalDateTime now, @Param("pending") SignupStatus pending,
                                 @Param("rejected") SignupStatus rejected);
}
