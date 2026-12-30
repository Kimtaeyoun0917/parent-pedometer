package com.parentpedometer.app.core;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * StepTracker / StepFormat 단위 테스트.
 *
 * 외부 라이브러리 없이 일반 JVM 에서 실행한다: tests/run-tests.sh
 */
public final class StepTrackerTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate D = LocalDate.of(2026, 12, 30); // 수요일
    private static final LocalDate D1 = D.minusDays(1);            // 화요일 12/29

    private static int passed = 0;
    private static int failed = 0;
    private static final List<String> failures = new ArrayList<>();

    interface Case {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        run("첫 측정은 기준점만 잡고 걸음을 세지 않는다", StepTrackerTest::testFirstReadingBaseline);
        run("같은 날 누적값 차이를 더하고 같은 값은 다시 세지 않는다", StepTrackerTest::testSameDayAccumulation);
        run("같은 날 센서가 줄면(부팅 횟수 동일) 0부터 다시 쌓인 값으로 보정한다", StepTrackerTest::testSensorResetSameDay);
        run("같은 날 재부팅은 부팅 횟수로 감지해 새 누적값 전체를 오늘로 더한다", StepTrackerTest::testRebootByBootCount);
        run("부팅 횟수를 모르는 기기(-1)에서도 누적값 감소로 재부팅을 보정한다", StepTrackerTest::testUnknownBootCount);
        run("날짜가 바뀌면 지난 날을 보관하고 오늘은 0부터 다시 센다", StepTrackerTest::testDateRolloverNoSteps);
        run("자정을 걸친 차이는 자정 이후 시간 비율만큼 오늘로 나눈다", StepTrackerTest::testMidnightCrossingSplit);
        run("자정을 건넌 긴 공백도 시간 비율로 나눈다", StepTrackerTest::testMidnightCrossingLongGap);
        run("날짜가 바뀌며 재부팅되면 알 수 없는 차이는 버리고 기준점을 다시 잡는다", StepTrackerTest::testDateRolloverWithReboot);
        run("여러 날을 건너뛴 차이는 어느 날에도 더하지 않는다", StepTrackerTest::testMultiDayGapDropsDelta);
        run("자정 알람(forceDateRollover)은 지난 날을 보관하고 오늘을 0으로 되돌린다", StepTrackerTest::testForceDateRollover);
        run("기준점 전에는 forceDateRollover 가 날짜를 옮기지 않는다", StepTrackerTest::testForceRolloverBeforeBaseline);
        run("같은 날짜의 forceDateRollover 는 아무것도 바꾸지 않는다", StepTrackerTest::testForceRolloverSameDayNoop);
        run("TYPE_STEP_DETECTOR 폴백은 한 걸음씩 세고 날짜를 넘긴다", StepTrackerTest::testStepDetectorFallback);
        run("시계를 뒤로 돌려도 기록을 망치지 않는다", StepTrackerTest::testClockBackwardIgnored);
        run("주간 통계: 최근 7일 날짜·요일·합계·평균·최고·오늘 표시", StepTrackerTest::testWeeklyStatsSevenDays);
        run("기록이 없는 날은 0으로 채워 7일을 만든다", StepTrackerTest::testWeeklyStatsEmpty);
        run("기록은 30일만 보관한다", StepTrackerTest::testHistoryPrunedTo30Days);
        run("저장 문자열 왕복(직렬화) 뒤에도 상태와 다음 계산이 같다", StepTrackerTest::testSerializeRoundTrip);
        run("망가진 저장 문자열은 안전하게 기본값으로 돌아간다", StepTrackerTest::testDeserializeGarbage);
        run("목표 걸음수는 3,000~10,000보, 500보 단위로 제한된다", StepTrackerTest::testGoalBounds);
        run("숫자·거리·칼로리·달성률 표시", StepTrackerTest::testStepFormat);
        run("막대그래프 눈금과 높이 비율", StepTrackerTest::testBarLevelAndScale);

        System.out.println();
        System.out.println("=========================================");
        System.out.println("  통과 " + passed + "건 · 실패 " + failed + "건 (총 " + (passed + failed) + "건)");
        System.out.println("=========================================");
        if (failed > 0) {
            for (String f : failures) {
                System.out.println("  FAIL: " + f);
            }
            System.exit(1);
        }
    }

    private static void run(String name, Case c) {
        try {
            c.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            failures.add(name + " → " + t.getMessage());
            System.out.println("[FAIL] " + name + " → " + t.getMessage());
        }
    }

    // ------------------------------------------------------------ helpers

    private static long ms(LocalDate d, int hour, int minute) {
        return d.atTime(hour, minute).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static long ms(LocalDate d, int hour, int minute, int second) {
        return d.atTime(hour, minute, second).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static void assertEq(long expected, long actual, String what) {
        if (expected != actual) {
            throw new AssertionError(what + ": 기대 " + expected + ", 실제 " + actual);
        }
    }

    private static void assertEq(Object expected, Object actual, String what) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(what + ": 기대 " + expected + ", 실제 " + actual);
        }
    }

    private static void assertTrue(boolean cond, String what) {
        if (!cond) {
            throw new AssertionError(what);
        }
    }

    // ------------------------------------------------------------ tests

    static void testFirstReadingBaseline() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(12345, D, 3, ms(D, 9, 0)), "첫 측정 오늘 걸음");
        assertEq(12345, t.getLastSensorValue(), "기준점");
        assertEq(0, t.getTodaySteps(), "오늘 걸음");
        assertTrue(t.hasBaseline(), "기준점 확보");
        assertEq(55, t.onCounterReading(12400, D, 3, ms(D, 9, 5)), "다음 측정 차이");
    }

    static void testSameDayAccumulation() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(1000, D, 1, ms(D, 8, 0)), "기준");
        assertEq(100, t.onCounterReading(1100, D, 1, ms(D, 8, 10)), "차이 100");
        assertEq(100, t.onCounterReading(1100, D, 1, ms(D, 8, 11)), "같은 값은 다시 세지 않음");
        assertEq(500, t.onCounterReading(1500, D, 1, ms(D, 9, 0)), "누적 500");
    }

    static void testSensorResetSameDay() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(10000, D, 4, ms(D, 10, 0)), "기준");
        assertEq(500, t.onCounterReading(500, D, 4, ms(D, 15, 0)), "리셋 뒤 새 누적값 500");
        assertEq(650, t.onCounterReading(650, D, 4, ms(D, 15, 10)), "이어서 150");
    }

    static void testRebootByBootCount() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(50, D, 5, ms(D, 8, 0)), "기준");
        assertEq(200, t.onCounterReading(250, D, 5, ms(D, 9, 0)), "재부팅 전 200");
        // 부팅 횟수가 바뀌면 값이 이전보다 커도 새 누적값 전체가 재부팅 이후 걸음이다.
        assertEq(500, t.onCounterReading(300, D, 6, ms(D, 10, 0)), "재부팅 뒤 300 추가");
        assertEq(560, t.onCounterReading(360, D, 6, ms(D, 10, 10)), "이어서 60");
    }

    static void testUnknownBootCount() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(1000, D, -1, ms(D, 9, 0)), "기준");
        assertEq(200, t.onCounterReading(1200, D, -1, ms(D, 9, 5)), "차이 200");
        assertEq(500, t.onCounterReading(300, D, -1, ms(D, 10, 0)), "값 감소 → 300 더함");
    }

    static void testDateRolloverNoSteps() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(9000, D1, 2, ms(D1, 22, 0)), "기준");
        assertEq(500, t.onCounterReading(9500, D1, 2, ms(D1, 22, 30)), "어제 500");
        assertEq(0, t.onCounterReading(9500, D, 2, ms(D, 0, 10)), "자정 뒤 오늘 0");
        assertEq(500, t.getStepsFor(D1), "어제 기록 보관");
        assertEq(0, t.getTodaySteps(), "오늘 걸음");
        assertEq(D, t.getLastDate(), "날짜 이동");
        assertEq(60, t.onCounterReading(9560, D, 2, ms(D, 7, 0)), "오늘 60");
    }

    static void testMidnightCrossingSplit() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(8000, D1, 2, ms(D1, 23, 40)), "기준");
        assertEq(1000, t.onCounterReading(9000, D1, 2, ms(D1, 23, 50)), "어제 1000");
        // 23:50 → 00:10 (20분), 이 중 자정 이후 10분 = 50% → 100걸음 중 50은 오늘, 50은 어제.
        assertEq(50, t.onCounterReading(9100, D, 2, ms(D, 0, 10)), "오늘 50");
        assertEq(1050, t.getStepsFor(D1), "어제 1050");
    }

    static void testMidnightCrossingLongGap() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(9000, D1, 2, ms(D1, 21, 0)), "기준");
        assertEq(600, t.onCounterReading(9600, D1, 2, ms(D1, 22, 0)), "어제 600");
        // 22:00 → 07:00 (9시간), 자정 이후 7시간 = 7/9 → 600 * 7/9 = 466.67 → 467 오늘, 133 어제.
        assertEq(467, t.onCounterReading(10200, D, 2, ms(D, 7, 0)), "오늘 467");
        assertEq(733, t.getStepsFor(D1), "어제 733");
    }

    static void testDateRolloverWithReboot() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(9000, D1, 2, ms(D1, 22, 0)), "기준");
        assertEq(500, t.onCounterReading(9500, D1, 2, ms(D1, 22, 30)), "어제 500");
        assertEq(0, t.onCounterReading(200, D, 3, ms(D, 8, 0)), "재부팅+날짜변경 → 오늘 0");
        assertEq(500, t.getStepsFor(D1), "어제는 그대로 500");
        assertEq(200, t.getLastSensorValue(), "새 기준점 200");
        assertEq(120, t.onCounterReading(320, D, 3, ms(D, 8, 10)), "오늘 120");
    }

    static void testMultiDayGapDropsDelta() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(9000, D1, 2, ms(D1, 22, 0)), "기준");
        assertEq(500, t.onCounterReading(9500, D1, 2, ms(D1, 22, 30)), "어제 500");
        LocalDate d4 = D1.plusDays(3);
        assertEq(0, t.onCounterReading(11000, d4, 2, ms(d4, 10, 0)), "건너뛴 날의 차이는 버림");
        assertEq(500, t.getStepsFor(D1), "어제 기록은 그대로");
        assertEq(0, t.getStepsFor(D1.plusDays(1)), "중간 날 0");
        assertEq(0, t.getStepsFor(D1.plusDays(2)), "중간 날 0");
        assertEq(100, t.onCounterReading(11100, d4, 2, ms(d4, 10, 5)), "새 날 100");
    }

    static void testForceDateRollover() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(9000, D1, 2, ms(D1, 21, 0)), "기준");
        assertEq(500, t.onCounterReading(9500, D1, 2, ms(D1, 22, 0)), "어제 500");
        assertEq(0, t.forceDateRollover(D, ms(D, 0, 0, 5)), "자정 알람 → 오늘 0");
        assertEq(500, t.getStepsFor(D1), "어제 보관");
        assertEq(9500, t.getLastSensorValue(), "기준점 유지");
        assertEq(100, t.onCounterReading(9600, D, 2, ms(D, 7, 0)), "다음 측정 차이는 오늘로");
    }

    static void testForceRolloverBeforeBaseline() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.forceDateRollover(D, ms(D, 9, 0)), "기준 전 롤오버");
        assertTrue(t.getLastDate() == null, "날짜를 옮기지 않음");
        assertEq(0, t.onCounterReading(5000, D, 1, ms(D, 9, 5)), "첫 측정은 기준점만");
        assertEq(0, t.getTodaySteps(), "누적값을 오늘로 세지 않음");
        assertEq(50, t.onCounterReading(5050, D, 1, ms(D, 9, 10)), "그 뒤 차이 50");
    }

    static void testForceRolloverSameDayNoop() {
        StepTracker t = new StepTracker(ZONE);
        t.onCounterReading(1000, D, 1, ms(D, 8, 0));
        t.onCounterReading(1400, D, 1, ms(D, 9, 0));
        assertEq(400, t.forceDateRollover(D, ms(D, 12, 0)), "같은 날은 그대로");
        assertEq(400, t.getTodaySteps(), "오늘 400 유지");
    }

    static void testStepDetectorFallback() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(1, t.onStepDetected(D1, ms(D1, 22, 0)), "1");
        assertEq(2, t.onStepDetected(D1, ms(D1, 22, 1)), "2");
        assertEq(3, t.onStepDetected(D1, ms(D1, 22, 2)), "3");
        assertEq(1, t.onStepDetected(D, ms(D, 0, 1)), "날짜 변경 뒤 1");
        assertEq(3, t.getStepsFor(D1), "어제 3");
        assertEq(2, t.onStepDetected(D, ms(D, 0, 2)), "2");
    }

    static void testClockBackwardIgnored() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(0, t.onCounterReading(1000, D, 1, ms(D, 9, 0)), "기준");
        assertEq(500, t.onCounterReading(1500, D, 1, ms(D, 10, 0)), "500");
        assertEq(600, t.onCounterReading(1600, D.minusDays(1), 1, ms(D, 10, 5)), "뒤로 간 날짜는 무시");
        assertEq(D, t.getLastDate(), "날짜 유지");
    }

    static void testWeeklyStatsSevenDays() {
        StepTracker t = new StepTracker(ZONE);
        LocalDate d0 = D.minusDays(8);
        long[] amounts = {100, 200, 300, 400, 500, 600, 700, 800, 900}; // d0..D (9일)
        long sensor = 1000;
        t.onCounterReading(sensor, d0, 1, ms(d0, 9, 0)); // 기준점
        for (int i = 0; i < amounts.length; i++) {
            LocalDate d = d0.plusDays(i);
            if (i > 0) {
                t.forceDateRollover(d, ms(d, 0, 0, 5));
            }
            sensor += amounts[i];
            assertEq(amounts[i], t.onCounterReading(sensor, d, 1, ms(d, 12, 0)), d + " 걸음");
        }
        WeeklyStats ws = t.weeklyStats(D);
        assertEq(7, ws.days.size(), "7일");
        String[] expectedLabels = {"목", "금", "토", "일", "월", "화", "수"};
        long[] expectedSteps = {300, 400, 500, 600, 700, 800, 900};
        for (int i = 0; i < 7; i++) {
            DayStat s = ws.days.get(i);
            LocalDate expectedDate = D.minusDays(6 - i);
            assertEq(expectedDate, s.date, "날짜 " + i);
            assertEq(expectedLabels[i], s.dayLabel, "요일 " + i);
            assertEq(expectedSteps[i], s.steps, "걸음 " + i);
            assertEq(i == 6, s.today, "오늘 표시 " + i);
        }
        assertEq(4200, ws.total, "주간 합계");
        assertEq(600, ws.average, "일평균");
        assertEq(900, ws.max, "최고");
        // 8일 전(주간 밖)은 통계에서 빠진다.
        assertEq(200, t.getStepsFor(D.minusDays(7)), "8일 전 기록");
        assertEq(0, t.getStepsFor(D.minusDays(10)), "기록 없는 날");
    }

    static void testWeeklyStatsEmpty() {
        StepTracker t = new StepTracker(ZONE);
        WeeklyStats ws = t.weeklyStats(D);
        assertEq(7, ws.days.size(), "7일");
        assertEq(0, ws.total, "합계 0");
        assertEq(0, ws.average, "평균 0");
        assertEq(0, ws.max, "최고 0");
        assertTrue(ws.days.get(6).today, "마지막이 오늘");
        for (DayStat s : ws.days) {
            assertEq(0, s.steps, "걸음 0");
        }
    }

    static void testHistoryPrunedTo30Days() {
        StepTracker t = new StepTracker(ZONE);
        LocalDate start = D.minusDays(40);
        long sensor = 500;
        t.onCounterReading(sensor, start, 1, ms(start, 9, 0));
        for (int i = 0; i <= 40; i++) {
            LocalDate d = start.plusDays(i);
            if (i > 0) {
                t.forceDateRollover(d, ms(d, 0, 0, 5));
            }
            sensor += 100;
            t.onCounterReading(sensor, d, 1, ms(d, 12, 0));
        }
        assertEq(100, t.getStepsFor(D.minusDays(30)), "30일 전은 보관");
        assertEq(0, t.getStepsFor(D.minusDays(31)), "31일 전은 삭제");
        Map<LocalDate, Long> h = t.getHistory();
        assertTrue(h.size() <= 31, "기록 수 " + h.size());
        for (LocalDate date : h.keySet()) {
            assertTrue(!date.isBefore(D.minusDays(30)), "오래된 기록 남음: " + date);
        }
    }

    static void testSerializeRoundTrip() {
        StepTracker t = new StepTracker(ZONE);
        t.setGoalSteps(6500);
        LocalDate d0 = D.minusDays(3);
        long sensor = 4000;
        t.onCounterReading(sensor, d0, 7, ms(d0, 9, 0));
        for (int i = 0; i <= 3; i++) {
            LocalDate d = d0.plusDays(i);
            if (i > 0) {
                t.forceDateRollover(d, ms(d, 0, 0, 5));
            }
            sensor += 250;
            t.onCounterReading(sensor, d, 7, ms(d, 12, 0));
        }
        String saved = t.serialize();

        StepTracker r = StepTracker.deserialize(saved, ZONE);
        assertEq(t.getTodaySteps(), r.getTodaySteps(), "오늘 걸음");
        assertEq(t.getLastDate(), r.getLastDate(), "날짜");
        assertEq(t.getLastSensorValue(), r.getLastSensorValue(), "센서값");
        assertEq(t.getLastBootCount(), r.getLastBootCount(), "부팅 횟수");
        assertEq(t.getLastUpdateMillis(), r.getLastUpdateMillis(), "측정 시각");
        assertEq(t.getGoalSteps(), r.getGoalSteps(), "목표");
        for (int i = 0; i <= 3; i++) {
            LocalDate d = d0.plusDays(i);
            assertEq(t.getStepsFor(d), r.getStepsFor(d), d + " 기록");
        }
        // 이어지는 측정도 같게 계산된다.
        assertEq(t.onCounterReading(sensor + 50, D, 7, ms(D, 13, 0)),
                r.onCounterReading(sensor + 50, D, 7, ms(D, 13, 0)), "다음 측정");
        // null 이면 기본 상태
        StepTracker fresh = StepTracker.deserialize(null, ZONE);
        assertEq(StepTracker.DEFAULT_GOAL, fresh.getGoalSteps(), "기본 목표");
        assertTrue(!fresh.hasBaseline(), "기준점 없음");
    }

    static void testDeserializeGarbage() {
        StepTracker t = StepTracker.deserialize("v=1\nlastDate=이상한날짜\ntoday=abc\ngoal=99999\nh=broken\n\nlastSensor=77", ZONE);
        assertEq(StepTracker.MAX_GOAL, t.getGoalSteps(), "목표 보정");
        assertEq(77, t.getLastSensorValue(), "정상 줄은 읽음");
        assertTrue(!t.hasBaseline(), "망가진 날짜는 버림");
        assertEq(0, t.getTodaySteps(), "오늘 걸음 기본값");
    }

    static void testGoalBounds() {
        StepTracker t = new StepTracker(ZONE);
        assertEq(5000, t.getGoalSteps(), "기본 5,000");
        t.setGoalSteps(1000);
        assertEq(3000, t.getGoalSteps(), "최소 3,000");
        t.setGoalSteps(99999);
        assertEq(10000, t.getGoalSteps(), "최대 10,000");
        t.setGoalSteps(5600);
        assertEq(5500, t.getGoalSteps(), "500 단위 내림");
        t.setGoalSteps(5800);
        assertEq(6000, t.getGoalSteps(), "500 단위 올림");
        t.setGoalSteps(10000);
        assertEq(10000, t.adjustGoal(+1), "+1 최대 유지");
        t.setGoalSteps(3000);
        assertEq(3000, t.adjustGoal(-1), "-1 최소 유지");
        assertEq(3500, t.adjustGoal(+1), "+1 → 3,500");
        assertEq(3000, t.adjustGoal(-1), "-1 → 3,000");
    }

    static void testStepFormat() {
        assertEq("0", StepFormat.formatSteps(0), "0");
        assertEq("6,240", StepFormat.formatSteps(6240), "쉼표");
        assertEq("1,234,567", StepFormat.formatSteps(1234567), "큰 수");
        assertEq("-", "-", "skip");
        assertEq("0", StepFormat.formatSteps(-5), "음수는 0");
        assertEq("6,240", StepFormat.widgetSteps(6240), "위젯 1만 미만");
        assertEq("9,999", StepFormat.widgetSteps(9999), "위젯 9,999");
        assertEq("1.0만", StepFormat.widgetSteps(10000), "위젯 1만");
        assertEq("1.2만", StepFormat.widgetSteps(12345), "위젯 1.2만");
        assertEq("4.4", StepFormat.distanceText(6240), "거리 km");
        assertEq("0.0", StepFormat.distanceText(0), "거리 0");
        assertEq(250, StepFormat.calories(6240), "칼로리");
        assertEq(0, StepFormat.calories(0), "칼로리 0");
        assertEq(400, StepFormat.calories(10000), "칼로리 1만");
        assertEq(125, StepFormat.goalPercent(6240, 5000), "달성률 125%");
        assertEq(50, StepFormat.goalPercent(2500, 5000), "달성률 50%");
        assertEq(0, StepFormat.goalPercent(0, 5000), "달성률 0%");
    }

    static void testBarLevelAndScale() {
        assertEq(0, StepFormat.barLevel(0, 5000), "0걸음");
        assertEq(10000, StepFormat.barLevel(5000, 5000), "눈금 끝");
        assertEq(5000, StepFormat.barLevel(2500, 5000), "절반");
        assertEq(10000, StepFormat.barLevel(8000, 5000), "초과는 10000으로 자름");
        assertEq(0, StepFormat.barLevel(-10, 5000), "음수 0");

        StepTracker t = new StepTracker(ZONE);
        WeeklyStats ws = t.weeklyStats(D); // 모두 0
        assertEq(5000, StepFormat.chartScale(ws, 5000), "목표가 눈금");
        t.onCounterReading(1000, D, 1, ms(D, 8, 0));
        t.onCounterReading(9000, D, 1, ms(D, 9, 0)); // 오늘 8000
        assertEq(8000, StepFormat.chartScale(t.weeklyStats(D), 5000), "주간 최고가 눈금");
        assertEq(8000, StepFormat.chartScale(t.weeklyStats(D), 7000), "주간 최고가 목표보다 크면 주간 최고");
        assertEq(10000, StepFormat.chartScale(t.weeklyStats(D), 10000), "목표가 더 크면 목표");
        assertEq(1000, StepFormat.chartScale(null, 0), "최소 눈금 1,000");
    }
}
