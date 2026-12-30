package com.parentpedometer.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import android.widget.RemoteViews;

import com.parentpedometer.app.core.DayStat;
import com.parentpedometer.app.core.StepFormat;
import com.parentpedometer.app.core.StepTracker;
import com.parentpedometer.app.core.WeeklyStats;

import java.time.LocalDate;
import java.util.List;

/**
 * 4×2 홈 화면 위젯.
 *
 * 왼쪽 끝에 오늘 걸음수(큰 숫자·목표 진행), 오른쪽에 최근 7일 요일별 막대그래프와 걸음수를 보여 준다.
 * 위젯을 누르면 앱이 열린다.
 */
public class PedometerWidgetProvider extends AppWidgetProvider {

    private static final String TAG = "PedometerWidget";

    // 위젯 레이아웃(widget_pedometer.xml)은 RemoteViews 로만 inflate 된다.
    // @RemoteView 가 붙지 않은 android.view.View 같은 클래스는 넣지 말 것
    // (넣으면 런처가 "Class not allowed to be inflated" 를 내고 "위젯을 불러올 수 없습니다." 로 바뀐다).
    // 허용: LinearLayout, TextView, ImageView, ProgressBar.

    private static final int BAR_WIDTH_DP = 10;
    private static final int BAR_HEIGHT_DP = 40;
    // 화면 밀도가 비정상적으로 커도 막대 비트맵 한 장이 메모리를 잡아먹지 않게 상한을 둔다.
    // (xxhdpi 3.0배: 30×120px 약 14KB, xxxhdpi 4.0배: 40×160px 약 26KB — 7장이어도 180KB 남짓)
    private static final int BAR_MAX_WIDTH_PX = 64;
    private static final int BAR_MAX_HEIGHT_PX = 256;

    private static final int[] DAY_IDS = {
            R.id.widget_day_0, R.id.widget_day_1, R.id.widget_day_2, R.id.widget_day_3,
            R.id.widget_day_4, R.id.widget_day_5, R.id.widget_day_6
    };
    private static final int[] STEPS_IDS = {
            R.id.widget_steps_0, R.id.widget_steps_1, R.id.widget_steps_2, R.id.widget_steps_3,
            R.id.widget_steps_4, R.id.widget_steps_5, R.id.widget_steps_6
    };
    private static final int[] BAR_IDS = {
            R.id.widget_bar_0, R.id.widget_bar_1, R.id.widget_bar_2, R.id.widget_bar_3,
            R.id.widget_bar_4, R.id.widget_bar_5, R.id.widget_bar_6
    };

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateWidget(context, appWidgetManager, id);
        }
    }

    /** 홈 화면의 모든 위젯을 지금 상태로 갱신한다. */
    public static void updateAll(Context context) {
        try {
            AppWidgetManager awm = AppWidgetManager.getInstance(context);
            if (awm == null) {
                return;
            }
            int[] ids = awm.getAppWidgetIds(new ComponentName(context, PedometerWidgetProvider.class));
            for (int id : ids) {
                updateWidget(context, awm, id);
            }
        } catch (Exception e) {
            // 위젯 갱신이 실패해도 걸음 세기(서비스·앱 화면)는 계속 돌아야 한다.
            Log.w(TAG, "위젯 전체 갱신 실패", e);
        }
    }

    /**
     * 위젯 하나를 갱신한다.
     * 위젯 하나에서 예외가 나도 다른 위젯·앱은 멀쩡하도록 여기서 모두 잡아 기록만 남긴다.
     * (런처 쪽 레이아웃 inflate 오류는 launcher 프로세스에서 나므로 이 try-catch 로는 잡히지 않는다
     *  — 레이아웃은 RemoteViews 허용 클래스만 쓰는 것으로 막는다.)
     */
    private static void updateWidget(Context context, AppWidgetManager awm, int widgetId) {
        try {
            updateWidgetOrThrow(context, awm, widgetId);
        } catch (OutOfMemoryError e) {
            // 막대 비트맵 등으로 메모리가 부족한 경우
            Log.w(TAG, "위젯 갱신 실패(메모리 부족) id=" + widgetId, e);
        } catch (Exception e) {
            Log.w(TAG, "위젯 갱신 실패 id=" + widgetId, e);
        }
    }

    private static void updateWidgetOrThrow(Context context, AppWidgetManager awm, int widgetId) {
        StepStore store = StepStore.get(context);
        StepTracker tracker = store.tracker();
        LocalDate today = LocalDate.now();
        tracker.forceDateRollover(today, System.currentTimeMillis());
        store.save();

        long steps = tracker.getTodaySteps();
        int goal = tracker.getGoalSteps();
        int percent = StepFormat.goalPercent(steps, goal);
        WeeklyStats week = tracker.weeklyStats(today);
        long scale = StepFormat.chartScale(week, goal);

        RemoteViews rv = new RemoteViews(context.getPackageName(), R.layout.widget_pedometer);
        rv.setTextViewText(R.id.widget_today_steps, StepFormat.formatSteps(steps));
        rv.setProgressBar(R.id.widget_goal_progress, 100, Math.min(100, percent), false);
        rv.setTextViewText(R.id.widget_goal_text,
                "목표 " + StepFormat.formatSteps(goal) + " · " + percent + "%");
        rv.setTextViewText(R.id.widget_week_total, "7일 합계 " + StepFormat.formatSteps(week.total));

        int colorSecondary = context.getColor(R.color.widget_text_secondary);
        int colorSteps = context.getColor(R.color.widget_text_steps);
        int colorToday = context.getColor(R.color.accent_orange);

        List<DayStat> days = week.days;
        for (int i = 0; i < 7; i++) {
            DayStat d = days.get(i);
            rv.setTextViewText(DAY_IDS[i], d.dayLabel);
            rv.setTextViewText(STEPS_IDS[i], StepFormat.widgetSteps(d.steps));
            rv.setImageViewBitmap(BAR_IDS[i], barBitmap(context, d.steps, scale, d.today));
            rv.setTextColor(DAY_IDS[i], d.today ? colorToday : colorSecondary);
            rv.setTextColor(STEPS_IDS[i], d.today ? colorToday : colorSteps);
        }

        Intent launch = new Intent(context, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(context, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        rv.setOnClickPendingIntent(R.id.widget_root, pi);

        awm.updateAppWidget(widgetId, rv);
    }

    /** 위젯 막대 하나를 지금 걸음수 비율만큼 칠한 비트맵으로 만든다. (10dp×40dp, 7개) */
    private static Bitmap barBitmap(Context context, long steps, long scale, boolean isToday) {
        float density = context.getResources().getDisplayMetrics().density;
        int w = Math.max(1, Math.min(BAR_MAX_WIDTH_PX, Math.round(BAR_WIDTH_DP * density)));
        int h = Math.max(1, Math.min(BAR_MAX_HEIGHT_PX, Math.round(BAR_HEIGHT_DP * density)));
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);

        int level = StepFormat.barLevel(steps, scale);
        if (level > 0) {
            float barH = Math.max(h * (level / 10000f), h * 0.10f); // 한두 걸음도 보이게 최소 높이
            if (barH > h) {
                barH = h;
            }
            Canvas canvas = new Canvas(bmp);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(context.getColor(isToday ? R.color.accent_orange : R.color.bar_normal));
            float radius = w / 2f;
            RectF rect = new RectF(0f, h - barH, w, h);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
        return bmp;
    }
}
