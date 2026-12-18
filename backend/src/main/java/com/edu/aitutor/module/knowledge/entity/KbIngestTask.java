package com.edu.aitutor.module.knowledge.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档入库任务，对应 kb_ingest_task 表（v2.7_kb_ingest_task.sql）。
 * status 口径对齐接口文档 4.9：0 待处理，1 处理中，2 成功，3 失败。
 */
@Data
public class KbIngestTask {

    private Long id;

    /** 返回给前端的 task_id */
    private String taskNo;

    private Long documentId;

    private Long kbId;

    /** 触发人 sys_user.id，用于任务归属校验 */
    private Long userId;

    private Integer status;

    /** 0~100 */
    private Integer progress;

    private String msg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
