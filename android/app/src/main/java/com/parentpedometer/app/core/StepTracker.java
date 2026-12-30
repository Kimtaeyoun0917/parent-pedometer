package com.parentpedometer.app.core;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 만보기 걸음수 계산의 핵심 상태 기계.
 *
 * <p>Android 프레임워크에 의존하지 않는 순수 Java라 일반 JVM 단위 테스트로 검증한다.
 *
 * <ul>
 *   <li>{@code TYPE_STEP_COUNTER}: 부팅 이후 누적 걸음(재부팅 시 0으로 초기화)을 받아
 *       이전 측정값과의 차이(delta)를 오늘 걸음에 더한다.</li>
 *   <li>날짜가 바뀌면 지난 날짜의 걸음을 기록(history)에 보관하고 오늘 걸음을 0부터 다시 센다.
 *       자정을 걸쳐 측정값이 들어오면 걸음이 그 사이 시간에 고르게 생겼다고 보고
 *       자정 이후 시간 비율만큼만 오늘로 가져온다.</li>
 *   <li>재부팅(부팅 횟수 변경 또는 누적값 감소)을 감지하면 기준점(baseline)을 다시 잡는다.
 *       같은 날 재부팅이면 재부팅 이후 새로 쌓인 값(0부터)을 오늘 걸음에 더해
 *       재부팅 전 걸음을 잃지 않는다.</li>
 * </ul>
 */
public final class StepTracker {

    public static final int DEFAULT_GOAL = 5000;
    public static final int MIN_GOAL = 3000;
    public static final int MAX_GOAL = 10000;
    public static final int GOAL_STEP = 500;
    public static final int WEEK_DAYS = 7;
    public static final int KEEP_DAYS = 30;

    private static final String[] DAY_LABELS = {"월", "화", "수", "목", "금", "토", "일"};

    private final ZoneId zone;

    private LocalDate lastDate;      // 마지막으로 처리한 날짜 (null 이면 아직 첫 측정 전)
    private long lastSensorValue;    // 마지막 센서 원시값
    private int lastBootCount = -1;  // 마지막으로 본 부팅 횟수
    private long lastUpdateMillis;   // 마지막 측정 시각 (epoch ms)
    private long todaySteps;         // lastDate 의 걸음수
    private int goalSteps = DEFAULT_GOAL;
    private final TreeMap<LocalDate, Long> history = new TreeMap<>(); // lastDate 를 뺀 지난 날짜 기록

    public StepTracker(ZoneId zone) {
        this.zone = zone == null ? ZoneId.systemDefault() : zone;
    }

    public StepTracker() {
        this(ZoneId.systemDefault());
    }

    public LocalDate getLastDate() {
        return lastDate;
    }

    public long getLastSensorValue() {
        return lastSensorValue;
    }

    public int getLastBootCount() {
        return lastBootCount;
    }

    public long getLastUpdateMillis() {
        return lastUpdateMillis;
    }

    public long getTodaySteps() {
        return todaySteps;
    }

    public int getGoalSteps() {
        return goalSteps;
    }

    /** 기준점(첫 센서 측정)이 잡혔는지. */
    public boolean hasBaseline() {
        return lastDate != null;
    }

    /** 지난 날짜 기록의 읽기 전용 사본. */
    public Map<LocalDate, Long> getHistory() {
        return Collections.unmodifiableMap(new TreeMap<>(history));
    }

    /** 목표 걸음수 설정. 3,000~10,000보 범위로 자르고 500보 단위로 맞춘다. */
    public void setGoalSteps(int goal) {
        goalSteps = clampGoal(goal);
    }

    /** 목표를 한 단계(500보) 올리거나 내린다. direction: +1 / -1 */
    public int adjustGoal(int direction) {
        goalSteps = clampGoal(goalSteps + direction * GOAL_STEP);
        return goalSteps;
    }

    static int clampGoal(int goal) {
        int g = Math.max(MIN_GOAL, Math.min(MAX_GOAL, goal));
        g = Math.round(g / (float) GOAL_STEP) * GOAL_STEP;
        return Math.max(MIN_GOAL, Math.min(MAX_GOAL, g));
    }

