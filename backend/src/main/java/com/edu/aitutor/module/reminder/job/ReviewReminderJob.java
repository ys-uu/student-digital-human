package com.edu.aitutor.module.reminder.job;

import com.edu.aitutor.module.reminder.service.ReminderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 学习提醒定时任务。
 *
 * <p>两个调度：
 * <ul>
 *   <li>scanDueReminders：每 N 分钟扫描到期复习提醒 → 生成通知 → 在线用户 WS 推送</li>
 *   <li>dailyInit：每天 00:05 激活当天开始的学习计划</li>
 * </ul>
 * 周期均外置到 application-dev.yaml，演示时可临时调小。</p>
 */
@Slf4j
@Component
public class ReviewReminderJob {

    @Resource
    private ReminderService reminderService;

    /** 扫描到期提醒，默认每 5 分钟一次 */
    @Scheduled(fixedDelayString = "${job.reminder.scan.fixed-delay-ms:300000}")
    public void scanDueReminders() {
        long start = System.currentTimeMillis();
        try {
            int generated = reminderService.scanDue();
            log.info("[提醒扫描任务] 完成，新生成通知 {} 条，耗时 {}ms",
                    generated, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("[提醒扫描任务] 异常: {}", e.getMessage(), e);
        }
    }

    /** 每天 00:05 初始化当天学习任务 */
    @Scheduled(cron = "${job.reminder.daily-init.cron:0 5 0 * * ?}")
    public void dailyInit() {
        long start = System.currentTimeMillis();
        try {
            int activated = reminderService.dailyInit();
            log.info("[每日初始化任务] 完成，激活计划 {} 条，耗时 {}ms",
                    activated, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("[每日初始化任务] 异常: {}", e.getMessage(), e);
        }
    }
}
