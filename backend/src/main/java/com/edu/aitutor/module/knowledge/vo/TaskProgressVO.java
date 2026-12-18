package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通用任务进度响应，对齐接口文档 4.9：{@code {status, progress, msg}}。
 */
@Data
public class TaskProgressVO {

    private String taskId;

    /** 0 待处理，1 处理中，2 成功，3 失败 */
    private Integer status;

    /** 0~100 */
    private Integer progress;

    private String msg;

    private String documentId;

    private String kbId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
