package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.entity.GrowthReport;
import com.edu.aitutor.module.studystat.entity.GrowthReportTask;
import com.edu.aitutor.module.studystat.mapper.GrowthReportMapper;
import com.edu.aitutor.module.studystat.mapper.GrowthReportTaskMapper;
import com.edu.aitutor.module.studystat.mapper.KnowledgeMasteryMapper;
import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.mapper.model.CourseNameRow;
import com.edu.aitutor.module.studystat.mapper.model.KpReviewRow;
import com.edu.aitutor.module.studystat.mapper.model.MasteryJoinRow;
import com.edu.aitutor.module.studystat.entity.StudyStatDaily;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 周报内容组装与落库（生成任务的真正执行体）。
 *
 * <p>雷达图定 5 维（《学情统计口径基线(成员D)》第 3 节第 14 条）：
 * 专注力 / 坚持度 / 掌握度 / 作业完成 / 复习巩固。
 * 专注力一期无可靠数据源，恒为 null，前端显示“暂无”——不编造分数（基线 #7 同款原则）。</p>
 */
@Component
public class ReportBuilder {

    private static final Logger log = LoggerFactory.getLogger(ReportBuilder.class);

    private final StudyStatDailyMapper dailyMapper;
    private final KnowledgeMasteryMapper masteryMapper;
    private final HomeworkFactReadMapper factMapper;
    private final GrowthReportMapper reportMapper;
    private final GrowthReportTaskMapper taskMapper;
    private final ObjectMapper objectMapper;

    public ReportBuilder(StudyStatDailyMapper dailyMapper,
                         KnowledgeMasteryMapper masteryMapper,
                         HomeworkFactReadMapper factMapper,
                         GrowthReportMapper reportMapper,
                         GrowthReportTaskMapper taskMapper,
                         ObjectMapper objectMapper) {
        this.dailyMapper = dailyMapper;
        this.masteryMapper = masteryMapper;
        this.factMapper = factMapper;
        this.reportMapper = reportMapper;
        this.taskMapper = taskMapper;
        this.objectMapper = objectMapper;
    }

    /**
     * 生成 userId 的 [monday, sunday] 周报：
     * 汇总周期事实 → 组装雷达 / 薄弱 / 趋势 / 诊断 / 建议 → upsert 报告 → 任务置成功。
     */
    public void build(String taskNo, Long userId, LocalDate monday, LocalDate sunday) {
        LocalDateTime from = monday.atStartOfDay();
        LocalDateTime until = sunday.plusDays(1).atStartOfDay();

        // ---- 周期事实 ----
        List<StudyStatDaily> rows = dailyMapper.selectDaily(userId, monday, sunday, null);
        long totalMinutes = 0;
        long exercise = 0;
        long correct = 0;
        Set<LocalDate> activeDates = new LinkedHashSet<>();
        for (StudyStatDaily row : rows) {
            totalMinutes += nullToZero(row.getEffectiveMinutes());
            exercise += nullToZero(row.getExerciseCount());
            correct += nullToZero(row.getCorrectCount());
            if (row.getEffectiveMinutes() != null && row.getEffectiveMinutes() > 0) {
                activeDates.add(row.getStatDate());
            }
        }
        long published = factMapper.publishedHomeworkCount(userId, from, until);
        long submitted = factMapper.submittedHomeworkCount(userId, from, until);
        KpReviewRow review = factMapper.reviewPeriodSummary(userId, from, until);

        List<MasteryJoinRow> masteryRows = masteryMapper.selectByUser(userId, null, null);
        List<MasteryJoinRow> weakRows = masteryRows.stream()
                .filter(r -> r.getWeakFlag() != null && r.getWeakFlag() == 1)
                .collect(Collectors.toList());

        // ---- 雷达五维 ----
        Map<String, Object> radar = new LinkedHashMap<>();
        radar.put("专注力", null);
        radar.put("坚持度", percentInt(activeDates.size(), 7));
        radar.put("掌握度", avgMastery(masteryRows));
        radar.put("作业完成", published > 0 ? percentInt(submitted, published) : null);
        radar.put("复习巩固", review != null && review.getTotal() != null && review.getTotal() > 0
                ? percentInt(review.getFinished(), review.getTotal()) : null);

        // ---- 薄弱知识点（按课程分组） ----
        Map<Long, String> courseNames = courseNames(weakRows);
        Map<Long, List<String>> weakByCourse = new LinkedHashMap<>();
        for (MasteryJoinRow weak : weakRows) {
            weakByCourse.computeIfAbsent(weak.getCourseId(), k -> new ArrayList<>())
                    .add(weak.getKpName());
        }
        List<Map<String, Object>> weakSubjects = new ArrayList<>();
        weakByCourse.forEach((courseId, kpNames) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("courseId", courseId);
            item.put("courseName", courseNames.getOrDefault(courseId, "未知课程"));
            item.put("kpNames", kpNames);
            weakSubjects.add(item);
        });

