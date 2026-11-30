package com.edu.aitutor.module.reminder.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知（notification 表）。
 * 由定时任务/业务事件生成，学生在通知中心查看；在线用户可经 WebSocket 实时推送。
 */
@Data
public class Notification {

    /** 主键 */
    private Long id;

    /** 接收人 user_id */
    private Long userId;

    /** 业务类型：1 作业截止，2 复习提醒，3 疲劳提醒，4 学情预警，5 系统通知 */
    private Integer bizType;

    /** 关联业务记录ID（作业ID / 提醒ID等），唯一键幂等兜底 */
    private Long bizId;

    /** 通知标题 */
    private String title;

    /** 通知内容 */
    private String content;

    /** 发送渠道：1 站内，2 移动推送，3 短信 */
    private Integer sendChannel;

    /** 阅读状态：0 未读，1 已读 */
    private Integer readStatus;

    /** 发送时间 */
    private LocalDateTime sendAt;

    /** 阅读时间 */
    private LocalDateTime readAt;

    /** 记录生成时间（仅追加，不修改） */
    private LocalDateTime createTime;
}
