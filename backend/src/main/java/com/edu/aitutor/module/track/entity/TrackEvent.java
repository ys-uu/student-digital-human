package com.edu.aitutor.module.track.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 埋点原始事件流水（track_event 表）。
 * 这是埋点数据的唯一事实源：实时特征从 Redis 窗口读（快），
 * 离线画像从本表聚合（准），Redis 挂了不丢数据。
 */
@Data
public class TrackEvent {

    /** 主键 */
    private Long id;

    /** 用户ID，取自 JWT，不信任前端传值 */
    private Long userId;

    /** 事件类型：click / like / favorite / share / stay */
    private String eventType;

    /** 目标对象类型：course / homework / question */
    private String targetType;

    /** 目标对象ID */
    private Long targetId;

    /** 页面路径 */
    private String pagePath;

    /** 停留时长(ms)，仅 stay 事件使用 */
    private Integer stayMs;

    /** 客户端时间戳(ms)，用于校正上报延迟 */
    private Long clientTs;
    private String sessionId;

    /** 服务端接收时间 */
    private LocalDateTime createTime;
}
