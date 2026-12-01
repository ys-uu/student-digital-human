package com.edu.aitutor;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 应用启动类。
 *
 * <p>{@code @EnableScheduling} 已迁移到 {@code framework/config/SchedulingConfig}：
 * 调度开关、线程池与任务配置统一由一个配置类承载，启动类只保留应用装配职责。
 */
@SpringBootApplication
public class AitutorApplication {
	public static void main(String[] args) {
		SpringApplication.run(AitutorApplication.class, args);
	}
}