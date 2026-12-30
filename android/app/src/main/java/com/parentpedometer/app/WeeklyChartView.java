package com.parentpedometer.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.parentpedometer.app.core.DayStat;
import com.parentpedometer.app.core.StepFormat;
import com.parentpedometer.app.core.WeeklyStats;

import java.util.List;

/** 앱 화면의 최근 7일 막대그래프. 오늘 막대는 주황색으로 강조한다. */
public class WeeklyChartView extends View {

    private WeeklyStats stats;
    private long scale = 1000;

    private final Paint normalBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueTextToday = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dayText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dayTextToday = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayMark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint baseLine = new Paint(Paint.ANTI_ALIAS_FLAG);

    public WeeklyChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        normalBar.setColor(getResources().getColor(R.color.bar_normal, null));
        todayBar.setColor(getResources().getColor(R.color.accent_orange, null));

        valueText.setColor(getResources().getColor(R.color.text_secondary, null));
        valueText.setTextAlign(Paint.Align.CENTER);
        valueTextToday.setColor(getResources().getColor(R.color.accent_orange, null));
        valueTextToday.setTextAlign(Paint.Align.CENTER);
        valueTextToday.setFakeBoldText(true);

        dayText.setColor(getResources().getColor(R.color.text_primary, null));
        dayText.setTextAlign(Paint.Align.CENTER);
        dayText.setFakeBoldText(true);
        dayTextToday.setColor(getResources().getColor(R.color.accent_orange, null));
        dayTextToday.setTextAlign(Paint.Align.CENTER);
        dayTextToday.setFakeBoldText(true);

        todayMark.setColor(getResources().getColor(R.color.accent_orange, null));
        todayMark.setTextAlign(Paint.Align.CENTER);

        baseLine.setColor(getResources().getColor(R.color.divider, null));
    }

    public void setStats(WeeklyStats stats, long scale) {
        this.stats = stats;
        this.scale = scale;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float sp = getResources().getDisplayMetrics().scaledDensity;
        float density = getResources().getDisplayMetrics().density;

        float padTop = 26f * sp;        // 막대 위 걸음수 숫자 자리
        float padBottom = 44f * sp;     // 요일 + '오늘' 표시 자리
        float baseY = h - padBottom;

        canvas.drawRect(0f, baseY, w, baseY + Math.max(1f, density), baseLine);

        if (stats == null || stats.days.isEmpty()) {
            return;
        }
        List<DayStat> days = stats.days;
        int n = days.size();
        float slot = w / n;
        float barW = Math.min(slot * 0.46f, 34f * density);
        float chartH = Math.max(1f, baseY - padTop);

        for (int i = 0; i < n; i++) {
            DayStat d = days.get(i);
            float cx = slot * i + slot / 2f;

            int level = StepFormat.barLevel(d.steps, scale);
            float bh = chartH * (level / 10000f);
            if (level > 0) {
                bh = Math.max(bh, 4f * density);
            }
            if (bh > 0) {
                RectF r = new RectF(cx - barW / 2f, baseY - bh, cx + barW / 2f, baseY);
                canvas.drawRoundRect(r, barW / 3f, barW / 3f, d.today ? todayBar : normalBar);
            }

            // 막대 위 걸음수
            Paint vp = d.today ? valueTextToday : valueText;
            vp.setTextSize(15f * sp);
            canvas.drawText(StepFormat.formatSteps(d.steps), cx, baseY - bh - 7f * sp, vp);

            // 막대 아래 요일
            Paint dp = d.today ? dayTextToday : dayText;
            dp.setTextSize(19f * sp);
            canvas.drawText(d.dayLabel, cx, baseY + 22f * sp, dp);

            // 오늘 표시
            if (d.today) {
                todayMark.setTextSize(13f * sp);
                canvas.drawText("오늘", cx, baseY + 39f * sp, todayMark);
            }
        }
    }
}
