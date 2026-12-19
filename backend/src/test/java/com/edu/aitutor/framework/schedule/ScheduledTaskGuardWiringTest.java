package com.edu.aitutor.framework.schedule;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 装配回归：本类有两个构造器（生产用带 {@code @Value}、单测用可控时钟），
 * 生产构造器必须标 {@code @Autowired}，否则 Spring 会去找无参构造，
 * 启动直接报「No default constructor found」——2026-12-10 实际踩过。
 */
class ScheduledTaskGuardWiringTest {

    @Test
    void springCanInstantiateGuardWithValueDefaults() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            // 不引 Spring Boot，手工注册占位符解析器，验证 ${job.backoff.*:默认值} 能取到默认值
            context.registerBean(PropertySourcesPlaceholderConfigurer.class);
            context.register(ScheduledTaskGuard.class);
            context.refresh();

            ScheduledTaskGuard guard = context.getBean(ScheduledTaskGuard.class);

            assertThat(guard).isNotNull();
            assertThat(guard.allow("任意任务")).isTrue();
            assertThat(guard.consecutiveFailures("任意任务")).isZero();
        }
    }
}
