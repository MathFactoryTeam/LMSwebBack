package com.academy.lms.notification.push;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class PushDtos {

    private PushDtos() {
    }

    /** publicKey: 브라우저가 기기를 등록할 때 쓰는 서버 공개 키 */
    public record PushSettings(String publicKey, boolean questionOn, boolean submissionOn, boolean signupOn,
                               boolean showDetail) {
    }

    public record PushSettingsRequest(@NotNull Boolean questionOn, @NotNull Boolean submissionOn,
                                      @NotNull Boolean signupOn, @NotNull Boolean showDetail) {
    }

    public record SubscribeRequest(@NotBlank @Size(max = 1000) String endpoint,
                                   @NotBlank @Size(max = 100) String p256dh,
                                   @NotBlank @Size(max = 50) String auth) {
    }

    /** 기기 주소는 비밀 값이라 URL 이 아니라 본문으로 받는다 */
    public record DeviceRequest(@NotBlank @Size(max = 1000) String endpoint) {
    }

    public record DeviceStatus(boolean registered) {
    }

    /** 휴대폰의 서비스 워커(sw.js)가 받는 내용 */
    public record PushMessage(String title, String body, String url, String tag) {
    }
}
