package com.edu.aitutor.module.studystat;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 时区与周期规则单测（基线 1.1）。
 */
class StudystatRulesTest {

    @Test
    void dayRangeIsHalfOpenBeijingDay() {
        LocalDate date = LocalDate.of(2026, 12, 11);
        LocalDateTime[] range = StudystatRules.dayRange(date);

        assertThat(range[0]).isEqualTo(LocalDateTime.of(2026, 12, 11, 0, 0));
        assertThat(range[1]).isEqualTo(LocalDateTime.of(2026, 12, 12, 0, 0));
    }

    @Test
    void dateBelongsToBeijingCalendarDay() {
        // 北京时间 2026-12-11 00:30，UTC 仍是 12-10；归属必须按北京算
        LocalDateTime beijingEarlyMorning = LocalDateTime.of(2026, 12, 11, 0, 30);
        assertThat(StudystatRules.dateOf(beijingEarlyMorning)).isEqualTo(LocalDate.of(2026, 12, 11));
    }

    @Test
    void weekRangeAlwaysMondayToSunday() {
        // 2026-12-09 是周三，所在周为 12-07（周一）～ 12-13（周日）
        LocalDate[] week = StudystatRules.weekRange(LocalDate.of(2026, 12, 9));
        assertThat(week[0]).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(week[1]).isEqualTo(LocalDate.of(2026, 12, 13));

        // 周一当天：自身就是周期起点
        LocalDate[] week2 = StudystatRules.weekRange(LocalDate.of(2026, 12, 7));
        assertThat(week2[0]).isEqualTo(LocalDate.of(2026, 12, 7));
    }
}
