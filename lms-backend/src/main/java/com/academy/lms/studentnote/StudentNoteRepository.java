package com.academy.lms.studentnote;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentNoteRepository extends JpaRepository<StudentNote, Long> {

    Optional<StudentNote> findByTeacherIdAndStudentId(Long teacherId, Long studentId);
}
