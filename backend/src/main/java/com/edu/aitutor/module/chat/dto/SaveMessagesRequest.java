package com.edu.aitutor.module.chat.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 17.6.2 消息落库请求（Python → Java）。
 *
 * <p>一次调用写入：学生消息 + 数字人消息两条 chat_message、更新会话计数、写一条 ai_usage_log。</p>
 */
@Data
public class SaveMessagesRequest {

    /** 会话 ID */
    @NotNull(message = "sessionId 不能为空")
    private String sessionId;

    /** 学生消息 */
    @Valid
    @NotNull(message = "userMessage 不能为空")
    private UserMessage userMessage;

    /** 数字人消息 */
    @Valid
    @NotNull(message = "assistantMessage 不能为空")
    private AssistantMessage assistantMessage;

    /** 模型用量 */
    @Valid
    @NotNull(message = "usage 不能为空")
    private Usage usage;

    /** 客户端幂等 ID：同一条消息重试不应重复写入 */
    private String clientMsgId;

    @Data
    public static class UserMessage {
        private String content;
        private Integer msgType;
        private String mediaUrl;
    }

    @Data
    public static class AssistantMessage {
        private String content;
        /** 引用来源列表，可为空数组 */
        private Object citedSources;
        private Integer replyDurationMs;
        private Integer guideStage;
    }

    @Data
    public static class Usage {
        private String modelName;
        private Integer promptTokens;
        private Integer completionTokens;
        private Integer totalTokens;
        /** 1 成功，0 失败 */
        private Integer status;
        private String failReason;
    }
}