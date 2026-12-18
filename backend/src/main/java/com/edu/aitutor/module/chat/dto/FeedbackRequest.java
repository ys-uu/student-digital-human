package com.edu.aitutor.module.chat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 6.5 消息反馈请求。
 */
@Data
public class FeedbackRequest {

    /** 1 有用，2 没用 */
    @NotNull(message = "feedback 不能为空")
    @Min(value = 1, message = "feedback 取值 1 或 2")
    @Max(value = 2, message = "feedback 取值 1 或 2")
    private Integer feedback;

    /** 反馈原因（可选） */
    private String reason;
}