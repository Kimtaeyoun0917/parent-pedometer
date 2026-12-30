package com.parentpedometer.app.core;

import java.time.LocalDate;

/** 주간 통계의 하루치 기록. */
public final class DayStat {
    public final LocalDate date;
    public final String dayLabel; // 월, 화, 수, 목, 금, 토, 일
    public final long steps;
    public final boolean today;

    public DayStat(LocalDate date, String dayLabel, long steps, boolean today) {
        this.date = date;
        this.dayLabel = dayLabel;
        this.steps = steps;
        this.today = today;
    }
}
