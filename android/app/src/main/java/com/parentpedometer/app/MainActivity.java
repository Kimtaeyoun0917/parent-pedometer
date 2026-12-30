package com.parentpedometer.app;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.parentpedometer.app.core.StepFormat;
import com.parentpedometer.app.core.StepTracker;
import com.parentpedometer.app.core.WeeklyStats;

import java.time.LocalDate;

/**
 * 메인 화면: 큰 글씨로 오늘 걸음수·목표·최근 7일 통계를 보여 주고,
 * 권한 안내와 "홈 화면에 4×2 위젯 바로 추가" 버튼을 제공한다.
 */
public class MainActivity extends Activity {

    private static final int REQ_ACTIVITY_RECOGNITION = 201;
    private static final int REQ_POST_NOTIFICATIONS = 202;
    private static final String PREFS_PERM = "permission_asked";

    private TextView tvSteps;
    private TextView tvGoalPercent;
    private TextView tvDistance;
    private TextView tvCalories;
    private TextView tvGoal;
    private TextView tvWeeklySummary;

    private TextView tvPermActivity;
    private TextView tvPermNotif;
    private TextView tvPermBattery;
    private TextView btnPermActivity;
    private TextView btnPermNotif;
    private TextView btnPermBattery;

    private ProgressBar progressToday;
    private WeeklyChartView chart;

    private boolean receiverRegistered;

    private final BroadcastReceiver stepsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvSteps = findViewById(R.id.tv_steps);
        tvGoalPercent = findViewById(R.id.tv_goal_percent);
        tvDistance = findViewById(R.id.tv_distance);
        tvCalories = findViewById(R.id.tv_calories);
        tvGoal = findViewById(R.id.tv_goal);
        tvWeeklySummary = findViewById(R.id.tv_weekly_summary);
        progressToday = findViewById(R.id.progress_today);
        chart = findViewById(R.id.weekly_chart);

        tvPermActivity = findViewById(R.id.tv_perm_activity);
        tvPermNotif = findViewById(R.id.tv_perm_notif);
        tvPermBattery = findViewById(R.id.tv_perm_battery);
        btnPermActivity = findViewById(R.id.btn_perm_activity);
        btnPermNotif = findViewById(R.id.btn_perm_notif);
        btnPermBattery = findViewById(R.id.btn_perm_battery);

