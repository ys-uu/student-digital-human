package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

/**
 * 入库回调处理结果。
 */
@Data
public class IngestCallbackResultVO {

    private String documentId;

    private Integer ingestStatus;

    /** 当前有效切片数 */
    private Long chunkCount;

    /** 知识库当前文档数 */
    private Integer docCount;

    /** 是否为重复回调（幂等跳过，不重复写切片） */
    private Boolean duplicate;
}
