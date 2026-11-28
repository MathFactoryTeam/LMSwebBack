package com.academy.lms.storage;

import java.time.Duration;
import java.util.Optional;

/** 사진 저장소. 운영은 S3, 테스트는 메모리 구현을 쓴다. */
public interface FileStorage {

    /** 브라우저가 직접 올릴 수 있는 업로드 URL. Content-Type이 서명에 포함된다. */
    PresignedUpload presignUpload(String key, String contentType, Duration ttl);

    /** 잠깐 동안만 볼 수 있는 조회 URL */
    String presignView(String key, Duration ttl);

    /** 객체가 실제로 있는지, 크기와 형식은 무엇인지 확인한다. 없으면 빈 값 */
    Optional<StoredObject> head(String key);

    void delete(String key);
}
