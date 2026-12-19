package com.edu.aitutor.module.knowledge.vo;

import lombok.Data;

/**
 * 知识库访问校验响应，对齐接口文档 17.6.3：{@code {allowed, visibility}}。
 */
@Data
public class KbAccessVO {

    private Boolean allowed;

    /** 可见范围 1/2/3；知识库不存在时为 null */
    private Integer visibility;
}
