package com.parentpedometer.app.core;

import java.util.List;

/** 최근 7일(오늘 포함) 통계. */
public final class WeeklyStats {
    public final List<DayStat> days; // 오래된 날 → 오늘 순서, 7개
    public final long total;
    public final long average; // 7일 평균(반올림)
    public final long max;

    public WeeklyStats(List<DayStat> days, long total, long average, long max) {
        this.days = days;
        this.total = total;
        this.average = average;
        this.max = max;
    }
}
