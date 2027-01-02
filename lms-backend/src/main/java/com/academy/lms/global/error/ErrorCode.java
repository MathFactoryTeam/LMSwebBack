package com.academy.lms.global.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
    LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
    FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
    NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),
    ERASE_CONFIRM_MISMATCH(HttpStatus.BAD_REQUEST, "확인용 아이디가 학생 아이디와 같지 않습니다."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
    DUPLICATE_LOGIN_ID(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
    SIGNUP_PENDING(HttpStatus.FORBIDDEN, "가입 승인을 기다리고 있습니다. 선생님이 승인하면 로그인할 수 있습니다."),
    SIGNUP_ALREADY_DECIDED(HttpStatus.CONFLICT, "이미 처리된 가입 요청입니다."),
    INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "현재 비밀번호가 올바르지 않습니다."),
    INVALID_PHONE(HttpStatus.BAD_REQUEST, "전화번호 형식이 올바르지 않습니다. 예: 010-1234-5678"),
    INVALID_YOUTUBE_URL(HttpStatus.BAD_REQUEST, "유튜브 영상 주소를 확인해 주세요. 예: https://youtu.be/영상ID"),
    INVALID_SCHEDULE(HttpStatus.BAD_REQUEST, "공개 시각은 마감 시각보다 앞서야 합니다."),
    UNSUPPORTED_SUBMISSION_TYPE(HttpStatus.BAD_REQUEST, "아직 지원하지 않는 제출 방식입니다."),
    SUBMISSION_CLOSED(HttpStatus.CONFLICT, "마감된 숙제입니다."),
    SUBMISSION_REVIEWED(HttpStatus.CONFLICT, "피드백이 끝난 제출은 수정할 수 없습니다."),
    SUBMISSION_NOT_READY(HttpStatus.CONFLICT, "아직 제출이 완료되지 않았습니다."),
    TOO_MANY_PHOTOS(HttpStatus.BAD_REQUEST, "제출할 수 있는 사진 장수를 넘었습니다."),
    UNSUPPORTED_FILE_TYPE(HttpStatus.BAD_REQUEST, "jpeg, png, webp, heic 사진만 올릴 수 있습니다."),
    FILE_TOO_LARGE(HttpStatus.BAD_REQUEST, "사진 한 장의 크기는 10MB 이하여야 합니다."),
    FILE_NOT_UPLOADED(HttpStatus.CONFLICT, "업로드가 끝나지 않은 사진이 있습니다."),
    NO_FILES(HttpStatus.BAD_REQUEST, "제출할 사진이 없습니다."),
    CONCURRENT_UPDATE(HttpStatus.CONFLICT, "다른 요청과 충돌했습니다. 다시 시도해 주세요."),
    CHAT_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "오늘 챗봇 사용 횟수를 모두 썼습니다."),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 잦습니다. 잠시 후 다시 시도해 주세요."),
    SERVER_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "접속이 많아 잠시 처리하지 못했습니다. 잠시 후 다시 시도해 주세요."),
    CHAT_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "챗봇 요청이 많습니다. 잠시 후 다시 시도해 주세요."),
    PUSH_FAILED(HttpStatus.BAD_GATEWAY, "알림을 보내지 못했습니다. 알림을 껐다가 다시 켜 주세요."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다.");

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus status() {
        return status;
    }

    public String message() {
        return message;
    }
}
