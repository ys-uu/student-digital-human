package com.edu.aitutor.module.studystat;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 学情统计口径的统一规则（《学情统计口径基线(成员D)》第 1.1 节）。
 *
 * <p>三条硬规则：</p>
 * <ul>
 *   <li>业务时区固定 Asia/Shanghai，所有日期归属由应用层计算，SQL 不依赖 curdate()/now()；</li>
 *   <li>统计区间左闭右开 [from, until)，日统计 = [当日 00:00, 次日 00:00)；</li>
 *   <li>周报周期为周一～周日，period_start = 周一。</li>
 * </ul>
 */
public final class StudystatRules {

    /** 业务时区：与 HomeworkRules.ZONE 保持一致 */
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    /** 日结允许重算的最大回看天数，防止一次性拉全表 */
    public static final int MAX_RECALC_DAYS_BACK = 92;

    private StudystatRules() {
    }

    /** 当前北京时间 */
    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }

    /** 今天的北京自然日 */
    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    /**
     * 某一天的业务区间：[date 00:00, date+1 00:00)，左闭右开。
     *
     * @return [from, until) 两个端点，from 与 until 均在 Asia/Shanghai
     */
    public static LocalDateTime[] dayRange(LocalDate date) {
        LocalDateTime from = date.atStartOfDay();
        return new LocalDateTime[]{from, from.plusDays(1)};
    }

    /**
     * 日期归属：任意时刻落在哪个统计日（Asia/Shanghai）。
     */
    public static LocalDate dateOf(LocalDateTime time) {
        return time == null ? null : time.atZone(ZONE).toLocalDate();
    }

    /**
     * 周报周期：date 所在周的周一～周日。
     *
     * @return [周一, 周日]
     */
    public static LocalDate[] weekRange(LocalDate date) {
        LocalDate monday = date.with(DayOfWeek.MONDAY);
        return new LocalDate[]{monday, monday.plusDays(6)};
    }
}
