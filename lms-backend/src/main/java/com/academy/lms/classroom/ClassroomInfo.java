package com.academy.lms.classroom;

/** 권한 검사에 필요한 반 정보만 담은 캐시용 값 */
public record ClassroomInfo(Long id, String name, Long teacherId, boolean deleted) {

    public static ClassroomInfo from(Classroom classroom) {
        return new ClassroomInfo(classroom.getId(), classroom.getName(), classroom.getTeacher().getId(),
                classroom.isDeleted());
    }
}
