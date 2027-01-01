package com.academy.lms.member;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByLoginId(String loginId);

    boolean existsByLoginId(String loginId);

    boolean existsByRole(Role role);

    List<Member> findByRoleAndActiveTrueOrderByNameAscIdAsc(Role role);

    List<Member> findByLoginIdInAndRole(Collection<String> loginIds, Role role);

    /**
     * 반에 넣을 학생 고르기: 활성 학생 중 이 반에 아직 없는 학생.
     * pattern 은 소문자 '%검색어%' (검색어가 없으면 '%'). fromClassroomId 가 있으면 그 반 학생만.
     * escape 를 적지 않으면 Hibernate 가 escape '' 를 붙이는데, Oracle 에서 '' 는 NULL 이라 아무것도 찾지 못한다.
     */
    @Query("""
            select m from Member m
            where m.role = :role and m.active = true
              and (lower(m.name) like :pattern escape '\\' or lower(m.loginId) like :pattern escape '\\')
              and not exists (select 1 from Enrollment e where e.student = m and e.classroom.id = :classroomId)
              and (:fromClassroomId is null
                   or exists (select 1 from Enrollment f where f.student = m and f.classroom.id = :fromClassroomId))
            order by m.name, m.id""")
    List<Member> findCandidates(@Param("role") Role role, @Param("pattern") String pattern,
                                @Param("classroomId") Long classroomId, @Param("fromClassroomId") Long fromClassroomId,
                                Pageable pageable);

    /** 관리자 학생 찾기: 비활성 학생도 포함. pattern 규칙은 findCandidates 와 같다 */
    @Query("""
            select m from Member m
            where m.role = :role
              and (lower(m.name) like :pattern escape '\\' or lower(m.loginId) like :pattern escape '\\')
            order by m.name, m.id""")
    List<Member> searchStudents(@Param("role") Role role, @Param("pattern") String pattern, Pageable pageable);
}
