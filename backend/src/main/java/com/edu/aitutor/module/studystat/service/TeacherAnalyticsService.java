package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.entity.StudyStatDaily;
import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.KnowledgeMasteryMapper;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.mapper.TeacherRelationMapper;
import com.edu.aitutor.module.studystat.mapper.model.ClassRow;
import com.edu.aitutor.module.studystat.mapper.model.MasteryJoinRow;
import com.edu.aitutor.module.studystat.mapper.model.RosterRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentClassRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentWindowRow;
import com.edu.aitutor.module.studystat.mapper.model.UserAvgRow;
import com.edu.aitutor.module.studystat.vo.TeacherViews.ClassAnalysis;
import com.edu.aitutor.module.studystat.vo.TeacherViews.ClassBrief;
import com.edu.aitutor.module.studystat.vo.TeacherViews.MasteryBucket;
import com.edu.aitutor.module.studystat.vo.TeacherViews.RiskStudent;
import com.edu.aitutor.module.studystat.vo.TeacherViews.StudentProfile;
import com.edu.aitutor.module.studystat.vo.TeacherViews.TeacherDashboard;
import com.edu.aitutor.module.studystat.vo.TeacherViews.WeakKp;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教师端学情：工作台概览、班级分析、学生个人学情。
 *
 * <p>可见范围硬约束（《学情统计口径基线(成员D)》第 3 节第 15 条）：
 * 任课教师（course.teacher_id = 我）∪ 班主任（class_info.owner_teacher_id = 我），
 * 服务端校验，禁止按 class_id 直查放行。</p>
 *
 * <p>聚合口径（基线 #16）：平均时长先按学生 SUM 再平均；掌握度按 exercise_total 加权。</p>
 */
@Service
public class TeacherAnalyticsService {

    /** 预警规则窗口：近 7 天（含今天） */
    private static final int WINDOW_DAYS = 7;
    /** 正确率预警阈值（%） */
    private static final double ACCURACY_ALERT = 70.0;
    /** 正确率预警的最少已判题数：少于 5 题样本太小，不判低正确率（基线 #16 小样本原则） */
    private static final int ACCURACY_MIN_EXERCISE = 5;
    /** 掌握度预警阈值 */
    private static final double MASTERY_ALERT = 65.0;
    /** 连续无学习天数阈值 */
    private static final int IDLE_DAYS = 3;

    private final StudyStatDailyMapper dailyMapper;
    private final KnowledgeMasteryMapper masteryMapper;
    private final HomeworkFactReadMapper factMapper;
    private final TeacherRelationMapper relationMapper;

    public TeacherAnalyticsService(StudyStatDailyMapper dailyMapper,
                                   KnowledgeMasteryMapper masteryMapper,
                                   HomeworkFactReadMapper factMapper,
                                   TeacherRelationMapper relationMapper) {
        this.dailyMapper = dailyMapper;
        this.masteryMapper = masteryMapper;
        this.factMapper = factMapper;
        this.relationMapper = relationMapper;
    }

    // ==================== 14.1 教师工作台 ====================

    public TeacherDashboard dashboard(Long teacherId) {
        Map<Long, ClassRow> classMap = new LinkedHashMap<>();
        for (ClassRow row : relationMapper.selectTeachingClasses(teacherId)) {
            classMap.put(row.getClassId(), row);
        }
        for (ClassRow row : relationMapper.selectOwnedClasses(teacherId)) {
            classMap.putIfAbsent(row.getClassId(), row);
        }

        int studentCount = 0;
        List<ClassBrief> classes = new ArrayList<>();
        for (ClassRow row : classMap.values()) {
            List<RosterRow> roster = relationMapper.selectRoster(row.getClassId());
            studentCount += roster.size();
            classes.add(new ClassBrief(row.getClassId(), row.getClassName(), row.getCollege(),
                    row.getGrade(), roster.size(), row.getCourseCount()));
        }

        int pendingGrade = (int) factMapper.pendingGradeCount(teacherId);

        List<RiskStudent> risks = new ArrayList<>();
        List<WeakKp> weakKps = new ArrayList<>();
        for (Long classId : classMap.keySet()) {
            risks.addAll(classRiskStudents(classId));
            weakKps.addAll(masteryMapper.selectWeakDistribution(classId).stream()
                    .map(r -> new WeakKp(r.getKpId(), r.getKpName(), r.getCourseId(),
                            r.getWeakStudents() == null ? 0 : r.getWeakStudents()))
                    .collect(Collectors.toList()));
        }
        // 同一学生可能因多班多规则重复出现：按学生合并信号后去重
        risks = mergeRisks(risks);

        return new TeacherDashboard(classMap.size(), studentCount, pendingGrade,
                classes, risks, weakKps);
    }

