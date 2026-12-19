package com.edu.aitutor.module.track.vo;

import lombok.Data;

/**
 * 用户实时特征快照（近 1h / 24h 窗口）。
 * 演示时页面上点几下 → 刷新本接口 → 数值立刻变化。
 */
@Data
public class FeatureVO {

    /** 近 1 小时点击数 */
    private long clickCount1h;

    /** 近 24 小时点击数 */
    private long clickCount24h;

    /** 近 24 小时点赞数 */
    private long likeCount24h;

    private long favoriteCount24h;
    private long shareCount24h;
    private long stayCount24h;
    private long totalStayMs24h;

    /** 近 24 小时点赞率 = like / click（click 为 0 时为 0） */
    private double likeRate24h;

    /** 近 24 小时平均停留时长(ms) */
    private double avgStayMs24h;

    /** 活跃度：HIGH / MID / LOW（基于近 24h 事件总数实时分档） */
    private String activeLevel;
}
