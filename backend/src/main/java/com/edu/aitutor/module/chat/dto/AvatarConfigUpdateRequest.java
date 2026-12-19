package com.edu.aitutor.module.chat.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 5.2 更新数字人配置请求（字段全部可选，只覆盖传入的部分）。
 */
@Data
public class AvatarConfigUpdateRequest {

    /** 配置名 */
    private String configName;

    /** 形象风格：1 学识型，2 活泼型，3 沉稳型 */
    @Min(value = 1, message = "avatarStyle 取值 1～3")
    @Max(value = 3, message = "avatarStyle 取值 1～3")
    private Integer avatarStyle;

    /** 自定义形象资源 URL */
    private String avatarImageUrl;

    /** TTS 音色 ID */
    private String voiceId;

    /** 语气：1 温和，2 幽默，3 严谨 */
    @Min(value = 1, message = "toneStyle 取值 1～3")
    @Max(value = 3, message = "toneStyle 取值 1～3")
    private Integer toneStyle;

    /** 语速 0.50～2.00 */
    @DecimalMin(value = "0.50", message = "speechRate 取值 0.50～2.00")
    @DecimalMax(value = "2.00", message = "speechRate 取值 0.50～2.00")
    private BigDecimal speechRate;

    /** 动作与触发配置 */
    private Map<String, Object> actionConfig;

    /** 学科风格 */
    private String subjectStyle;
}