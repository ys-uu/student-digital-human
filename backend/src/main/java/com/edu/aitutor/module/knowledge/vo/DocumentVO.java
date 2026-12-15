package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库文档视图对象（列表与挂载返回）。
 */
@Data
public class DocumentVO {

    private String id;
    private String kbId;
    private String fileId;
    private String docName;
    private Integer docType;
    private String fileType;
    private Long fileSize;
    private String chapterId;
    private String uploaderId;
    private Integer auditStatus;
    /** RAG 入库状态：0 待处理，1 处理中，2 成功，3 失败 */
    private Integer ingestStatus;
    private String ingestError;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
