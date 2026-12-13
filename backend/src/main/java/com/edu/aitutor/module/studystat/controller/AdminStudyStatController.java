package com.edu.aitutor.module.studystat.controller;

import com.edu.aitutor.common.Result;
import com.edu.aitutor.framework.log.annotation.BusinessType;
import com.edu.aitutor.framework.log.annotation.OperationLog;
import com.edu.aitutor.module.studystat.service.DailyStatService;
import com.edu.aitutor.module.studystat.service.MasteryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 学情统计管理入口（仅教务）：手动重算指定日期的日结与掌握度。
 *
 * <p>用途：验收与补数——等不及凌晨定时任务时手动触发；跑完真实库样例后
 * 可直接核对 study_stat_daily 的唯一键幂等与正确率口径。</p>
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminStudyStatController {

    private static final String ADMIN = "@ss.hasRole('admin')";

    private final DailyStatService dailyStatService;
    private final MasteryService masteryService;

    public AdminStudyStatController(DailyStatService dailyStatService, MasteryService masteryService) {
        this.dailyStatService = dailyStatService;
        this.masteryService = masteryService;
    }

    /** 重算指定自然日的日结统计，date 缺省为昨天 */
    @OperationLog(title = "重算学情日结", businessType = BusinessType.UPDATE, saveParam = false)
    @PostMapping("/study-stats/recompute")
    @PreAuthorize(ADMIN)
    public Result<Integer> recomputeDaily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate target = date == null ? LocalDate.now(com.edu.aitutor.module.studystat.StudystatRules.ZONE).minusDays(1) : date;
        return Result.success(dailyStatService.recompute(target));
    }

    /** 全量重算掌握度 */
    @OperationLog(title = "重算知识点掌握度", businessType = BusinessType.UPDATE, saveParam = false)
    @PostMapping("/mastery/recompute")
    @PreAuthorize(ADMIN)
    public Result<Integer> recomputeMastery() {
        return Result.success(masteryService.recompute());
    }
}