    // ==================== 14.2 班级学情 ====================

    public ClassAnalysis classAnalysis(Long teacherId, Long classId) {
        requireClassAccess(teacherId, classId);
        ClassRow info = relationMapper.selectClassInfo(classId);
        List<RosterRow> roster = relationMapper.selectRoster(classId);

        LocalDate today = StudystatRules.today();
        LocalDate from = today.minusDays(WINDOW_DAYS - 1);
        List<StudentWindowRow> window = dailyMapper.selectStudentWindow(classId, from, today);

        // 平均时长：先按学生 SUM 再平均（花名册全员参与，无记录按 0）
        Map<Long, StudentWindowRow> byUser = window.stream()
                .collect(Collectors.toMap(StudentWindowRow::getUserId, Function.identity(), (a, b) -> a));
        long sumMinutes = 0;
        for (RosterRow student : roster) {
            StudentWindowRow row = byUser.get(student.getUserId());
            sumMinutes += row == null || row.getTotalMinutes() == null ? 0 : row.getTotalMinutes();
        }
        double avgMinutes = roster.isEmpty() ? 0
                : Math.round(sumMinutes * 10.0 / roster.size()) / 10.0;

        // 班级作业完成率：提交数 ÷（学生数 × 发布作业数）
        LocalDateTime dayFrom = from.atStartOfDay();
        LocalDateTime dayUntil = today.plusDays(1).atStartOfDay();
        long published = factMapper.publishedHomeworkCountForClass(classId, dayFrom, dayUntil);
        long submitted = factMapper.submittedHomeworkCountForClass(classId, dayFrom, dayUntil);
        Double completionRate = null;
        if (published > 0 && !roster.isEmpty()) {
            completionRate = Math.round(submitted * 1000.0 / (roster.size() * published)) / 10.0;
        }

        // 掌握度：按学生取加权平均后分档
        List<MasteryJoinRow> masteryRows = masteryMapper.selectClassMastery(classId);
        Map<Long, Double> weightedByUser = weightedMasteryByUser(masteryRows);
        Double avgMastery = weightedByUser.isEmpty() ? null
                : Math.round(weightedByUser.values().stream().mapToDouble(d -> d).average().orElse(0) * 10.0) / 10.0;
        List<MasteryBucket> buckets = buckets(weightedByUser.values());

        return new ClassAnalysis(classId, info == null ? null : info.getClassName(),
                roster.size(), avgMinutes, completionRate, avgMastery, buckets,
                classRiskStudents(classId).size());
    }

    // ==================== 14.3 学生个人学情 ====================

    public StudentProfile studentProfile(Long teacherId, Long studentId) {
        requireStudentAccess(teacherId, studentId);

        RosterRow info = relationMapper.selectStudentInfo(studentId);
        if (info == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "学生不存在");
        }
        List<String> classNames = relationMapper.selectStudentClasses(studentId).stream()
                .map(StudentClassRow::getClassName)
                .collect(Collectors.toList());

        LocalDate today = StudystatRules.today();
        LocalDate monday = StudystatRules.weekRange(today)[0];

        int todayMinutes = sumMinutes(dailyMapper.selectDaily(studentId, today, today, null));
        List<StudyStatDaily> weekRows = dailyMapper.selectDaily(studentId, monday, today, null);
        int weekMinutes = sumMinutes(weekRows);
        long weekExercise = weekRows.stream().mapToLong(r -> nullToZero(r.getExerciseCount())).sum();
        long weekCorrect = weekRows.stream().mapToLong(r -> nullToZero(r.getCorrectCount())).sum();
        Double weekRate = DailyStatService.correctRate(weekCorrect, weekExercise);

