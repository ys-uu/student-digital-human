package com.edu.aitutor.framework.log;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输出侧脱敏 converter 的正则兜底测试。
 */
class LogMaskingConverterTest {

    @Test
    void mask_phone_keepsHeadAndTail() {
        assertEquals("用户手机号 138****5678 已记录",
                LogMaskingConverter.mask("用户手机号 13812345678 已记录"));
    }

    @Test
    void mask_phone_notMatchedInsideLongDigits() {
        // 20 位长数字串：既不是 11 位手机号，也不是 18 位身份证，应原样保留
        String raw = "订单号 13812345678901234567";
        assertEquals(raw, LogMaskingConverter.mask(raw));
    }

    @Test
    void mask_idCard_keepsFirst6AndLast4() {
        assertEquals("身份证 510104********1234 已脱敏",
                LogMaskingConverter.mask("身份证 510104199901011234 已脱敏"));
    }

    @Test
    void mask_idCard_supportsLowerX() {
        String result = LogMaskingConverter.mask("证件号 11010119900101001x");
        assertTrue(result.contains("110101********001x"));
    }

    @Test
    void mask_password_plainTextForm() {
        assertEquals("登录参数 password=***",
                LogMaskingConverter.mask("登录参数 password=abc123456"));
    }

    @Test
    void mask_password_jsonFormKeepsQuotes() {
        String raw = "{\"userName\":\"tom\",\"password\":\"secret-pwd\"}";
        String result = LogMaskingConverter.mask(raw);
        assertTrue(result.contains("\"password\":\"***\""));
        assertFalse(result.contains("secret-pwd"));
    }

    @Test
    void mask_token_colonForm() {
        assertEquals("header token: ***",
                LogMaskingConverter.mask("header token: eyJhbGciOiJIUzI1NiJ9"));
    }

    @Test
    void mask_authorization_caseInsensitive() {
        String result = LogMaskingConverter.mask("Authorization: Bearer abc.def.ghi");
        assertTrue(result.startsWith("Authorization: ***"));
        assertFalse(result.contains("Bearer"));
    }

    @Test
    void mask_normalText_unchanged() {
        String raw = "课程搜索正常完成，命中 12 条，耗时 35ms";
        assertEquals(raw, LogMaskingConverter.mask(raw));
    }

    @Test
    void mask_nullAndEmpty() {
        assertEquals(null, LogMaskingConverter.mask(null));
        assertEquals("", LogMaskingConverter.mask(""));
    }
}
