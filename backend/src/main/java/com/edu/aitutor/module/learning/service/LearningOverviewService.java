package com.edu.aitutor.module.learning.service;

import com.edu.aitutor.module.learning.dto.LearningData;
import com.edu.aitutor.module.learning.mapper.LearningOverviewMapper;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 预习与复习页面聚合服务。
 *
 * <p>只做读取与拼装：不写库、不生成计划。计划的创建仍走 StudyPlanService，
 * 记忆曲线的提醒数据由 StudyPlanService 发布时生成。</p>
 */
@Service
public class LearningOverviewService {

    private static final Logger log = LoggerFactory.getLogger(LearningOverviewService.class);

    /** 记忆曲线 6 个阶段的展示名，下标即 stage-1 */
    private static final String[] STAGE_LABELS = {"当天", "第1天", "第2天", "第4天", "第7天", "第15天"};

    @Resource
    private LearningOverviewMapper learningMapper;

    /** 页面顶部概览 */
    @Transactional(readOnly = true)
    public LearningData.Overview overview(long userId) {
        int previewToday = 0;
        int reviewToday = 0;
        int overdue = 0;
        for (LearningData.PlanTypeCount row : learningMapper.pendingByPlanType(userId)) {
            int planType = row.planType() == null ? 0 : row.planType();
            int today = row.pendingToday() == null ? 0 : row.pendingToday();
            int od = row.overdue() == null ? 0 : row.overdue();
            if (planType == 1) {
                previewToday += today;
            } else {
                reviewToday += today;
            }
            overdue += od;
        }
        int todayMinutes = learningMapper.todayMinutes(userId);
        int pendingHomework = learningMapper.pendingHomework(userId);
        int streak = streakDays(userId);
        Integer masteryRate = learningMapper.masteryRate(userId);
        int previewPlanCount = learningMapper.previewPlanCount(userId);
        int reviewPlanCount = learningMapper.reviewPlanCount(userId);
        // 读接口不打 info（规范 §7.2）：仅保留一行 debug，便于排查“页面数字不对”
        log.debug("预习复习概览查询完成 userId={} todayMinutes={} pendingHomework={} streakDays={} "
                        + "masteryRate={} previewPlans={} reviewPlans={} todayPreview={} todayReview={} overdue={}",
                userId, todayMinutes, pendingHomework, streak, masteryRate,
                previewPlanCount, reviewPlanCount, previewToday, reviewToday, overdue);
        return new LearningData.Overview(
                todayMinutes,
                pendingHomework,
                streak,
                masteryRate,
                previewPlanCount,
                reviewPlanCount,
                previewToday,
                reviewToday,
                overdue);
    }

    /** 记忆曲线：6 个节点完成率 + 保持率 + 最需补强阶段 */
    @Transactional(readOnly = true)
    public LearningData.MemoryCurve memoryCurve(long userId) {
        Map<Integer, LearningData.StageRow> byStage = new HashMap<>();
        for (LearningData.StageRow row : learningMapper.stageStats(userId)) {
            if (row.stage() != null) {
                byStage.put(row.stage(), row);
            }
        }
        List<LearningData.StageStat> stages = new ArrayList<>(STAGE_LABELS.length);
        Integer weakestStage = null;
        int weakestRate = Integer.MAX_VALUE;
        for (int i = 1; i <= STAGE_LABELS.length; i++) {
            LearningData.StageRow row = byStage.get(i);
            int total = row == null || row.total() == null ? 0 : row.total();
            int done = row == null || row.done() == null ? 0 : row.done();
            int rate = total == 0 ? 0 : Math.round(done * 100f / total);
            if (total > 0 && rate < weakestRate) {
                weakestRate = rate;
                weakestStage = i;
            }
            stages.add(new LearningData.StageStat(i, STAGE_LABELS[i - 1], total, done, rate));
        }
        Integer retention = learningMapper.retention(userId);
        log.debug("记忆曲线查询完成 userId={} stages={} retention={} weakestStage={}",
                userId, stages.size(), retention, weakestStage);
        return new LearningData.MemoryCurve(
                stages,
                retention,
                weakestStage,
                weakestStage == null ? null : STAGE_LABELS[weakestStage - 1]);
    }

    /**
     * 连续打卡天数：从今天往前数连续有学习记录的天数；
     * 今天还没学习时从昨天开始数，避免一天没打开就把连续天数清零。
     */
    private int streakDays(long userId) {
        List<LocalDate> dates = learningMapper.recentStudyDates(userId);
        if (dates == null || dates.isEmpty()) {
            return 0;
        }
        Set<LocalDate> studied = new HashSet<>(dates);
        LocalDate cursor = LocalDate.now();
        if (!studied.contains(cursor)) {
            cursor = cursor.minusDays(1);
        }
        int streak = 0;
        while (studied.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }
}
