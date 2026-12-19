package com.edu.aitutor.module.portrait.job;

import com.edu.aitutor.module.portrait.service.UserPortraitService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 用户画像定时聚合 Job。
 *
 * <p>cron 由 job.portrait.cron 外置配置（默认每日 02:00），演示时可临时改成短周期或调
 * POST /api/v1/admin/portrait/refresh 手动触发。执行在线程池 sched-* 中，与埋点消费、禅道同步互不阻塞。</p>
 */
@Slf4j
@Component
public class UserPortraitJob {

    @Resource
    private UserPortraitService userPortraitService;

    @Scheduled(cron = "${job.portrait.cron:0 0 2 * * ?}")
    public void run() {
        long start = System.currentTimeMillis();
        try {
            int count = userPortraitService.refreshAll();
            log.info("[画像Job] 完成，处理用户 {} 个，耗时 {}ms", count, System.currentTimeMillis() - start);
        } catch (Exception e) {
            // 定时任务异常必须就地吞掉，否则会污染调度线程后续触发
            log.error("[画像Job] 失败：{}", e.getMessage(), e);
        }
    }
}
