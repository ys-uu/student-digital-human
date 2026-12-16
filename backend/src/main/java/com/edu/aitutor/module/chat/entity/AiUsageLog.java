package com.edu.aitutor.module.chat.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 调用用量日志（ai_usage_log 表）。
 *
 * <p>仅追加审计数据，用于成本分析、配额核对与故障排查。</p>
 */
@Data
public class AiUsageLog {

    /** 主键 */
    private Long id;

    /** 调用用户 sys_user.id */
    private Long userId;

    /** 关联 chat_session.id（不建物理外键） */
    private Long sessionId;

    /** 关联 knowledge_base.id（不建物理外键） */
    private Long kbId;

    /** 模型名称 */
    private String modelName;

    /** 场景：1 自由答疑，2 拍照搜题，3 作业辅导，4 课堂追问，5 备考 */
    private Integer sceneType;

    /** 输入 token 数 */
    private Integer promptTokens;

    /** 输出 token 数 */
    private Integer completionTokens;

    /** 总 token 数 */
    private Integer totalTokens;

    /** 响应耗时（毫秒） */
    private Integer durationMs;

    /** 调用结果：0 失败，1 成功 */
    private Integer status;

    /** 失败原因（状态=0 时填写） */
    private String failReason;

    private LocalDateTime createTime;
}