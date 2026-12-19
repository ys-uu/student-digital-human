package com.edu.aitutor.module.dashboard.mq;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 数据大屏 Kafka 主题配置。
 * <p>
 * 业务动作（如教师布置作业）写库成功后向该主题投递一条刷新事件，
 * 大屏消费者收到后失效 Redis 缓存并立即触发 WebSocket 推送。
 */
@Configuration
public class DashboardKafkaConfig {

    /** 大屏刷新主题 */
    public static final String TOPIC = "dashboard.refresh";

    /** 消费组：大屏实时推送服务 */
    public static final String GROUP_ID = "dashboard-group";

    /**
     * 声明大屏刷新主题：单分区、单副本，匹配单节点部署与单消费者场景。
     * 主题已存在时该 Bean 不会重复创建。
     */
    @Bean
    public NewTopic dashboardRefreshTopic() {
        return TopicBuilder.name(TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }
}
