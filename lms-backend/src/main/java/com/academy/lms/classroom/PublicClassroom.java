package com.academy.lms.classroom;

/** 회원가입 화면의 반 선택 목록. 로그인 전에 보이므로 최소 정보만 담는다 */
public record PublicClassroom(Long id, String name, String teacherName) {
}
