package com.edu.aitutor.module.knowledge.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档实体，对应 knowledge_document 表（含 v1.3 扩列 kb_id / file_id / ingest_status / ingest_error）。
 * 注意 audit_status（人工审核）与 ingest_status（RAG 入库）是两个独立状态。
 */
@Data
public class KnowledgeDocument {

    private Long id;

    /** 关联课程，课程库文档有值，私有/公共库可空 */
    private Long courseId;

    private Long chapterId;

    /** 关联 knowledge_base.id */
    private Long kbId;

    /** 文档名称 */
    private String docName;

    /** 类型：1 教材，2 课件，3 题库，4 真题，5 教师补充 */
    private Integer docType;

    /** 原始文件对象 key（兼容字段，存 MinIO objectKey） */
    private String fileUrl;

    /** 关联 file_record.id */
    private Long fileId;

    /** 文件类型：pdf / docx / txt / md / ppt / pptx 等 */
    private String fileType;

    /** 文件大小（字节） */
    private Long fileSize;

    private Integer pageCount;

    private Long uploaderId;

    private String versionNo;

    /** 审核状态：0 待审核，1 通过，2 驳回 */
    private Integer auditStatus;

    /** RAG 入库状态：0 待处理，1 处理中，2 成功，3 失败 */
    private Integer ingestStatus;

    /** 入库失败原因 */
    private String ingestError;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Integer isDeleted;
}
