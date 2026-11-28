package com.academy.lms.studentnote;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.studentnote.StudentNoteDtos.NoteView;
import com.academy.lms.studentnote.StudentNoteDtos.SaveNoteRequest;
import com.academy.lms.studentnote.StudentNoteDtos.StudentDetail;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 선생님 전용 (SecurityConfig: /api/students/** → TEACHER) */
@RestController
@RequestMapping("/api/students/{studentId}")
public class StudentNoteController {

    private final StudentNoteService noteService;

    public StudentNoteController(StudentNoteService noteService) {
        this.noteService = noteService;
    }

    @GetMapping
    public StudentDetail detail(@AuthenticationPrincipal AuthMember me, @PathVariable Long studentId) {
        return noteService.detail(studentId, me);
    }

    @PutMapping("/note")
    public NoteView saveNote(@AuthenticationPrincipal AuthMember me, @PathVariable Long studentId,
                             @Valid @RequestBody SaveNoteRequest request) {
        return noteService.save(studentId, request, me);
    }
}
