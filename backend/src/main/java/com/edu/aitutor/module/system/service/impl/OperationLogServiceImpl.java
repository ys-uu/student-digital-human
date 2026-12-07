package com.edu.aitutor.module.system.service.impl;

import com.edu.aitutor.common.PageResult;
import com.edu.aitutor.module.system.entity.SysOperationLog;
import com.edu.aitutor.module.system.mapper.OperationLogMapper;
import com.edu.aitutor.module.system.service.OperationLogService;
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

    /**
     * 使用日志专用线程池 logExecutor 异步落库；
     * 写库失败只记录技术日志，不向上抛出，避免日志故障反噬业务接口。
     */
    @Async("logExecutor")
    @Override
    public void saveAsync(SysOperationLog entity) {
        try {
            operationLogMapper.insert(entity);
        } catch (Exception e) {
            log.error("操作日志写入失败 title={}", entity.getTitle(), e);
        }
    }

    @Override
    public PageResult<SysOperationLog> page(String title, Integer businessType, String traceId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), 100);
        int offset = (safePage - 1) * safeSize;
        List<SysOperationLog> list = operationLogMapper.page(title, businessType, traceId, offset, safeSize);
        long total = operationLogMapper.count(title, businessType, traceId);
        return new PageResult<>(total, list);
    }
}
