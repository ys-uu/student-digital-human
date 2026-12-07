package com.edu.aitutor.module.dashboard.mq;

import com.edu.aitutor.framework.log.KafkaTraceSupport;
import com.edu.aitutor.framework.log.TraceContext;
import com.edu.aitutor.module.dashboard.repository.DashboardCacheRedisRepository;
import com.edu.aitutor.module.dashboard.websocket.DashboardWebSocketHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * 大屏刷新事件消费者。
 * 收到业务事件后：先让图表缓存失效，再立即向所有大屏连接推送一次。
 *
 * <p>通过消息头 {@code X-Trace-Id} 恢复生产端的 traceId；旧消息无 header 时生成新值。
 * Kafka 消费线程会复用，必须在 finally 清理 MDC。
 */
@Component
public class DashboardEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(DashboardEventConsumer.class);

    private final DashboardCacheRedisRepository dashboardCacheRedisRepository;
    private final DashboardWebSocketHandler webSocketHandler;

    public DashboardEventConsumer(DashboardCacheRedisRepository dashboardCacheRedisRepository,
                                  DashboardWebSocketHandler webSocketHandler) {
        this.dashboardCacheRedisRepository = dashboardCacheRedisRepository;
        this.webSocketHandler = webSocketHandler;
    }

    @KafkaListener(topics = DashboardKafkaConfig.TOPIC, groupId = DashboardKafkaConfig.GROUP_ID)
    public void onRefresh(String payload,
                          @Header(name = TraceContext.HEADER, required = false) String headerTraceId) {
        String traceId = KafkaTraceSupport.applyIncoming(headerTraceId);
        try {
            dashboardCacheRedisRepository.evictAllAnalyticsCache();
            webSocketHandler.pushNow();
            // 不打印完整 payload，只记录链路编号
            log.debug("收到大屏刷新事件并完成推送 traceId={}", traceId);
        } finally {
            TraceContext.clear();
        }
    }
}
