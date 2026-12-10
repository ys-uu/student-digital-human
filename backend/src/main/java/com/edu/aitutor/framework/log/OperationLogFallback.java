package com.edu.aitutor.framework.log;

import com.edu.aitutor.module.audit.entity.SysOperationLog;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 审计日志兜底落盘：线程池拒绝或数据库写入失败时，把记录以 NDJSON 追加到本地文件。
 *
 * <p>为什么需要它：操作日志是审计证据，队列丢弃或写库失败导致的丢失不可接受。
 * 兜底文件不保证实时可查，但保证记录没消失，可人工补录或事后核对。
 *
 * <p>文件位置与运行日志同目录（logging.file.path/operation-log-fallback.log），
 * 不走 logback，避免日志系统本身故障时一起失效。
 */
@Slf4j
@Component
public class OperationLogFallback {

    private static final Object WRITE_LOCK = new Object();
    private static final String FILE_NAME = "operation-log-fallback.log";

    private final ObjectMapper objectMapper;

    @Value("${logging.file.path:./logs}")
    private String logPath;

    public OperationLogFallback(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 追加一条审计记录；自身失败只再打一条 error，绝不向业务抛异常 */
    public void append(SysOperationLog entity) {
        if (entity == null) {
            return;
        }
        try {
            Path dir = Path.of(logPath).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            Path file = dir.resolve(FILE_NAME);
            String line = objectMapper.writeValueAsString(entity) + System.lineSeparator();
            synchronized (WRITE_LOCK) {
                Files.writeString(file, line, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            log.error("操作日志已写入兜底文件，需人工补录 title={} traceId={}",
                    entity.getTitle(), entity.getTraceId());
        } catch (Exception e) {
            log.error("操作日志兜底写入失败，该条审计记录已丢失 title={} traceId={}",
                    entity.getTitle(), entity.getTraceId(), e);
        }
    }
}
