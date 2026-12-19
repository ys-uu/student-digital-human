package com.edu.aitutor.module.knowledge.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库实体，对应 knowledge_base 表（v1.3_rag_increment.sql）。
 */
@Data
public class KnowledgeBase {

    /** 知识库 ID */
    private Long id;

    /** 知识库名称 */
    private String kbName;

    /** 描述 */
    private String description;

    /** 所有者 sys_user.id */
    private Long ownerId;

    /** 可见范围：1 私有，2 公共，3 课程 */
    private Integer visibility;

    /** 关联 course.id，仅课程库使用 */
    private Long courseId;

    /** 文档数量（冗余计数，由应用维护） */
    private Integer docCount;

    /** 状态：0 停用，1 正常 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 逻辑删除：0 未删，1 已删 */
    private Integer isDeleted;
}
