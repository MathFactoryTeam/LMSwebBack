package com.academy.lms.lecture;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public final class LectureDtos {

    private LectureDtos() {
    }

    /**
     * url 에는 유튜브 주소(youtu.be, watch, shorts, embed, live)나 영상 ID 를 그대로 보낸다.
     * description 은 없어도 되고, 빈 값을 보내면 지운다.
     */
    public record LectureRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 500) String url,
            @Size(max = 2000) String description) {
    }

    /** 화면은 videoId 로 https://www.youtube.com/embed/{videoId} 를 만들어 보여 준다 */
    public record LectureView(
            Long id,
            Long classroomId,
            String classroomName,
            String title,
            String videoId,
            String description,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        /** 반 이름을 읽으므로 classroom 을 함께 가져온 엔티티(또는 트랜잭션 안)에서 부른다 */
        static LectureView from(Lecture lecture) {
            return new LectureView(lecture.getId(), lecture.getClassroom().getId(), lecture.getClassroom().getName(),
                    lecture.getTitle(), lecture.getVideoId(), lecture.getDescription(),
                    lecture.getCreatedAt(), lecture.getUpdatedAt());
        }
    }
}
