package com.edu.aitutor.module.studystat.service;

import com.edu.aitutor.module.studystat.StudystatRules;
import com.edu.aitutor.module.studystat.entity.KnowledgeMastery;
import com.edu.aitutor.module.studystat.mapper.HomeworkFactReadMapper;
import com.edu.aitutor.module.studystat.mapper.KnowledgeMasteryMapper;
import com.edu.aitutor.module.studystat.mapper.model.KpInfoRow;
import com.edu.aitutor.module.studystat.mapper.model.KpJudgedRow;
import com.edu.aitutor.module.studystat.mapper.model.KpReviewRow;
import com.edu.aitutor.module.studystat.mapper.model.MasteryJoinRow;
import com.edu.aitutor.module.studystat.vo.MasteryViews.MasteryItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 知识点掌握度：全量重算与查询。
 *
 * <p>公式（《学情统计口径基线(成员D)》第 3 节第 9/10 条）：</p>
 * <pre>
 * 正确率   = 答对数 ÷ 已判题数 × 100        （is_correct 0/1/2，同提交同题取最新）
 * 复习完成 = 已完成 ÷ 复习任务总数 × 100
 * 练习系数 = min(已判题数, 20) ÷ 20 × 100    （20 题封顶，避免刷题拉满）
 * mastery  = 正确率×0.6 + 复习完成×0.2 + 练习系数×0.2，四舍五入取整，夹在 0～100
 * weak_flag = mastery < knowledge_point.mastery_threshold（默认 60）
 * </pre>
 * 只有「有已判题记录」的用户×知识点才会生成掌握度行；正确率是公式主项，无判题数据不编造分数。
 */
@Service
public class MasteryService {

    private static final Logger log = LoggerFactory.getLogger(MasteryService.class);

    /** 练习量封顶：练习系数达到 100% 需要的已判题数 */
    static final int VOLUME_CAP = 20;

    private final KnowledgeMasteryMapper masteryMapper;
    private final HomeworkFactReadMapper factMapper;

    public MasteryService(KnowledgeMasteryMapper masteryMapper, HomeworkFactReadMapper factMapper) {
        this.masteryMapper = masteryMapper;
        this.factMapper = factMapper;
    }

    /**
     * 全量重算所有「用户 × 知识点」的掌握度并 upsert。
     * 数据量按项目规模可控；交卷后的增量刷新二期再做（基线 #11）。
     *
     * @return 重算的行数
     */
    public int recompute() {
        Map<Long, KpInfoRow> kpInfo = masteryMapper.selectKpInfo().stream()
                .collect(Collectors.toMap(KpInfoRow::getKpId, k -> k));

        Map<String, KpAcc> byKey = new HashMap<>();
        for (KpJudgedRow row : factMapper.kpJudgedAll()) {
            KpAcc acc = acc(byKey, row.getUserId(), row.getKpId());
            acc.judged += nullToZero(row.getJudged());
            acc.correct += nullToZero(row.getCorrect());
            acc.judgedSeconds += nullToZero(row.getTotalSeconds());
        }
        for (KpReviewRow row : factMapper.kpReviewAll()) {
            KpAcc acc = acc(byKey, row.getUserId(), row.getKpId());
            acc.reviewTotal += nullToZero(row.getTotal());
            acc.reviewFinished += nullToZero(row.getFinished());
        }

        int rows = 0;
        for (KpAcc acc : byKey.values()) {
            if (acc.judged <= 0) {
                continue; // 无已判题数据：正确率无来源，不建行
            }
            KpInfoRow info = kpInfo.get(acc.kpId);
            if (info == null || info.getCourseId() == null) {
                continue; // 知识点已删除或缺少课程归属，跳过
            }
            BigDecimal accuracy = percent(acc.correct, acc.judged, 2);
            int review = percent(acc.reviewFinished, acc.reviewTotal, 0).intValue();
            int volume = percent(Math.min(acc.judged, VOLUME_CAP), VOLUME_CAP, 0).intValue();
            int mastery = masteryScore(accuracy, review, volume);
            int threshold = info.getMasteryThreshold() == null ? 60 : info.getMasteryThreshold();

            KnowledgeMastery row = new KnowledgeMastery();
            row.setUserId(acc.userId);
            row.setKpId(acc.kpId);
            row.setCourseId(info.getCourseId());
            row.setMasteryScore(mastery);
            row.setAccuracyRate(accuracy);
            row.setAvgAnswerSeconds(acc.judged > 0 ? (int) Math.round(acc.judgedSeconds * 1.0 / acc.judged) : null);
            row.setReviewCompletion(review);
            row.setExerciseTotal((int) acc.judged);
            row.setWeakFlag(mastery < threshold ? 1 : 0);
            row.setLastCalcAt(StudystatRules.now());
            row.setIsDeleted(0);
            masteryMapper.upsert(row);
            rows++;
        }
        log.info("掌握度重算完成：重算 {} 个用户知识点行", rows);
        return rows;
    }

    /** 学生掌握度列表（雷达图数据源） */
    public List<MasteryItem> list(Long userId, Long courseId, Boolean weakOnly) {
        return masteryMapper.selectByUser(userId, courseId, weakOnly).stream()
                .map(this::toItem)
                .collect(Collectors.toList());
    }

    private MasteryItem toItem(MasteryJoinRow row) {
        return new MasteryItem(
                row.getKpId(),
                row.getKpName(),
                row.getCourseId(),
                row.getMasteryScore(),
                row.getAccuracyRate(),
                row.getAvgAnswerSeconds(),
                row.getReviewCompletion(),
                row.getExerciseTotal(),
                row.getWeakFlag());
    }

    /**
     * 掌握度综合分：正确率×0.6 + 复习完成度×0.2 + 练习量系数×0.2，四舍五入取整并夹在 0～100。
     */
    static int masteryScore(BigDecimal accuracyRate, int reviewCompletion, int volumeFactor) {
        double score = accuracyRate.doubleValue() * 0.6
                + reviewCompletion * 0.2
                + volumeFactor * 0.2;
        return Math.max(0, Math.min(100, (int) Math.round(score)));
    }

    /** 百分比：分子 ÷ 分母 × 100，分母为 0 返回 0（掌握度公式里 0 贡献），scale 控制小数位 */
    static BigDecimal percent(long numerator, long denominator, int scale) {
        if (denominator <= 0) {
            return BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP);
        }
        return BigDecimal.valueOf(numerator * 100.0 / denominator).setScale(scale, RoundingMode.HALF_UP);
    }

    private static KpAcc acc(Map<String, KpAcc> byKey, Long userId, Long kpId) {
        String key = userId + ":" + kpId;
        KpAcc acc = byKey.get(key);
        if (acc == null) {
            acc = new KpAcc(userId, kpId);
            byKey.put(key, acc);
        }
        return acc;
    }

    private static long nullToZero(Long value) {
        return value == null ? 0 : value;
    }

    /** 「用户 × 知识点」事实累加器 */
    private static final class KpAcc {
        final Long userId;
        final Long kpId;
        long judged;
        long correct;
        long judgedSeconds;
        long reviewTotal;
        long reviewFinished;

        KpAcc(Long userId, Long kpId) {
            this.userId = userId;
            this.kpId = kpId;
        }
    }
}