        List<MasteryJoinRow> mastery = masteryMapper.selectByUser(studentId, null, null);
        Double avgMastery = mastery.isEmpty() ? null
                : Math.round(mastery.stream()
                        .mapToInt(r -> r.getMasteryScore() == null ? 0 : r.getMasteryScore())
                        .average().orElse(0) * 10.0) / 10.0;
        int weakCount = (int) mastery.stream().filter(r -> r.getWeakFlag() != null && r.getWeakFlag() == 1).count();
        int strongCount = (int) mastery.stream()
                .filter(r -> r.getMasteryScore() != null && r.getMasteryScore() >= 75).count();

        long wrongCount = factMapper.wrongQuestionCount(studentId);

        LocalDateTime dayFrom = monday.atStartOfDay();
        LocalDateTime dayUntil = today.plusDays(1).atStartOfDay();
        long published = factMapper.publishedHomeworkCount(studentId, dayFrom, dayUntil);
        long submitted = factMapper.submittedHomeworkCount(studentId, dayFrom, dayUntil);
        Double completionRate = published > 0 ? Math.round(submitted * 1000.0 / published) / 10.0 : null;

        List<String> signals = new ArrayList<>();
        if (weekRate != null && weekExercise >= ACCURACY_MIN_EXERCISE && weekRate < ACCURACY_ALERT) {
            signals.add("近7天正确率低于 " + ACCURACY_ALERT + "%");
        }
        if (avgMastery != null && avgMastery < MASTERY_ALERT) {
            signals.add("平均掌握度低于 " + MASTERY_ALERT);
        }
        if (!factMapper.hasStudySince(studentId, today.minusDays(IDLE_DAYS - 1), today)) {
            signals.add("连续 " + IDLE_DAYS + " 天无学习记录");
        }

