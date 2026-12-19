package com.edu.aitutor.module.homework.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
final class HomeworkRules {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final BigDecimal TOLERANCE = new BigDecimal("0.000001");
    private static final Set<String> TRUE = Set.of("true", "t", "1", "对", "正确", "√");
    private static final Set<String> FALSE = Set.of("false", "f", "0", "错", "错误", "×");

    private HomeworkRules() {}

    static LocalDateTime now() {
        return LocalDateTime.now(ZONE).withNano(0);
    }

    static OffsetDateTime atZone(LocalDateTime value) {
        return value == null ? null : value.atZone(ZONE).toOffsetDateTime();
    }

    static LocalDateTime local(OffsetDateTime value) {
        return value.atZoneSameInstant(ZONE).toLocalDateTime().withNano(0);
    }

    static String id(Long value) {
        return value == null ? null : value.toString();
    }

    static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.PARAM_ERROR, message);
    }

    static BusinessException notFound(String message) {
        return new BusinessException(ErrorCode.NOT_FOUND, message);
    }

    static BusinessException forbidden(String message) {
        return new BusinessException(ErrorCode.NO_PERMISSION, message);
    }

    static boolean matches(int type, String expected, String given) {
        String value = normalized(given);
        if (value.isEmpty()) return false;
        String standard = normalized(expected);
        return switch (type) {
            case 1 -> value.equals(standard);
            case 2 -> letters(standard).equals(letters(value)) && !letters(value).isEmpty();
            case 3 -> truth(standard).equals(truth(value));
            case 4 -> Arrays.stream(standard.split("[|；;]"))
                    .anyMatch(alternative -> sameFill(alternative, value));
            default -> false;
        };
    }

    static Set<String> letters(String raw) {
        String clean = normalized(raw).replaceAll("[,，、;；]", "");
        if (!clean.matches("[a-z]+")) return Set.of();
        return clean.chars().mapToObj(c -> Character.toString((char) c).toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    static String truth(String raw) {
        String clean = normalized(raw);
        if (TRUE.contains(clean)) return "true";
        if (FALSE.contains(clean)) return "false";
        return clean;
    }

    private static boolean sameFill(String expected, String actual) {
        if (expected.equals(actual)) return true;
        try {
            BigDecimal first = new BigDecimal(expected);
            BigDecimal second = new BigDecimal(actual);
            if (Math.abs((long) first.scale()) > 1000 || Math.abs((long) second.scale()) > 1000) return false;
            return first.subtract(second).abs().compareTo(TOLERANCE) <= 0;
        } catch (NumberFormatException exception) {
            log.debug("填空题数值比较未匹配 reason=答案无法按数值解析");
            return false;
        }
    }

    private static String normalized(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", "");
    }
}
