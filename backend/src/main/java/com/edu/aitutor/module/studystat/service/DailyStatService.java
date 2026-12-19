package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.common.BusinessException;
import com.edu.aitutor.common.ErrorCode;
import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.entity.StudyStatDaily;
import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.StudyStatDailyMapper;
import com.edu.aitutor.module.studystat.mapper.TeacherRelationMapper;
import com.edu.aitutor.module.studystat.mapper.model.DailySumRow;
import com.edu.aitutor.module.studystat.mapper.model.JudgedAggRow;
import com.edu.aitutor.module.studystat.mapper.model.StudentCourseRow;
import com.edu.aitutor.module.studystat.mapper.model.UserCourseValueRow;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.CourseOption;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.DailyStat;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.TodayStat;
import com.edu.aitutor.module.studystat.vo.StudyStatViews.TotalStat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 每日学习统计：日结写入与今日 / 趋势 / 累计查询。
 *
 * <p>口径全部来自《学情统计口径基线(成员D)》：</p>
 * <ul>
 *   <li>统计区间左闭右开，业务时区 Asia/Shanghai；</li>
 *   <li>已提交 = submit_status 2/3；已判题 = is_correct 0/1/2，同提交同题取最新；</li>
 *   <li>正确率 = 答对数 ÷ 已判题数，分母为 0 返回 null 而不是 0%；</li>
 *   <li>有效时长 = answer_record.used_seconds 之和（含未判 / 待人工判），按分钟四舍五入，
 *       homework_submission.used_seconds 是整卷耗时、与逐题用时重复，不重复累加。</li>
 * </ul>
 */
@Service
public class DailyStatService {

    private static final Logger log = LoggerFactory.getLogger(DailyStatService.class);

    /** 默认趋势窗口：近 7 天（含今天） */
    private static final int DEFAULT_TREND_DAYS = 7;

    private final StudyStatDailyMapper dailyMapper;
    private final HomeworkFactReadMapper factMapper;
    private final TeacherRelationMapper relationMapper;

    public DailyStatService(StudyStatDailyMapper dailyMapper, HomeworkFactReadMapper factMapper,
                            TeacherRelationMapper relationMapper) {
        this.dailyMapper = dailyMapper;
        this.factMapper = factMapper;
        this.relationMapper = relationMapper;
    }

    // ==================== 日结 ====================

