package com.academy.lms.notification.push;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.notification.push.PushDtos.DeviceRequest;
import com.academy.lms.notification.push.PushDtos.DeviceStatus;
import com.academy.lms.notification.push.PushDtos.PushSettings;
import com.academy.lms.notification.push.PushDtos.PushSettingsRequest;
import com.academy.lms.notification.push.PushDtos.SubscribeRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 휴대폰 알림 설정. 선생님만 쓴다 (SecurityConfig) */
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final PushService pushService;

    public PushController(PushService pushService) {
        this.pushService = pushService;
    }

    @GetMapping("/settings")
    public PushSettings settings(@AuthenticationPrincipal AuthMember me) {
        return pushService.settings(me);
    }

    @PutMapping("/settings")
    public PushSettings saveSettings(@AuthenticationPrincipal AuthMember me,
                                     @Valid @RequestBody PushSettingsRequest request) {
        return pushService.saveSettings(request, me);
    }

    @PostMapping("/devices")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody SubscribeRequest request) {
        pushService.subscribe(request, me);
    }

    @PostMapping("/devices/status")
    public DeviceStatus status(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody DeviceRequest request) {
        return pushService.status(request.endpoint(), me);
    }

    @PostMapping("/devices/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody DeviceRequest request) {
        pushService.unsubscribe(request.endpoint(), me);
    }

    @PostMapping("/devices/test")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void test(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody DeviceRequest request) {
        pushService.sendTest(request.endpoint(), me);
    }
}
