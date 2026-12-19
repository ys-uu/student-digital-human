package com.edu.aitutor.module.chat.dto;

import lombok.Data;

import java.util.List;

/**
 * 17.6.1 拉取会话上下文响应。
 *
 * <p>字段名对齐接口文档（驼峰），ID 统一用字符串避免前端精度丢失。</p>
 */
@Data
public class ChatContextVO {

    /** 会话归属的学生 user_id */
    private String userId;

    /** 绑定知识库 ID，可为 null（一期不做 RAG） */
    private String kbId;

    /** 场景 1～5 */
    private Integer sceneType;

    /** 历史消息（时间正序） */
    private List<MessageItem> messages;

    @Data
    public static class MessageItem {
        /** 1 学生，2 数字人，3 系统 */
        private Integer senderRole;
        /** 1 文本 2 语音 3 图片 4 文件 */
        private Integer msgType;
        /** 文本内容 */
        private String content;
        /** 媒体 URL */
        private String mediaUrl;
    }
}