    /**
     * 重算指定自然日的统计并 upsert 到 study_stat_daily。
     * 同一日期重复执行不会多出行（唯一键 + upsert），可用于补算与验收核对。
     *
     * @return 写入的行数（用户 × 课程数）
     */
    public int recompute(LocalDate statDate) {
        LocalDate today = StudystatRules.today();
        if (statDate.isAfter(today) || statDate.isBefore(today.minusDays(StudystatRules.MAX_RECALC_DAYS_BACK))) {
            throw new BusinessException(ErrorCode.PARAM_ERROR,
                    "只允许重算今天及之前 " + StudystatRules.MAX_RECALC_DAYS_BACK + " 天内的日期");
        }
        LocalDateTime[] range = StudystatRules.dayRange(statDate);
        LocalDateTime from = range[0];
        LocalDateTime until = range[1];

        // 合并「用户 × 课程」维度的事实累加器
        Map<String, Acc> byKey = new HashMap<>();

        for (UserCourseValueRow row : factMapper.answerSecondsDaily(from, until)) {
            acc(byKey, row.getUserId(), row.getCourseId()).seconds += nullToZero(row.getValue());
        }
        for (JudgedAggRow row : factMapper.submissionJudgedDaily(from, until)) {
            Acc a = acc(byKey, row.getUserId(), row.getCourseId());
            a.judged += nullToZero(row.getJudged());
            a.correct += nullToZero(row.getCorrect());
            a.judgedSeconds += nullToZero(row.getTotalSeconds());
        }
        for (JudgedAggRow row : factMapper.practiceJudgedDaily(from, until)) {
            Acc a = acc(byKey, row.getUserId(), row.getCourseId());
            a.judged += nullToZero(row.getJudged());
            a.correct += nullToZero(row.getCorrect());
            a.judgedSeconds += nullToZero(row.getTotalSeconds());
        }
        for (UserCourseValueRow row : factMapper.submissionCountDaily(from, until)) {
            acc(byKey, row.getUserId(), row.getCourseId()).homework += nullToZero(row.getValue());
        }
        for (UserCourseValueRow row : factMapper.reviewFinishedDaily(from, until)) {
            acc(byKey, row.getUserId(), row.getCourseId()).review += nullToZero(row.getValue());
        }
        for (UserCourseValueRow row : factMapper.qaDaily(from, until)) {
            acc(byKey, row.getUserId(), row.getCourseId()).qa += nullToZero(row.getValue());
        }

        int rows = 0;
        for (Map.Entry<String, Acc> entry : byKey.entrySet()) {
            Acc a = entry.getValue();
            StudyStatDaily row = new StudyStatDaily();
            row.setUserId(a.userId);
            row.setCourseId(a.courseId);
            row.setStatDate(statDate);
            // 时长口径：逐题用时之和，按分钟四舍五入（基线 #1）
            row.setEffectiveMinutes((int) Math.round(a.seconds / 60.0));
            row.setQaCount((int) a.qa);
            row.setHomeworkCount((int) a.homework);
            row.setExerciseCount((int) a.judged);
            row.setCorrectCount((int) a.correct);
            // 专注度一期不计算，恒为 null（基线 #7）
            row.setFocusScore(null);
            row.setReviewFinished((int) a.review);
            // 平均作答用时：已判题部分的总秒数 ÷ 条数；无已判题时为 null
            row.setAvgAnswerSeconds(a.judged > 0 ? (int) Math.round(a.judgedSeconds * 1.0 / a.judged) : null);
            row.setIsDeleted(0);
            dailyMapper.upsert(row);
            rows++;
        }
        log.info("学情日结完成：statDate={}, 写入 {} 个用户课程行", statDate, rows);
        return rows;
    }

    // ==================== 查询 ====================

    /** 今日指标：缺省跨课程合并，传 courseId 时只看该课程 */
    public TodayStat today(Long userId, Long courseId) {
        LocalDate today = StudystatRules.today();
        List<StudyStatDaily> rows = dailyMapper.selectDaily(userId, today, today, courseId);
        long exercise = 0;
        long correct = 0;
        long minutes = 0;
        long qa = 0;
        long homework = 0;
        long review = 0;
        long judgedSeconds = 0;
        for (StudyStatDaily row : rows) {
            minutes += nullToZero(row.getEffectiveMinutes());
            qa += nullToZero(row.getQaCount());
            homework += nullToZero(row.getHomeworkCount());
            exercise += nullToZero(row.getExerciseCount());
            correct += nullToZero(row.getCorrectCount());
            review += nullToZero(row.getReviewFinished());
            judgedSeconds += nullToZeroLong(row.getAvgAnswerSeconds()) * nullToZero(row.getExerciseCount());
        }
        return new TodayStat(
                today,
                (int) minutes,
                (int) qa,
                (int) homework,
                (int) exercise,
                (int) correct,
                correctRate(correct, exercise),
                null,
                (int) review,
                exercise > 0 ? (int) Math.round(judgedSeconds * 1.0 / exercise) : null);
    }