    /**
     * TYPE_STEP_COUNTER 측정값 처리. 처리 뒤의 오늘 걸음수를 돌려준다.
     *
     * @param sensorValue 부팅 이후 누적 걸음 센서 원시값
     * @param today       기기의 오늘 날짜
     * @param bootCount   Settings.Global.BOOT_COUNT (모르면 -1)
     * @param nowMillis   현재 시각(epoch ms)
     */
    public long onCounterReading(long sensorValue, LocalDate today, int bootCount, long nowMillis) {
        if (lastDate == null) {
            // 첫 측정: 누적값은 부팅 이후 전체 걸음이라 오늘 걸음으로 쓸 수 없다. 기준점만 잡는다.
            lastDate = today;
            lastSensorValue = sensorValue;
            lastBootCount = bootCount;
            lastUpdateMillis = nowMillis;
            todaySteps = 0;
            return todaySteps;
        }
        if (today.isBefore(lastDate)) {
            // 사용자가 시계를 뒤로 돌린 경우: 이미 지난 날짜로 돌아가 기록을 망치지 않는다.
            today = lastDate;
        }
        if (today.isAfter(lastDate)) {
            boolean rebooted = bootCount != lastBootCount;
            boolean continuous = !rebooted && sensorValue >= lastSensorValue;
            long delta = continuous ? sensorValue - lastSensorValue : 0;
            archiveDay(today, nowMillis, delta, continuous);
            lastDate = today;
            lastSensorValue = sensorValue;
            lastBootCount = bootCount;
            lastUpdateMillis = nowMillis;
            return todaySteps;
        }
        // 같은 날짜
        long delta;
        if (bootCount != lastBootCount) {
            // 재부팅: 누적값이 0부터 다시 시작했다. 새로 읽힌 값 전체가 재부팅 이후 걸음 = 오늘 걸음.
            delta = Math.max(0, sensorValue);
        } else if (sensorValue >= lastSensorValue) {
            delta = sensorValue - lastSensorValue;
        } else {
            // 부팅 횟수를 읽지 못했는데 누적값이 줄었다 = 센서 리셋. 0부터 다시 쌓인 값으로 보정.
            delta = Math.max(0, sensorValue);
        }
        todaySteps += delta;
        lastSensorValue = sensorValue;
        lastBootCount = bootCount;
        lastUpdateMillis = nowMillis;
        return todaySteps;
    }

    /**
     * 자정 알람처럼 센서 측정 없이 날짜만 넘길 때 쓴다.
     * 지난 날짜 기록을 보관하고 오늘 걸음을 0으로 되돌린다.
     * 센서 기준점(lastSensorValue)은 그대로 두어 다음 측정의 차이가 오늘로 더해지게 한다.
     */
    public long forceDateRollover(LocalDate today, long nowMillis) {
        if (lastDate == null) {
            // 기준점 전에는 날짜를 옮기지 않는다(첫 측정이 기준점을 잡게 둔다).
            return todaySteps;
        }
        if (today.isAfter(lastDate)) {
            history.put(lastDate, todaySteps);
            todaySteps = 0;
            lastDate = today;
            lastUpdateMillis = nowMillis;
            pruneHistory(today);
        }
        return todaySteps;
    }

    /** TYPE_STEP_DETECTOR(걸음 한 번마다 1) 폴백용. */
    public long onStepDetected(LocalDate today, long nowMillis) {
        if (lastDate == null) {
            lastDate = today;
            todaySteps = 0;
        } else if (today.isAfter(lastDate)) {
            history.put(lastDate, todaySteps);
            todaySteps = 0;
            lastDate = today;
            pruneHistory(today);
        }
        todaySteps += 1;
        lastUpdateMillis = nowMillis;
        return todaySteps;
    }

    private void archiveDay(LocalDate today, long nowMillis, long delta, boolean continuous) {
        long daysBetween = ChronoUnit.DAYS.between(lastDate, today);
        long toToday = 0;
        long toYesterday = 0;
        if (continuous && delta > 0) {
            if (daysBetween == 1) {
                long midnight = today.atStartOfDay(zone).toInstant().toEpochMilli();
                if (lastUpdateMillis >= midnight) {
                    // 마지막 측정이 이미 오늘(자정 이후)이었다면 차이 전부가 오늘 걸음이다.
                    toToday = delta;
                } else if (nowMillis > lastUpdateMillis) {
                    // 마지막 측정과 이번 측정 사이에 자정이 끼어 있다.
                    // 걸음이 그 사이 시간에 고르게 생겼다고 보고 자정 이후 시간 비율만큼 오늘로 가져온다.
                    double span = (double) (nowMillis - lastUpdateMillis);
                    double afterMidnight = Math.max(0.0, Math.min(span, (double) (nowMillis - midnight)));
                    double fraction = afterMidnight / span;
                    toToday = Math.round(delta * fraction);
                    if (toToday > delta) {
                        toToday = delta;
                    }
                    toYesterday = delta - toToday;
                } else {
                    // 시각 정보가 이상하면 지난 날에 붙인다.
                    toYesterday = delta;
                }
            }
            // 여러 날을 건너뛴 차이는 어느 날의 걸음인지 알 수 없으므로 어느 쪽에도 더하지 않는다.
        }
        history.put(lastDate, todaySteps + toYesterday);
        todaySteps = toToday;
        pruneHistory(today);
    }

