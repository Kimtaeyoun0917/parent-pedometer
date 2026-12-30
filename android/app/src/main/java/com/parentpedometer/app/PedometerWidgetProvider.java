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
        AppWidgetManager awm = AppWidgetManager.getInstance(context);
        if (awm == null) {
            return;
        }
        int[] ids = awm.getAppWidgetIds(new ComponentName(context, PedometerWidgetProvider.class));
        for (int id : ids) {
            updateWidget(context, awm, id);
        }
    }

    private static void updateWidget(Context context, AppWidgetManager awm, int widgetId) {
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

    /** 위젯 막대 하나를 지금 걸음수 비율만큼 칠한 비트맵으로 만든다. */
    private static Bitmap barBitmap(Context context, long steps, long scale, boolean isToday) {
        float density = context.getResources().getDisplayMetrics().density;
        int w = Math.max(1, Math.round(10f * density));
        int h = Math.max(1, Math.round(40f * density));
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
