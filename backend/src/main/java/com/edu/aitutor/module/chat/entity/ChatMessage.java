package com.edu.aitutor.module.chat.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话消息（chat_message 表）。
 *
 * <p>仅追加数据，不做物理修改，因此只有 create_time 没有 update_time。</p>
 */
@Data
public class ChatMessage {

    /** 主键 */
    private Long id;

    /** 关联 chat_session.id */
    private Long sessionId;

    /** 发送方：1 学生，2 数字人，3 系统 */
    private Integer senderRole;

    /** 消息类型：1 文本，2 语音，3 图片，4 文件 */
    private Integer msgType;

    /** 消息文本内容（语音为转写文本） */
    private String content;

    /** 语音 / 图片 / 文件 URL */
    private String mediaUrl;

    /** 语音时长（秒） */
    private Integer voiceDuration;

    /** 引用的知识库来源（JSON 文本） */
    private String citedSources;

    /** 引导阶段：1 思路，2 步骤，3 提示，4 总结 */
    private Integer guideStage;

    /** 学生反馈：0 未评价，1 有用，2 看不懂 */
    private Integer feedback;

    /** 数字人响应耗时（毫秒） */
    private Integer replyDurationMs;

    private LocalDateTime createTime;
}