        findViewById(R.id.btn_goal_minus).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeGoal(-1);
            }
        });
        findViewById(R.id.btn_goal_plus).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeGoal(+1);
            }
        });
        btnPermActivity.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onActivityPermissionClick();
            }
        });
        btnPermNotif.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onNotificationPermissionClick();
            }
        });
        btnPermBattery.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onBatteryClick();
            }
        });
        findViewById(R.id.btn_add_widget).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestPinWidget();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(StepService.ACTION_STEPS_UPDATED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stepsReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stepsReceiver, filter);
        }
        receiverRegistered = true;

        startServiceIfAllowed();
        MidnightAlarm.schedule(this);
        refreshUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (receiverRegistered) {
            unregisterReceiver(stepsReceiver);
            receiverRegistered = false;
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        refreshUi();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_ACTIVITY_RECOGNITION) {
            if (granted) {
                Toast.makeText(this, "활동 인식 권한을 허용했어요. 이제 걸음수를 세기 시작해요.", Toast.LENGTH_LONG).show();
                startServiceIfAllowed();
            } else {
                Toast.makeText(this, "걸음수를 세려면 '활동 인식' 권한을 허용해야 해요.", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_POST_NOTIFICATIONS) {
            if (!granted) {
                Toast.makeText(this, "알림을 허용하면 상단에 오늘 걸음수를 조용히 보여 줄 수 있어요.", Toast.LENGTH_LONG).show();
            }
        }
        refreshUi();
    }

    private void changeGoal(int direction) {
        StepStore store = StepStore.get(this);
        store.tracker().adjustGoal(direction);
        store.save();
        PedometerWidgetProvider.updateAll(this);
        StepService.refreshIfRunning(this);
        refreshUi();
    }

    private void refreshUi() {
        StepStore store = StepStore.get(this);
        StepTracker tracker = store.tracker();
        LocalDate today = LocalDate.now();
        tracker.forceDateRollover(today, System.currentTimeMillis());
        store.save();

        long steps = tracker.getTodaySteps();
        int goal = tracker.getGoalSteps();
        int percent = StepFormat.goalPercent(steps, goal);

        tvSteps.setText(StepFormat.formatSteps(steps));
        tvGoalPercent.setText("목표 " + StepFormat.formatSteps(goal) + "보 · " + percent + "% 달성");
        progressToday.setProgress(Math.min(100, percent));
        tvDistance.setText("약 " + StepFormat.distanceText(steps) + " km");
        tvCalories.setText("약 " + StepFormat.formatSteps(StepFormat.calories(steps)) + " kcal");
        tvGoal.setText(StepFormat.formatSteps(goal) + "보");

        WeeklyStats week = tracker.weeklyStats(today);
        chart.setStats(week, StepFormat.chartScale(week, goal));
        tvWeeklySummary.setText("주간 합계 " + StepFormat.formatSteps(week.total) + "보 · 하루 평균 "
                + StepFormat.formatSteps(week.average) + "보");

        updatePermissionUi();
    }

    // ------------------------------------------------------------ permissions

    private boolean hasActivityPermission() {
        if (Build.VERSION.SDK_INT < 29) {
            return true;
        }
        return checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) {
            return true;
        }
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean isBatteryExempt() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void updatePermissionUi() {
        boolean activity = hasActivityPermission();
        tvPermActivity.setText(activity ? "활동 인식 권한 · 허용됨" : "활동 인식 권한 · 필요");
        tvPermActivity.setTextColor(getColor(activity ? R.color.accent_green : R.color.warn_red));
        btnPermActivity.setText(activity ? "확인" : "허용하기");

        boolean notif = hasNotificationPermission();
        tvPermNotif.setText(notif ? "알림 권한 · 허용됨" : "알림 권한 · 필요");
        tvPermNotif.setTextColor(getColor(notif ? R.color.accent_green : R.color.warn_red));
        btnPermNotif.setText(notif ? "확인" : "허용하기");

        boolean battery = isBatteryExempt();
        tvPermBattery.setText(battery ? "배터리 최적화 · 제외됨" : "배터리 최적화 · 제외 필요");
        tvPermBattery.setTextColor(getColor(battery ? R.color.accent_green : R.color.warn_red));
        btnPermBattery.setText(battery ? "확인" : "설정 열기");
    }

    private void onActivityPermissionClick() {
        if (hasActivityPermission()) {
            Toast.makeText(this, "활동 인식 권한이 이미 허용되어 있어요.", Toast.LENGTH_SHORT).show();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_PERM, MODE_PRIVATE);
        boolean asked = prefs.getBoolean("activity", false);
        if (!asked || shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)) {
            prefs.edit().putBoolean("activity", true).apply();
            requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION}, REQ_ACTIVITY_RECOGNITION);
        } else {
            Toast.makeText(this, "앱 정보 화면에서 [권한] → [활동 인식]을 허용해 주세요.", Toast.LENGTH_LONG).show();
            openAppSettings();
        }
    }

    private void onNotificationPermissionClick() {
        if (hasNotificationPermission()) {
            Toast.makeText(this, "알림 권한이 이미 허용되어 있어요.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_PERM, MODE_PRIVATE);
        boolean asked = prefs.getBoolean("notification", false);
        if (!asked || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            prefs.edit().putBoolean("notification", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        } else {
            Toast.makeText(this, "앱 정보 화면에서 [알림]을 허용해 주세요.", Toast.LENGTH_LONG).show();
            openAppSettings();
        }
    }

    private void onBatteryClick() {
        if (isBatteryExempt()) {
            Toast.makeText(this, "배터리 최적화에서 이미 제외되어 있어요.", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                openAppSettings();
            }
        }
    }

    private void openAppSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void startServiceIfAllowed() {
        if (!hasActivityPermission()) {
            return;
        }
        try {
            StepService.start(this);
        } catch (Exception e) {
            Toast.makeText(this, "걸음수 측정을 시작하지 못했어요. 잠시 후 다시 열어 주세요.", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------ widget

    private void requestPinWidget() {
        AppWidgetManager awm = AppWidgetManager.getInstance(this);
        ComponentName cn = new ComponentName(this, PedometerWidgetProvider.class);
        if (awm != null && awm.isRequestPinAppWidgetSupported()) {
            Boolean asked = awm.requestPinAppWidget(cn, null, null);
            if (asked != null && asked) {
                Toast.makeText(this, "홈 화면에 추가 확인 창이 뜨면 [추가]를 눌러 주세요.", Toast.LENGTH_LONG).show();
            } else {
                showManualWidgetGuide();
            }
        } else {
            showManualWidgetGuide();
        }
    }

    private void showManualWidgetGuide() {
        Toast.makeText(this,
                "이 휴대폰 홈 화면은 바로 추가를 지원하지 않아요.\n홈 화면을 길게 눌러 [위젯]에서 '부모님 만보기'를 골라 주세요.",
                Toast.LENGTH_LONG).show();
    }
}
