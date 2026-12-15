package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文档详情：在列表字段基础上补充切片数量与来源文件信息。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DocumentDetailVO extends DocumentVO {

    /** 当前有效切片数 */
    private Long chunkCount;

    /** 来源文件原始名称 */
    private String fileName;

    /** 来源文件桶名 */
    private String bucketName;

    /** 来源文件对象 key */
    private String objectKey;
}
