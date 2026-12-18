package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

/**
 * 触发入库响应，对齐接口文档 17.4.2：{@code {taskId, estimatedSeconds}}。
 */
@Data
public class IngestTriggerVO {

    private String taskId;

    private Long estimatedSeconds;
}
