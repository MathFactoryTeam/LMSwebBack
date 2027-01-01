package com.academy.lms.classroom;

import com.academy.lms.member.Member;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class ClassroomDtos {

    private ClassroomDtos() {
    }

    public record CreateClassroomRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record RenameClassroomRequest(@NotBlank @Size(max = 100) String name) {
    }

    public record EnrollRequest(@NotEmpty @Size(max = 100) List<@NotBlank String> loginIds) {
    }

    public record EnrollResult(int enrolledCount, List<String> alreadyEnrolled, List<String> notFound) {
    }

    /** 반에 넣을 학생 고르기 한 줄. myClassroomNames: 이 선생님의 다른 반 중 이미 다니는 반 */
    public record CandidateRow(Long id, String loginId, String name, List<String> myClassroomNames) {
    }

    /** hasMore 가 true 면 검색어를 더 좁혀 달라고 안내한다 */
    public record CandidatePage(List<CandidateRow> items, boolean hasMore) {
    }

    /** 선생님이 보는 반 학생 목록 한 줄. 누르면 /api/students/{id} 로 상세와 메모를 본다 */
    public record StudentRow(Long id, String loginId, String name, String phone) {

        public static StudentRow from(Member student) {
            return new StudentRow(student.getId(), student.getLoginId(), student.getName(), student.getPhone());
        }
    }

    public record ClassroomResponse(Long id, String name, Long teacherId, String teacherName) {

        public static ClassroomResponse from(Classroom classroom) {
            return new ClassroomResponse(classroom.getId(), classroom.getName(),
                    classroom.getTeacher().getId(), classroom.getTeacher().getName());
        }
    }
}
