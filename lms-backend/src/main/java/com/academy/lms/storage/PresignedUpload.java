package com.academy.lms.storage;

import java.time.Instant;
import java.util.Map;

/** 브라우저는 url 로 method 요청을 보내고, headers 를 그대로 붙여야 서명이 맞는다 */
public record PresignedUpload(String url, String method, Map<String, String> headers, Instant expiresAt) {
}
