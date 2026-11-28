package com.academy.lms.notification;

public enum EmailPolicy {
    /** 사이트 알림만 (학생) */
    NONE,
    /** 커밋 직후 바로 메일 (질문) */
    IMMEDIATE,
    /** 10분마다 묶어서 메일 (제출) */
    DIGEST
}
