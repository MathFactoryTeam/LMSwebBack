package com.academy.lms.global.common;

import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import java.util.regex.Pattern;

/**
 * 전화번호는 숫자만 저장한다. 입력은 "010-1234-5678", "010 1234 5678", "01012345678" 모두 받는다.
 */
public final class PhoneNumbers {

    /** 휴대폰: 010, 011, 016~019 */
    private static final Pattern MOBILE = Pattern.compile("^01[016789]\\d{7,8}$");
    /** 보호자 번호는 집 전화일 수도 있으므로 0으로 시작하는 9~11자리를 받는다 */
    private static final Pattern ANY = Pattern.compile("^0\\d{8,10}$");

    private PhoneNumbers() {
    }

    public static String mobile(String input) {
        return normalize(input, MOBILE, ErrorCode.INVALID_PHONE);
    }

    /** 비어 있으면 null (선택 입력) */
    public static String optionalAny(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        return normalize(input, ANY, ErrorCode.INVALID_PHONE);
    }

    private static String normalize(String input, Pattern pattern, ErrorCode error) {
        if (input == null) {
            throw new BusinessException(error);
        }
        String digits = input.replaceAll("[\\s-]", "");
        if (!pattern.matcher(digits).matches()) {
            throw new BusinessException(error);
        }
        return digits;
    }
}
