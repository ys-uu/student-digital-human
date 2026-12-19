package com.edu.aitutor.module.portrait.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户画像标签实体：user_portrait_tag 表，每个用户一行，由 UserPortraitJob 每日聚合 upsert 写入。
 */
@Data
public class UserPortraitTag {

    private Long id;

    private Long userId;

    /** 活跃档位：LOW / MID / HIGH */
    private String activeLevel;

    /** 偏好类型：like / favorite / share / viewer */
    private String prefType;

    /** 近窗口平均停留时长(ms) */
    private Long avgStayMs;

    /** 近窗口总事件数 */
    private Integer totalEvents;

    private Integer clickCount;

    private Integer likeCount;

    private Integer favoriteCount;

    private Integer shareCount;

    /** 统计窗口截止日期 */
    private LocalDate statDate;

    /** 聚合窗口天数 */
    private Integer windowDays;

    private LocalDateTime updateTime;
}