    /** 每日趋势：start/end 缺省为近 7 天，区间上限 92 天 */
    public List<DailyStat> daily(Long userId, LocalDate start, LocalDate end, Long courseId) {
        LocalDate to = end == null ? StudystatRules.today() : end;
        LocalDate from = start == null ? to.minusDays(DEFAULT_TREND_DAYS - 1) : start;
        if (from.isAfter(to)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "start 不能晚于 end");
        }
        if (from.isBefore(to.minusDays(StudystatRules.MAX_RECALC_DAYS_BACK))) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "查询区间不能超过 " + StudystatRules.MAX_RECALC_DAYS_BACK + " 天");
        }
        List<DailyStat> list = new ArrayList<>();
        for (StudyStatDaily row : dailyMapper.selectDaily(userId, from, to, courseId)) {
            list.add(new DailyStat(
                    row.getStatDate(),
                    row.getEffectiveMinutes(),
                    row.getQaCount(),
                    row.getHomeworkCount(),
                    row.getExerciseCount(),
                    row.getCorrectCount(),
                    correctRate(nullToZero(row.getCorrectCount()), nullToZero(row.getExerciseCount())),
                    row.getReviewFinished(),
                    row.getAvgAnswerSeconds()));
        }
        return list;
    }

    /** 累计指标 + 连续学习天数 */
    public TotalStat total(Long userId, Long courseId) {
        DailySumRow sum = dailyMapper.selectTotal(userId, courseId);
        long exercise = sum == null ? 0 : nullToZero(sum.getTotalExercise());
        long correct = sum == null ? 0 : nullToZero(sum.getTotalCorrect());
        return new TotalStat(
                sum == null ? 0 : nullToZero(sum.getTotalMinutes()),
                sum == null ? 0 : nullToZero(sum.getTotalQa()),
                sum == null ? 0 : nullToZero(sum.getTotalHomework()),
                exercise,
                correct,
                correctRate(correct, exercise),
                // 连续学习天数按基线定义跨课程去重，切换课程后仍展示全站连续天数
                currentStreak(userId));
    }

    /** 学生所属课程列表（学情页「按课程切换」下拉数据源） */
    public List<CourseOption> studentCourses(Long userId) {
        return relationMapper.selectStudentCourses(userId).stream()
                .map(DailyStatService::toOption)
                .toList();
    }

    private static CourseOption toOption(StudentCourseRow row) {
        return new CourseOption(row.courseId(), row.courseName(), row.className(), row.academicTerm());
    }

    // ==================== 内部工具 ====================

    /**
     * 正确率：答对数 ÷ 已判题数，百分比保留 1 位（HALF_UP）。
     * 分母为 0 返回 null 而不是 0%——「没做题」和「全做错」必须能区分（基线 1.2）。
     */
    static Double correctRate(long correct, long exercise) {
        if (exercise <= 0) {
            return null;
        }
        return BigDecimal.valueOf(correct * 100.0 / exercise)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    /**
     * 连续学习天数：effective_minutes > 0 的自然日连续数（跨课程去重）。
     * 规则（基线 #8）：今天有学习从今天往回数；今天没有但昨天有，从昨天往回数；都没有为 0。
     */
    static int currentStreak(List<LocalDate> activeDates, LocalDate today) {
        if (activeDates == null || activeDates.isEmpty()) {
            return 0;
        }
        Set<LocalDate> set = new HashSet<>(activeDates);
        LocalDate cursor = set.contains(today) ? today : today.minusDays(1);
        int streak = 0;
        while (set.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private int currentStreak(Long userId) {
        return currentStreak(dailyMapper.selectActiveDates(userId), StudystatRules.today());
    }

    private static Acc acc(Map<String, Acc> byKey, Long userId, Long courseId) {
        String key = userId + ":" + courseId;
        Acc acc = byKey.get(key);
        if (acc == null) {
            acc = new Acc(userId, courseId);
            byKey.put(key, acc);
        }
        return acc;
    }

    private static long nullToZero(Long value) {
        return value == null ? 0 : value;
    }

    private static int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static long nullToZeroLong(Integer value) {
        return value == null ? 0 : value;
    }

    /** 「用户 × 课程」事实累加器（日结内部使用） */
    private static final class Acc {
        final Long userId;
        final Long courseId;
        long seconds;
        long qa;
        long homework;
        long review;
        long judged;
        long correct;
        long judgedSeconds;

        Acc(Long userId, Long courseId) {
            this.userId = userId;
            this.courseId = courseId;
        }
    }
}
