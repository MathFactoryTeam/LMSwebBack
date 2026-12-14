package com.academy.lms.lecture;

import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 선생님이 붙여 넣은 유튜브 주소에서 영상 ID(11자)만 꺼낸다.
 * 주소를 그대로 저장해 화면에 링크로 내보내면 javascript: 같은 주소가 섞일 수 있으므로,
 * 유튜브 주소인지 확인하고 ID 만 남긴다.
 */
public final class YouTubeUrls {

    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Set<String> YOUTUBE_HOSTS = Set.of(
            "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
            "youtube-nocookie.com", "www.youtube-nocookie.com");
    private static final Set<String> SHORT_HOSTS = Set.of("youtu.be", "www.youtu.be");
    /** youtube.com/{prefix}/{id} 형태 */
    private static final Set<String> PATH_PREFIXES = Set.of("shorts", "embed", "live", "v");

    private YouTubeUrls() {
    }

    public static String videoId(String input) {
        if (input == null) {
            throw invalid();
        }
        String value = input.strip();
        if (VIDEO_ID.matcher(value).matches()) {
            return value;
        }
        if (!value.contains("://")) {
            // "youtu.be/xxxx" 처럼 주소 앞부분을 빼고 붙여 넣은 경우
            value = "https://" + value;
        }

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw invalid();
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !scheme.equals("http")) {
            throw invalid();
        }

        String[] path = segments(uri.getPath());
        String candidate = null;
        if (SHORT_HOSTS.contains(host)) {
            candidate = path.length >= 1 ? path[0] : null;
        } else if (YOUTUBE_HOSTS.contains(host)) {
            if (path.length == 1 && path[0].equals("watch")) {
                candidate = queryParam(uri.getRawQuery(), "v");
            } else if (path.length >= 2 && PATH_PREFIXES.contains(path[0])) {
                candidate = path[1];
            }
        }
        if (candidate == null || !VIDEO_ID.matcher(candidate).matches()) {
            throw invalid();
        }
        return candidate;
    }

    private static String[] segments(String path) {
        if (path == null || path.isBlank()) {
            return new String[0];
        }
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        return trimmed.isEmpty() ? new String[0] : trimmed.split("/");
    }

    private static String queryParam(String rawQuery, String name) {
        if (rawQuery == null) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return pair.substring(eq + 1);
            }
        }
        return null;
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_YOUTUBE_URL);
    }
}
