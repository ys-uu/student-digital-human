package com.edu.aitutor.module.system.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志（对应 sys_operation_log 表），追加型，不做修改。
 */
@Data
public class SysOperationLog {

    private Long id;

    /** 操作标题 */
    private String title;

    /** 业务类型：1新增 2修改 3删除 4导出 5其他 */
    private Integer businessType;

    private String requestUrl;

    private String requestMethod;

    /** 链路ID，与响应头 X-Trace-Id 对齐，历史记录可能为空 */
    private String traceId;

    /** 请求参数 JSON */
    private String requestParam;

    /** 操作人 ID，未登录场景为空 */
    private Long userId;

    private String ip;

    /** 操作结果：0异常 1正常 */
    private Integer status;

    private String errorMsg;

    /** 耗时（毫秒） */
    private Long costTime;

    private LocalDateTime createTime;
}
