package com.academy.lms.lecture;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class LectureDtos {

    /** 타임라인 시점 상한: 24시간 */
    public static final int MAX_SECONDS = 24 * 60 * 60;

    private LectureDtos() {
    }

    /** 타임라인 한 줄. seconds: 영상 시작부터 몇 초 */
    public record ChapterDto(
            @NotNull @Min(0) @Max(MAX_SECONDS) Integer seconds,
            @NotBlank @Size(max = 100) String title) {

        static ChapterDto from(LectureChapter chapter) {
            return new ChapterDto(chapter.getStartSeconds(), chapter.getTitle());
        }
    }

    /**
     * url 에는 유튜브 주소(youtu.be, watch, shorts, embed, live)나 영상 ID 를 그대로 보낸다.
     * description 은 없어도 되고, 빈 값을 보내면 지운다.
     * targetAll 이 false 면 studentIds 의 학생(이 반 학생)만 강의를 본다. 비우면 반 전체.
     * chapters 는 타임라인. 비우면 없음.
     */
    public record LectureRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 500) String url,
            @Size(max = 2000) String description,
            Boolean targetAll,
            @Size(max = 500) List<Long> studentIds,
            @Size(max = 100) List<@Valid ChapterDto> chapters) {
    }

    /** PLAY: 재생을 시작함, LEAVE: 재생 중에 화면을 벗어남, STAY: 강의 화면에 seconds 초 더 머묾 */
    public enum WatchEvent { PLAY, LEAVE, STAY }

    /** seconds 는 STAY 일 때만: 지난번에 보낸 뒤로 화면을 보고 있던 시간 */
    public record WatchRequest(@NotNull WatchEvent event, @Min(1) @Max(600) Integer seconds) {
    }

    /** 선생님용 한 줄. lastPlayedAt 이 비어 있으면 아직 재생하지 않은 학생 */
    public record WatchRow(Long studentId, String studentName, int leaveCount, int staySeconds,
                           LocalDateTime lastPlayedAt, LocalDateTime lastLeftAt) {
    }

    /**
     * 화면은 videoId 로 https://www.youtube.com/embed/{videoId} 를 만들어 보여 준다.
     * studentIds 는 선생님에게만 채워 준다 (학생에게는 같은 반 다른 학생이 누구인지 보이지 않게 빈 목록).
     */
    public record LectureView(
            Long id,
            Long classroomId,
            String classroomName,
            String title,
            String videoId,
            String description,
            boolean targetAll,
            List<Long> studentIds,
            List<ChapterDto> chapters,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        /** 반 이름과 컬렉션을 읽으므로 트랜잭션 안에서 부른다 */
        static LectureView from(Lecture lecture, boolean forTeacher) {
            return new LectureView(lecture.getId(), lecture.getClassroom().getId(), lecture.getClassroom().getName(),
                    lecture.getTitle(), lecture.getVideoId(), lecture.getDescription(),
                    lecture.isTargetAll(),
                    forTeacher ? lecture.getStudentIds().stream().sorted().toList() : List.of(),
                    lecture.getChapters().stream().map(ChapterDto::from).toList(),
                    lecture.getCreatedAt(), lecture.getUpdatedAt());
        }
    }
}
