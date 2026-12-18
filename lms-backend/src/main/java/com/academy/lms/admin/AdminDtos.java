package com.academy.lms.admin;

import java.time.LocalDateTime;
import java.util.List;

public final class AdminDtos {

    private AdminDtos() {
    }

    /** 관리자 학생 목록 한 줄. 지금 다니는 반 이름을 함께 보여 줘서 동명이인을 구별하게 한다 */
    public record AdminStudentRow(Long id, String loginId, String name, LocalDateTime createdAt,
                                  List<String> classroomNames) {
    }

    public record AdminStudentPage(List<AdminStudentRow> items, boolean hasMore) {
    }

    /** 말소된 기록 건수 (사진은 저장소에서 지운 파일 수) */
    public record ErasureResult(int submissions, int photos, int questions, int notifications) {
    }
}
