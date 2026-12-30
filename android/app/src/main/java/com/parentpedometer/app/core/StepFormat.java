package com.parentpedometer.app.core;

import java.util.Locale;

/** 화면·위젯에 보여 줄 숫자와 막대 비율 계산. */
public final class StepFormat {

    private StepFormat() {
    }

    /** 6,240 처럼 천 단위 쉼표를 붙인다. */
    public static String formatSteps(long steps) {
        if (steps < 0) {
            steps = 0;
        }
        return String.format(Locale.KOREA, "%,d", steps);
    }

    /** 위젯의 좁은 칸에 넣는 걸음수. 1만 이상은 1.2만 처럼 줄인다. */
    public static String widgetSteps(long steps) {
        if (steps < 0) {
            steps = 0;
        }
        if (steps < 10000) {
            return formatSteps(steps);
        }
        return String.format(Locale.KOREA, "%.1f만", steps / 10000.0);
    }

    /** 한 걸음 70cm 로 계산한 거리(km). */
    public static double distanceKm(long steps) {
        if (steps < 0) {
            steps = 0;
        }
        return steps * 0.0007;
    }

    public static String distanceText(long steps) {
        return String.format(Locale.KOREA, "%.1f", distanceKm(steps));
    }

    /** 걷기 칼로리(kcal). 대략 한 걸음 0.04kcal. */
    public static long calories(long steps) {
        if (steps < 0) {
            steps = 0;
        }
        return Math.round(steps * 0.04);
    }

    /** 목표 대비 달성률(%). 100을 넘을 수 있다. */
    public static int goalPercent(long steps, int goal) {
        if (goal <= 0) {
            goal = 1;
        }
        return (int) Math.round(steps * 100.0 / goal);
    }

    /** 막대그래프 최대 눈금: 목표와 이번 주 최고 기록 중 큰 값(최소 1,000). */
    public static long chartScale(WeeklyStats week, int goal) {
        long scale = Math.max(goal, week == null ? 0 : week.max);
        return Math.max(scale, 1000);
    }

    /** 0~10000 범위의 막대 높이 비율(10000 = 눈금 끝까지). */
    public static int barLevel(long steps, long scale) {
        if (steps <= 0) {
            return 0;
        }
        if (scale <= 0) {
            scale = 1;
        }
        long level = Math.round(steps * 10000.0 / scale);
        if (level > 10000) {
            level = 10000;
        }
        return (int) level;
    }
}
