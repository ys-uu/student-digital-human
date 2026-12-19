package com.edu.aitutor.module.chat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 6.1 创建会话请求。
 */
@Data
public class ChatSessionCreateRequest {

    /**
     * 课程 ID（可选）。
     *
     * <p>不传时创建通用问答会话，不绑定任何课程，也不检索知识库。
     * 这样学生即使还没选课，也能直接和数字人对话。</p>
     */
    private Long courseId;

    /** 知识点 ID（导学 / 答疑场景使用） */
    private Long kpId;

    /** 兼容旧客户端，服务端忽略该值并按正式课程及当前用户解析知识库。 */
    private Long kbId;

    /** 场景：1 课前预习，2 课中伴学，3 作业辅导，4 课后复习，5 日常陪伴 */
    @NotNull(message = "sceneType 不能为空")
    @Min(value = 1, message = "sceneType 取值 1～5")
    @Max(value = 5, message = "sceneType 取值 1～5")
    private Integer sceneType;

    /** 会话标题，留空自动生成 */
    private String title;
}