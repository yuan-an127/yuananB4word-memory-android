package com.zsy.wordmemoryapp;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * 学习统计模型单元测试：验证掌握率、记住率的边界计算。
 */
public class WordStatsTest {

    @Test
    public void zeroStats_doNotDivideByZero() {
        WordStats stats = new WordStats(0, 0, 0, 0, 0, 0);
        assertEquals(0, stats.getMasteryPercent());
        assertEquals(0, stats.getAccuracyPercent());
    }

    @Test
    public void masteryPercent_isRoundedRatio() {
        WordStats stats = new WordStats(25, 6, 3, 10, 8, 2);
        assertEquals(24, stats.getMasteryPercent());
        assertEquals(3, stats.getDue());
        assertEquals(2, stats.getTodayReviewed());
    }

    @Test
    public void accuracyPercent_usesKnownOverReviewed() {
        WordStats stats = new WordStats(10, 5, 0, 8, 6, 1);
        assertEquals(75, stats.getAccuracyPercent());
    }
}
