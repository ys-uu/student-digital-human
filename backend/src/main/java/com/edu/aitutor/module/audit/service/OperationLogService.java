package com.edu.aitutor.module.audit.service;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.audit.dto.OperationLogQuery;
import com.edu.aitutor.module.audit.entity.SysOperationLog;

/**
 * 操作日志：异步落库与分页查询。
 */
public interface OperationLogService {

    /** 异步写入，日志失败不得影响主业务 */
    void saveAsync(SysOperationLog log);

    /** 分页查询：标题、类型、traceId、操作人、结果、IP、时间范围 */
    PageResult<SysOperationLog> page(OperationLogQuery query);
}