    private void pruneHistory(LocalDate today) {
        LocalDate cutoff = today.minusDays(KEEP_DAYS);
        while (!history.isEmpty() && history.firstKey().isBefore(cutoff)) {
            history.pollFirstEntry();
        }
        // 시계를 뒤로 돌린 경우 등으로 생긴 미래 날짜는 버린다.
        while (!history.isEmpty() && history.lastKey().isAfter(lastDate)) {
            history.pollLastEntry();
        }
    }

    /** 해당 날짜의 걸음수. 기록이 없으면 0. */
    public long getStepsFor(LocalDate date) {
        if (lastDate != null && date.equals(lastDate)) {
            return todaySteps;
        }
        Long v = history.get(date);
        return v == null ? 0L : v;
    }

    /** 오늘을 포함한 최근 7일 통계. */
    public WeeklyStats weeklyStats(LocalDate today) {
        List<DayStat> days = new ArrayList<>(WEEK_DAYS);
        long total = 0;
        long max = 0;
        for (int i = WEEK_DAYS - 1; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            long s = getStepsFor(d);
            if (s > max) {
                max = s;
            }
            total += s;
            days.add(new DayStat(d, dayLabel(d), s, d.equals(today)));
        }
        long avg = Math.round(total / (double) WEEK_DAYS);
        return new WeeklyStats(days, total, avg, max);
    }

    public static String dayLabel(LocalDate date) {
        return DAY_LABELS[date.getDayOfWeek().getValue() - 1];
    }

    // ---------------------------------------------------------------- 저장 형식

    /** SharedPreferences 에 그대로 넣을 수 있는 줄 단위 문자열로 바꾼다. */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("v=1\n");
        sb.append("lastDate=").append(lastDate == null ? "" : lastDate.toString()).append('\n');
        sb.append("lastSensor=").append(lastSensorValue).append('\n');
        sb.append("lastBoot=").append(lastBootCount).append('\n');
        sb.append("lastUpdate=").append(lastUpdateMillis).append('\n');
        sb.append("today=").append(todaySteps).append('\n');
        sb.append("goal=").append(goalSteps).append('\n');
        for (Map.Entry<LocalDate, Long> e : history.entrySet()) {
            sb.append("h=").append(e.getKey()).append(':').append(e.getValue()).append('\n');
        }
        return sb.toString();
    }

    public static StepTracker deserialize(String text, ZoneId zone) {
        StepTracker t = new StepTracker(zone);
        if (text == null) {
            return t;
        }
        for (String line : text.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = line.substring(eq + 1).trim();
            try {
                switch (key) {
                    case "lastDate":
                        if (!value.isEmpty()) {
                            t.lastDate = LocalDate.parse(value);
                        }
                        break;
                    case "lastSensor":
                        t.lastSensorValue = Long.parseLong(value);
                        break;
                    case "lastBoot":
                        t.lastBootCount = Integer.parseInt(value);
                        break;
                    case "lastUpdate":
                        t.lastUpdateMillis = Long.parseLong(value);
                        break;
                    case "today":
                        t.todaySteps = Math.max(0, Long.parseLong(value));
                        break;
                    case "goal":
                        t.goalSteps = clampGoal(Integer.parseInt(value));
                        break;
                    case "h": {
                        int c = value.indexOf(':');
                        if (c > 0) {
                            LocalDate d = LocalDate.parse(value.substring(0, c));
                            long s = Math.max(0, Long.parseLong(value.substring(c + 1)));
                            t.history.put(d, s);
                        }
                        break;
                    }
                    default:
                        break;
                }
            } catch (RuntimeException ignored) {
                // 망가진 줄은 건너뛴다.
            }
        }
        return t;
    }
}
