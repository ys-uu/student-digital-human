package com.edu.aitutor.module.knowledge.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识切片实体，对应 knowledge_chunk 表；向量本体在 Qdrant，本表以 vector_id 互引。
 */
@Data
public class KnowledgeChunk {

    private Long id;

    private Long documentId;

    private Long kpId;

    private Long courseId;

    /** 文档内切片序号，从 0 开始 */
    private Integer chunkIndex;

    private String content;

    private String contentSummary;

    private Integer sourcePage;

    private Integer tokenCount;

    /** Qdrant point UUID */
    private String vectorId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Integer isDeleted;
}
