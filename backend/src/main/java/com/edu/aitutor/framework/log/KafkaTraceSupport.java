package com.edu.aitutor.framework.log;

import org.apache.kafka.clients.producer.ProducerRecord;

import java.nio.charset.StandardCharsets;

/**
 * Kafka 链路透传工具：生产端写入 traceId 消息头，消费端读取并恢复 MDC。
 *
 * <p>所有 Kafka 收发点统一走本类，避免每个生产/消费点重复编写 header 逻辑，也保证
 * 头名称与 {@link TraceContext#HEADER} 一致。消息头只承载 traceId，不放入其它上下文。
 */
public final class KafkaTraceSupport {

    private KafkaTraceSupport() {
    }

    /**
     * 生产端：把 traceId 写入消息头。
     *
     * <p>应在请求线程提前取好 traceId 再传入（事务回调可能发生在不同线程）；
     * 传入为空时生成新值，保证消息一定带得有链路编号。
     */
    public static <K, V> ProducerRecord<K, V> attachTrace(ProducerRecord<K, V> record, String traceId) {
        String id = (traceId == null || traceId.isBlank()) ? TraceContext.generate() : traceId;
        record.headers().add(TraceContext.HEADER, id.getBytes(StandardCharsets.UTF_8));
        return record;
    }

    /**
     * 消费端：根据消息头恢复 MDC。header 缺失（旧消息）时生成新 traceId，兼容历史数据。
     * 返回最终生效的 traceId，便于日志记录。调用方必须在 {@code finally} 中
     * {@link TraceContext#clear()}。
     */
    public static String applyIncoming(String headerTraceId) {
        String id = (headerTraceId == null || headerTraceId.isBlank())
                ? TraceContext.generate() : headerTraceId;
        TraceContext.set(id);
        return id;
    }
}
