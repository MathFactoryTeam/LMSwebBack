package com.academy.lms.studentnote;

import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.common.PhoneNumbers;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.studentnote.StudentNoteDtos.NoteView;
import com.academy.lms.studentnote.StudentNoteDtos.SaveNoteRequest;
import com.academy.lms.studentnote.StudentNoteDtos.StudentDetail;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 선생님만 쓰는 학생 화면과 메모.
 * 1) SecurityConfig 에서 /api/students/** 를 TEACHER 만 허용하고
 * 2) 여기서 한 번 더, 내 반(삭제되지 않은 반)에 등록된 학생인지 확인한다.
 * 조건이 안 맞으면 학생이 있는지조차 알 수 없게 404 를 돌려준다.
 */
@Service
public class StudentNoteService {

    private final MemberRepository memberRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentNoteRepository noteRepository;

    public StudentNoteService(MemberRepository memberRepository, EnrollmentRepository enrollmentRepository,
                              StudentNoteRepository noteRepository) {
        this.memberRepository = memberRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.noteRepository = noteRepository;
    }

    @Transactional(readOnly = true)
    public StudentDetail detail(Long studentId, AuthMember me) {
        List<String> classrooms = myClassroomsOf(studentId, me);
        Member student = memberRepository.findById(studentId).orElseThrow(StudentNoteService::notFound);
        NoteView note = noteRepository.findByTeacherIdAndStudentId(me.id(), studentId)
                .map(NoteView::from)
                .orElseGet(NoteView::empty);
        return new StudentDetail(student.getId(), student.getLoginId(), student.getName(), student.getPhone(),
                classrooms, student.getGuardianConsentAt(), note);
    }

    @Transactional
    public NoteView save(Long studentId, SaveNoteRequest request, AuthMember me) {
        myClassroomsOf(studentId, me);
        String parentPhone = PhoneNumbers.optionalAny(request.parentPhone());
        String memo = request.memo() == null || request.memo().isBlank() ? null : request.memo().strip();

        StudentNote note = noteRepository.findByTeacherIdAndStudentId(me.id(), studentId)
                .orElseGet(() -> new StudentNote(me.id(), studentId));
        note.update(parentPhone, memo);
        try {
            return NoteView.from(noteRepository.saveAndFlush(note));
        } catch (DataIntegrityViolationException e) {
            // 같은 학생 메모를 두 탭에서 동시에 처음 저장한 경우 (ux_student_note)
            throw new BusinessException(ErrorCode.CONCURRENT_UPDATE);
        }
    }

    private List<String> myClassroomsOf(Long studentId, AuthMember me) {
        if (!me.isTeacher()) {
            throw notFound();
        }
        List<String> names = enrollmentRepository.findClassroomNamesTaughtBy(studentId, me.id());
        if (names.isEmpty()) {
            throw notFound();
        }
        return names;
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND);
    }
}
