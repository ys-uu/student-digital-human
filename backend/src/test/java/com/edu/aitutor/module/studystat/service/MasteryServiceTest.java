package com.edu.aitutor.module.studystat.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 掌握度公式口径单测（基线 #9/#10）。
 */
class MasteryServiceTest {

    @Test
    void masteryScoreWeightsThreeFactorsAndClamps() {
        // 全满：100×0.6 + 100×0.2 + 100×0.2 = 100
        assertThat(MasteryService.masteryScore(new BigDecimal("100.00"), 100, 100)).isEqualTo(100);
        // 正确率 80、复习 50、练习量 50：48 + 10 + 10 = 68
        assertThat(MasteryService.masteryScore(new BigDecimal("80.00"), 50, 50)).isEqualTo(68);
        // 全 0 不得低于 0
        assertThat(MasteryService.masteryScore(new BigDecimal("0.00"), 0, 0)).isZero();
    }

    @Test
    void percentReturnsZeroWhenDenominatorMissing() {
        assertThat(MasteryService.percent(5, 0, 2)).isEqualByComparingTo("0.00");
        assertThat(MasteryService.percent(1, 3, 2)).isEqualByComparingTo("33.33");
    }

    @Test
    void volumeFactorCapsAtTwentyQuestions() {
        // 已判 5 题 → 练习系数 25%；封顶 20 题 → 100%
        assertThat(MasteryService.percent(5, MasteryService.VOLUME_CAP, 0)).isEqualByComparingTo("25");
        assertThat(MasteryService.percent(MasteryService.VOLUME_CAP, MasteryService.VOLUME_CAP, 0))
                .isEqualByComparingTo("100");
    }
}
