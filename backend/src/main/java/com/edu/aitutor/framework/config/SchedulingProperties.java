package com.edu.aitutor.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 定时任务调度配置，绑定 {@code aitutor.scheduling.*}。
 *
 * <p>设计要点：
 * <ul>
 *   <li>所有字段都给默认值，缺失配置时仍能正常启动；</li>
 *   <li>正式取值以 YAML 为准（{@code application-dev.example.yaml} 提供公共模板，
 *       本地 {@code application-dev.yaml} 覆盖）；</li>
 *   <li>与模块相关的任务配置放在嵌套类中，后续新增任务只需扩展嵌套结构。</li>
 * </ul>
 *
 * <p>当前承载的任务：私信模块的半开连接清理。
 */
@Data
@ConfigurationProperties(prefix = "aitutor.scheduling")
public class SchedulingProperties {

    /** 总调度开关：关闭后整个 {@code @EnableScheduling} 都不生效。 */
    private boolean enabled = true;

    /** 调度线程池大小；默认 Spring 为单线程，慢任务会阻塞其他任务。 */
    private int poolSize = 2;

    /** 调度线程名前缀，便于在日志与线程转储中定位定时任务线程。 */
    private String threadNamePrefix = "aitutor-schedule-";

    /** 应用关闭时等待调度线程结束的秒数。 */
    private int awaitTerminationSeconds = 10;

    /** 私信模块任务配置。 */
    private PrivateChat privateChat = new PrivateChat();

    @Data
    public static class PrivateChat {

        /** 半开连接清理任务配置。 */
        private StaleSessionCleanup staleSessionCleanup = new StaleSessionCleanup();
    }

    /**
     * 私信半开连接清理任务。
     *
     * <p>采用 {@code fixedDelay}：上一轮清理结束后再等待配置间隔，
     * 避免上一轮未结束下一轮并发进入、重复处理同一批连接。
     */
    @Data
    public static class StaleSessionCleanup {

        /** 单任务开关：可只关闭该任务而保留其它定时任务。 */
        private boolean enabled = true;

        /** 应用启动后首次执行的延迟（毫秒），默认 5 秒，避开启动阶段的初始化抖动。 */
        private long initialDelay = 5000L;

        /** 上一轮结束后的等待间隔（毫秒），默认 15 秒。 */
        private long fixedDelay = 15000L;
    }
}