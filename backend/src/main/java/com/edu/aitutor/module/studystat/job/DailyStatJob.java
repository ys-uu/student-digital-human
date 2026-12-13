package com.edu.aitutor.module.studystat.job;

import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.dto.GenerateReportRequest;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.service.DailyStatService;
import com.edu.aitutor.module.studystat.service.GrowthReportService;
import com.edu.aitutor.module.studystat.service.MasteryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * 学情统计定时任务（《学情统计口径基线(成员D)》第 3 节第 2 / 13 条）：
 *
 * <ul>
 *   <li>每日 02:10 日结前一日：写入 study_stat_daily 并全量重算 knowledge_mastery；
 *       凌晨统计避开白天上课高峰，也能覆盖当晚 23:59 的交卷。</li>
 *   <li>每周一 00:20 自动生成上周（周一～周日）所有活跃学生的周报。</li>
 * </ul>
 *
 * <p>幂等：日结 upsert（唯一键），周报 upsert（uk_user_period），重复执行不产生脏数据。</p>
 */
@Component
public class DailyStatJob {

    private static final Logger log = LoggerFactory.getLogger(DailyStatJob.class);

    private final DailyStatService dailyStatService;
    private final MasteryService masteryService;
    private final GrowthReportService reportService;
    private final StudyStatDailyMapper dailyMapper;

    public DailyStatJob(DailyStatService dailyStatService,
                        MasteryService masteryService,
                        GrowthReportService reportService,
                        StudyStatDailyMapper dailyMapper) {
        this.dailyStatService = dailyStatService;
        this.masteryService = masteryService;
        this.reportService = reportService;
        this.dailyMapper = dailyMapper;
    }

    /**
     * 日结 + 掌握度重算：每天 02:10 执行，统计对象为昨天。
     */
    @Scheduled(cron = "${job.studystat.daily-cron:0 10 2 * * ?}")
    public void dailyStat() {
        LocalDate yesterday = StudystatRules.today().minusDays(1);
        try {
            int rows = dailyStatService.recompute(yesterday);
            log.info("定时日结执行完成：statDate={}, 写入 {} 行", yesterday, rows);
        } catch (Exception e) {
            log.error("定时日结执行失败：statDate={}", yesterday, e);
        }
        try {
            int masteryRows = masteryService.recompute();
            log.info("定时掌握度重算完成：{} 行", masteryRows);
        } catch (Exception e) {
            log.error("定时掌握度重算失败", e);
        }
    }

    /**
     * 周报自动生成：每周一 00:20 生成上周报告，范围为上周有学习记录的学生。
     */
    @Scheduled(cron = "${job.studystat.weekly-report-cron:0 20 0 * * MON}")
    public void weeklyReports() {
        LocalDate lastMonday = StudystatRules.weekRange(StudystatRules.today())[0].minusDays(7);
        LocalDate lastSunday = lastMonday.plusDays(6);
        List<Long> users = dailyMapper.selectActiveUsers(lastMonday, lastSunday);
        log.info("周报自动生成开始：period={}~{}, 覆盖 {} 名学生", lastMonday, lastSunday, users.size());
        int ok = 0;
        for (Long userId : users) {
            try {
                reportService.generate(userId, new GenerateReportRequest(1, lastMonday, null));
                ok++;
            } catch (Exception e) {
                log.error("周报自动生成提交失败：userId={}, periodStart={}", userId, lastMonday, e);
            }
        }
        log.info("周报自动生成提交完成：成功 {} / 共 {} 名", ok, users.size());
    }
}
