package com.academy.lms.notification.push;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;

/**
 * 기기가 보내온 푸시 주소 검사. 서버가 이 주소로 직접 요청을 보내므로,
 * 알려진 푸시 서버가 아닌 주소(내부망 등)는 받지 않는다.
 */
final class PushEndpoints {

    private static final List<String> HOSTS = List.of("fcm.googleapis.com");
    private static final List<String> HOST_SUFFIXES =
            List.of(".push.apple.com", ".push.services.mozilla.com", ".notify.windows.com");

    private PushEndpoints() {
    }

    static boolean isAllowed(String endpoint) {
        try {
            URI uri = new URI(endpoint);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                return false;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return HOSTS.contains(host) || HOST_SUFFIXES.stream().anyMatch(host::endsWith);
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