        // ---- 按日趋势 ----
        List<Map<String, Object>> trend = rows.stream().map(r -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", r.getStatDate().toString());
            item.put("minutes", r.getEffectiveMinutes());
            return item;
        }).collect(Collectors.toList());

        // ---- 诊断与建议 ----
        String diagnosis = buildDiagnosis(totalMinutes, exercise, correct, weakSubjects);
        String suggestions = buildSuggestions(weakRows, radar, published, submitted);

        // ---- 落库 ----
        GrowthReport report = new GrowthReport();
        report.setUserId(userId);
        report.setReportType(1);
        report.setPeriodStart(monday);
        report.setPeriodEnd(sunday);
        report.setTotalMinutes((int) totalMinutes);
        report.setRadarData(toJson(radar));
        report.setWeakSubjects(toJson(weakSubjects));
        report.setTrendData(toJson(trend));
        report.setDiagnosis(diagnosis);
        report.setSuggestions(suggestions);
        report.setGenerateType(1);
        report.setIsDeleted(0);
        reportMapper.upsert(report);
        taskMapper.updateStatus(taskNo, GrowthReportTask.STATUS_SUCCESS, report.getId(), null);
        log.info("周报生成成功：userId={}, reportId={}, period={}~{}, totalMinutes={}",
                userId, report.getId(), monday, sunday, totalMinutes);
    }

    // ==================== 内部工具 ====================

    private Map<Long, String> courseNames(List<MasteryJoinRow> weakRows) {
        Set<Long> courseIds = weakRows.stream()
                .map(MasteryJoinRow::getCourseId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        if (courseIds.isEmpty()) {
            return Map.of();
        }
        return reportMapper.selectCourseNames(new ArrayList<>(courseIds)).stream()
                .collect(Collectors.toMap(CourseNameRow::getCourseId, CourseNameRow::getCourseName));
    }

    private Integer avgMastery(List<MasteryJoinRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }
        double avg = rows.stream()
                .filter(r -> r.getMasteryScore() != null)
                .mapToInt(MasteryJoinRow::getMasteryScore)
                .average()
                .orElse(0);
        return (int) Math.round(avg);
    }

    private static Integer percentInt(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return (int) Math.round(numerator * 100.0 / denominator);
    }

    private String buildDiagnosis(long totalMinutes, long exercise, long correct,
                                  List<Map<String, Object>> weakSubjects) {
        StringBuilder sb = new StringBuilder();
        sb.append("本周累计学习 ").append(totalMinutes).append(" 分钟，")
                .append("已判题作答 ").append(exercise).append(" 道，");
        if (exercise > 0) {
            sb.append("答对 ").append(correct).append(" 道，")
                    .append("正确率 ").append(percent(correct, exercise)).append("%；");
        } else {
            sb.append("暂无判题记录；");
        }
        if (weakSubjects.isEmpty()) {
            sb.append("未发现薄弱知识点，继续保持。");
        } else {
            sb.append("存在 ").append(weakSubjects.size()).append(" 个薄弱学科：");
            sb.append(weakSubjects.stream()
                    .map(w -> (String) w.get("courseName"))
                    .collect(Collectors.joining("、"))).append("，建议优先巩固。");
        }
        return sb.toString();
    }

    private String buildSuggestions(List<MasteryJoinRow> weakRows, Map<String, Object> radar,
                                    long published, long submitted) {
        List<String> tips = new ArrayList<>();
        List<MasteryJoinRow> top = weakRows.stream()
                .sorted((a, b) -> Integer.compare(
                        a.getMasteryScore() == null ? 0 : a.getMasteryScore(),
                        b.getMasteryScore() == null ? 0 : b.getMasteryScore()))
                .limit(3)
                .toList();
        if (!top.isEmpty()) {
            tips.add("重点复习：" + top.stream().map(MasteryJoinRow::getKpName)
                    .collect(Collectors.joining("、")) + "，先过知识点讲解再做对应练习。");
        }
        Object homework = radar.get("作业完成");
        if (homework != null && ((Integer) homework) < 80 && published > 0) {
            tips.add("本周作业完成率偏低（" + submitted + "/" + published + "），建议按时提交作业并及时订正错题。");
        }
        Object reviewRate = radar.get("复习巩固");
        if (reviewRate != null && ((Integer) reviewRate) < 60) {
            tips.add("复习完成度不足，建议每天固定 20 分钟跟练记忆曲线提醒。");
        }
        if (tips.isEmpty()) {
            tips.add("本周表现稳定，保持当前节奏，可以适当挑战难度更高的题目。");
        }
        return String.join("\n", tips);
    }

    private static String percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return "0.0";
        }
        return BigDecimal.valueOf(numerator * 100.0 / denominator)
                .setScale(1, RoundingMode.HALF_UP)
                .toString();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("报告内容序列化失败", e);
        }
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