        return new StudentProfile(
                studentId,
                info.getUserNo(),
                info.getStudentNo(),
                info.getRealName(),
                info.getMajor(),
                classNames,
                todayMinutes,
                weekMinutes,
                weekRate,
                avgMastery,
                weakCount,
                strongCount,
                wrongCount,
                completionRate,
                signals);
    }

    // ==================== 权限校验 ====================

    private void requireClassAccess(Long teacherId, Long classId) {
        if (!relationMapper.teachesClass(teacherId, classId) && !relationMapper.ownsClass(teacherId, classId)) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "仅任课教师或班主任可查看该班级学情");
        }
    }

    private void requireStudentAccess(Long teacherId, Long studentId) {
        List<StudentClassRow> classes = relationMapper.selectStudentClasses(studentId);
        boolean related = classes.stream().anyMatch(c ->
                relationMapper.teachesClass(teacherId, c.getClassId())
                        || relationMapper.ownsClass(teacherId, c.getClassId()));
        if (!related) {
            throw new BusinessException(ErrorCode.NO_PERMISSION, "仅该学生的任课教师或班主任可查看其学情");
        }
    }

    // ==================== 内部工具 ====================

    private List<RiskStudent> classRiskStudents(Long classId) {
        LocalDate today = StudystatRules.today();
        LocalDate from = today.minusDays(WINDOW_DAYS - 1);
        List<StudentWindowRow> window = dailyMapper.selectStudentWindow(classId, from, today);
        Map<Long, StudentWindowRow> byUser = window.stream()
                .collect(Collectors.toMap(StudentWindowRow::getUserId, Function.identity(), (a, b) -> a));

        List<Long> userIds = window.stream().map(StudentWindowRow::getUserId).collect(Collectors.toList());
        Map<Long, Double> masteryAvg = new HashMap<>();
        if (!userIds.isEmpty()) {
            masteryAvg = masteryMapper.selectAvgByUsers(userIds).stream()
                    .collect(Collectors.toMap(UserAvgRow::getUserId,
                            r -> r.getAvgScore() == null ? 0 : r.getAvgScore().doubleValue()));
        }

        List<RiskStudent> risks = new ArrayList<>();
        LocalDate idleSince = today.minusDays(IDLE_DAYS - 1);
        for (RosterRow student : relationMapper.selectRoster(classId)) {
            StudentWindowRow row = byUser.get(student.getUserId());
            List<String> signals = new ArrayList<>();
            boolean hasRecent = row != null && row.getLastDate() != null && !row.getLastDate().isBefore(idleSince);
            if (!hasRecent) {
                signals.add("连续 " + IDLE_DAYS + " 天无学习记录");
            }
            if (row != null && row.getExerciseCount() != null && row.getExerciseCount() >= ACCURACY_MIN_EXERCISE
                    && row.getCorrectCount() != null
                    && row.getCorrectCount() * 100.0 / row.getExerciseCount() < ACCURACY_ALERT) {
                signals.add("近7天正确率低于 " + ACCURACY_ALERT + "%");
            }
            Double avg = masteryAvg.get(student.getUserId());
            if (avg != null && avg < MASTERY_ALERT) {
                signals.add("平均掌握度低于 " + MASTERY_ALERT);
            }
            if (!signals.isEmpty()) {
                risks.add(new RiskStudent(student.getUserId(), student.getUserNo(),
                        student.getRealName(), classNameOf(classId), String.join("；", signals)));
            }
        }
        return risks;
    }

    private String classNameOf(Long classId) {
        ClassRow info = relationMapper.selectClassInfo(classId);
        return info == null ? null : info.getClassName();
    }

    private List<RiskStudent> mergeRisks(List<RiskStudent> risks) {
        Map<Long, RiskStudent> byUser = new LinkedHashMap<>();
        for (RiskStudent risk : risks) {
            RiskStudent exist = byUser.get(risk.userId());
            if (exist == null) {
                byUser.put(risk.userId(), risk);
            } else {
                String merged = Arrays.stream((exist.signal() + "；" + risk.signal()).split("；"))
                        .filter(s -> !s.isBlank())
                        .distinct()
                        .collect(Collectors.joining("；"));
                byUser.put(risk.userId(), new RiskStudent(risk.userId(), risk.userNo(),
                        risk.realName(), exist.className(), merged));
            }
        }
        return new ArrayList<>(byUser.values());
    }

    private Map<Long, Double> weightedMasteryByUser(List<MasteryJoinRow> rows) {
        Map<Long, Double> weightedSum = new HashMap<>();
        Map<Long, Long> weightSum = new HashMap<>();
        for (MasteryJoinRow row : rows) {
            if (row.getUserId() == null || row.getMasteryScore() == null) {
                continue;
            }
            long weight = row.getExerciseTotal() == null || row.getExerciseTotal() <= 0
                    ? 1 : row.getExerciseTotal();
            weightedSum.merge(row.getUserId(), row.getMasteryScore() * (double) weight, Double::sum);
            weightSum.merge(row.getUserId(), weight, Long::sum);
        }
        Map<Long, Double> result = new LinkedHashMap<>();
        weightSum.forEach((userId, totalWeight) ->
                result.put(userId, weightedSum.getOrDefault(userId, 0.0) / totalWeight));
        return result;
    }

    private List<MasteryBucket> buckets(Collection<Double> scores) {
        int[] counts = new int[4];
        for (double score : scores) {
            if (score < 60) {
                counts[0]++;
            } else if (score < 75) {
                counts[1]++;
            } else if (score < 90) {
                counts[2]++;
            } else {
                counts[3]++;
            }
        }
        return List.of(
                new MasteryBucket("薄弱（<60）", counts[0]),
                new MasteryBucket("一般（60-74）", counts[1]),
                new MasteryBucket("良好（75-89）", counts[2]),
                new MasteryBucket("优秀（≥90）", counts[3]));
    }

    private int sumMinutes(List<StudyStatDaily> rows) {
        return (int) rows.stream().mapToLong(r -> nullToZero(r.getEffectiveMinutes())).sum();
    }

    private static long nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
