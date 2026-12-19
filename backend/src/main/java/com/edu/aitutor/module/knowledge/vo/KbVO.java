package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识库视图对象；ID 字段统一用字符串返回，避免前端大整数精度丢失。
 */
@Data
public class KbVO {

    private String id;
    private String kbName;
    private String description;
    private String ownerId;
    /** 1 私有库，2 公共库，3 课程库 */
    private Integer visibility;
    private String courseId;
    private Integer docCount;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
