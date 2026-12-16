package com.edu.aitutor.module.chat.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 数字人配置（avatar_config 表）。
 *
 * <p>user_id 为 0 表示系统默认模板；学生可在此基础上个性化形象、音色、语气与语速。</p>
 */
@Data
public class AvatarConfig {

    /** 主键 */
    private Long id;

    /** 所属学生 user_id，0 为系统默认模板 */
    private Long userId;

    /** 配置名称 */
    private String configName;

    /** 形象风格：1 学识型，2 活泼型，3 沉稳型 */
    private Integer avatarStyle;

    /** 数字人形象资源 URL */
    private String avatarImageUrl;

    /** TTS 音色 ID */
    private String voiceId;

    /** 语气风格：1 温和，2 幽默，3 严谨 */
    private Integer toneStyle;

    /** 语速倍率（0.50～2.00） */
    private BigDecimal speechRate;

    /** 动作库与触发条件配置（JSON 文本） */
    private String actionConfig;

    /** 学科风格 */
    private String subjectStyle;

    /** 是否为该学生默认配置：0 否，1 是 */
    private Integer isDefault;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}