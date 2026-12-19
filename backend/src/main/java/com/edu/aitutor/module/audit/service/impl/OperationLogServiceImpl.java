package com.edu.aitutor.module.audit.service.impl;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.framework.log.OperationLogFallback;
import com.edu.aitutor.module.audit.dto.OperationLogQuery;
import com.edu.aitutor.module.audit.entity.SysOperationLog;
import com.edu.aitutor.module.audit.mapper.OperationLogMapper;
import com.edu.aitutor.module.audit.service.OperationLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class OperationLogServiceImpl implements OperationLogService {

    @Resource
    private OperationLogMapper operationLogMapper;
    @Resource
    private OperationLogFallback operationLogFallback;

    /**
     * 使用日志专用线程池 logExecutor 异步落库；
     * 写库失败时转兜底文件，不向上抛出，避免日志故障反噬业务接口。
     */
    @Async("logExecutor")
    @Override
    public void saveAsync(SysOperationLog entity) {
        try {
            operationLogMapper.insert(entity);
        } catch (Exception e) {
            log.error("操作日志写入失败，转兜底文件 title={} traceId={}",
                    entity.getTitle(), entity.getTraceId(), e);
            operationLogFallback.append(entity);
        }
    }

    @Override
    public PageResult<SysOperationLog> page(OperationLogQuery query) {
        int safePage = query.safePage();
        int safeSize = query.safeSize();
        int offset = (safePage - 1) * safeSize;
        List<SysOperationLog> list = operationLogMapper.page(
                query.title(), query.businessType(), query.traceId(), query.userId(),
                query.operatorAccount(), query.status(), query.ip(), query.from(), query.to(),
                offset, safeSize);
        long total = operationLogMapper.count(
                query.title(), query.businessType(), query.traceId(), query.userId(),
                query.operatorAccount(), query.status(), query.ip(), query.from(), query.to());
        return new PageResult<>(total, list);
    }
}
