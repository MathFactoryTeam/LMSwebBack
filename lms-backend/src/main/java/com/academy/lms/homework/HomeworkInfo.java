package com.academy.lms.homework;

import com.academy.lms.homework.HomeworkDtos.HomeworkDetail;
import java.time.LocalDateTime;

/** 숙제 상세 + 권한 검사에 필요한 정보. 캐시용 값 */
public record HomeworkInfo(HomeworkDetail detail, Long teacherId, boolean classroomDeleted) {

    public static HomeworkInfo from(Homework homework) {
        return new HomeworkInfo(HomeworkDetail.from(homework), homework.getClassroom().getTeacher().getId(),
                homework.getClassroom().isDeleted());
    }

    public Long classroomId() {
        return detail.classroomId();
    }

    public boolean isPublished(LocalDateTime now) {
        return !detail.publishAt().isAfter(now);
    }
}
