package com.academy.lms.studentnote;

import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public final class StudentNoteDtos {

    private StudentNoteDtos() {
    }

    /** 선생님 전용 학생 화면. 학생 기본 정보 + 이 선생님의 메모 */
    public record StudentDetail(
            Long id,
            String loginId,
            String name,
            String phone,
            List<String> classroomNames,
            LocalDateTime guardianConsentAt,
            NoteView note) {
    }

    /** 아직 적은 적이 없으면 항목은 비어 있고 updatedAt 이 null 이다 */
    public record NoteView(String parentPhone, String memo, LocalDateTime updatedAt) {

        static NoteView empty() {
            return new NoteView(null, null, null);
        }

        static NoteView from(StudentNote note) {
            return new NoteView(note.getParentPhone(), note.getMemo(), note.getUpdatedAt());
        }
    }

    /** 보호자 번호와 기타 사항은 항상 같이 저장한다. 빈 값을 보내면 지운다 */
    public record SaveNoteRequest(@Size(max = 20) String parentPhone, @Size(max = 2000) String memo) {
    }
}
