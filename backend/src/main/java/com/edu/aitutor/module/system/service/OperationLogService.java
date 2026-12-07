package com.edu.aitutor.module.system.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.system.entity.SysOperationLog;

/**
 * 操作日志：异步落库与分页查询。
 */
public interface OperationLogService {

    /** 异步写入，日志失败不得影响主业务 */
    void saveAsync(SysOperationLog log);

    /** 分页查询：支持按 traceId 精确过滤 */
    PageResult<SysOperationLog> page(String title, Integer businessType, String traceId, int page, int size);
}
