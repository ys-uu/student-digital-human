package com.edu.aitutor.framework.log.annotation;

import lombok.Getter;

/**
 * 业务操作类型，编码与 sys_operation_log.business_type 对齐。
 */
@Getter
public enum BusinessType {

    INSERT(1, "新增"),
    UPDATE(2, "修改"),
    DELETE(3, "删除"),
    EXPORT(4, "导出"),
    OTHER(5, "其他");

    private final int code;
    private final String label;

    BusinessType(int code, String label) {
        this.code = code;
        this.label = label;
    }
}
