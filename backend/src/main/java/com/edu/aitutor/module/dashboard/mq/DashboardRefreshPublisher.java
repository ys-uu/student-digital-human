package com.edu.aitutor.module.dashboard.mq;

import com.edu.aitutor.framework.log.KafkaTraceSupport;
import com.edu.aitutor.framework.log.TraceContext;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 大屏刷新事件发布器：业务动作（提醒生成、作业发布等）写库成功后调用，
 * 向 {@link DashboardKafkaConfig#TOPIC} 投递一条刷新事件，
 * 大屏消费者收到后失效 Redis 缓存并立即触发 WebSocket 推送。
 *
 * <p>发送失败只告警不抛出，业务结果不受影响，大屏由定时推送兜底。</p>
 */
@Component
public class DashboardRefreshPublisher {

    private static final Logger log = LoggerFactory.getLogger(DashboardRefreshPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public DashboardRefreshPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                     ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 发布一条大屏刷新事件，extra 中的字段并入 payload 一并投递。
     *
     * @param event 事件名（如 reminder.generated）
     * @param extra 附加字段，可为 null
     */
    public void publish(String event, Map<String, Object> extra) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("event", event);
            if (extra != null && !extra.isEmpty()) {
                payload.putAll(extra);
            }
            String value = objectMapper.writeValueAsString(payload);
            ProducerRecord<String, String> record =
                    new ProducerRecord<>(DashboardKafkaConfig.TOPIC, value);
            KafkaTraceSupport.attachTrace(record, TraceContext.get());
            kafkaTemplate.send(record);
            log.info("已发送大屏刷新事件 event={} traceId={}", event, TraceContext.get());
        } catch (Exception e) {
            // 发送失败不影响业务结果，大屏由定时推送兜底
            log.warn("大屏刷新事件发送失败 event={}，大屏由定时推送兜底", event, e);
        }
    }
}
