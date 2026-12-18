package com.edu.aitutor.module.dashboard.mq;

import com.edu.aitutor.framework.log.KafkaTraceSupport;
import com.edu.aitutor.framework.log.TraceContext;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 大屏刷新事件发布器。
 * <p>
 * 业务动作写库成功后向 {@link DashboardKafkaConfig#TOPIC} 投递一条事件，
 * 消息体在原有 {@code event} 字段基础上可附加业务字段；消费者只依赖 topic，
 * 新增 eventType 不影响既有事件与消费者逻辑。
 * <p>
 * 处于事务中时自动延迟到提交后发送，避免消费者读到未提交数据；发送失败只记录
 * 警告，由大屏 10 秒定时推送兜底，不阻断业务主流程。
 */
@Component
public class DashboardRefreshPublisher {

    private static final Logger log = LoggerFactory.getLogger(DashboardRefreshPublisher.class);

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public DashboardRefreshPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * 发布一条大屏刷新事件。
     *
     * @param eventType 事件类型，如 task.finished / reminder.generated
     * @param extra     附加字段，可为空
     */
    public void publish(String eventType, Map<String, Object> extra) {
        String traceId = TraceContext.get();
        Runnable send = () -> send(eventType, extra, traceId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private void send(String eventType, Map<String, Object> extra, String traceId) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("event", eventType);
            if (extra != null) {
                payload.putAll(extra);
            }
            ProducerRecord<String, String> record = new ProducerRecord<>(
                    DashboardKafkaConfig.TOPIC, objectMapper.writeValueAsString(payload));
            KafkaTraceSupport.attachTrace(record, traceId);
            kafkaTemplate.send(record);
        } catch (Exception e) {
            // 发送失败不影响业务结果，大屏由定时推送兜底
            log.warn("大屏刷新事件发送失败 event={}，交由定时推送兜底", eventType, e);
        }
    }
}
