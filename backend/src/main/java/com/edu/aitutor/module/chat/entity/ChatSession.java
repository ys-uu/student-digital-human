package com.edu.aitutor.module.chat.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对话会话（chat_session 表）。
 *
 * <p>由学生创建，Python AI 服务在 17.5.1 流式对话前读取上下文，并据此校验会话归属。</p>
 */
@Data
public class ChatSession {

    /** 主键 */
    private Long id;

    /** 会话编号（UUID），唯一 */
    private String sessionNo;

    /** 学生 user_id */
    private Long userId;

    /** 关联 course.id，可空 */
    private Long courseId;

    /** 关联 knowledge_point.id，可空 */
    private Long kpId;

    /** 挂载的知识库 knowledge_base.id，可空（为空时 AI 走通用问答，不检索） */
    private Long kbId;

    /** 场景：1 自由答疑，2 拍照搜题，3 作业辅导，4 课堂追问，5 备考 */
    private Integer sceneType;

    /** 会话标题 */
    private String title;

    /** 状态：0 已结束，1 进行中 */
    private Integer status;

    /** 会话消息条数 */
    private Integer messageCount;

    /** 最近一条消息时间 */
    private LocalDateTime lastMessageAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除标记：0 未删除，1 已删除 */
    private Integer isDeleted;
}