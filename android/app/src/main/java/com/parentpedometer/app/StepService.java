package com.parentpedometer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import com.parentpedometer.app.core.StepFormat;
import com.parentpedometer.app.core.StepTracker;

import java.time.LocalDate;

/**
 * 걸음 센서를 계속 읽어 오늘 걸음수를 세는 포그라운드 서비스.
 *
 * <p>TYPE_STEP_COUNTER 를 우선 쓰고, 없으면 TYPE_STEP_DETECTOR 로 폴백한다.
 * 조용한 상시 알림에 오늘 걸음수를 보여 주고, 걸음이 바뀌면 위젯과 화면을 갱신한다.
 */
public class StepService extends Service implements SensorEventListener {

    private static final String TAG = "StepService";

    public static final String ACTION_START = "com.parentpedometer.app.action.START";
    public static final String ACTION_STEPS_UPDATED = "com.parentpedometer.app.action.STEPS_UPDATED";

    public static final String CHANNEL_ID = "step_counting";
    public static final int NOTIFICATION_ID = 1001;

    private static final long WIDGET_THROTTLE_MS = 2000L;

    private static StepService running;

    private SensorManager sensorManager;
    private Sensor stepCounter;
    private Sensor stepDetector;
    private boolean sensorRegistered;
    private boolean foregroundStarted;

    private long lastWidgetUpdate;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable widgetUpdater = new Runnable() {
        @Override
        public void run() {
            lastWidgetUpdate = System.currentTimeMillis();
            PedometerWidgetProvider.updateAll(StepService.this);
        }
    };

    private final BroadcastReceiver dateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            performDateRollover(context);
        }
    };

    public static boolean isRunning() {
        return running != null;
    }

    /** 앱 화면에서 서비스를 시작한다(포그라운드 서비스 시작). */
    public static void start(Context context) {
        Intent i = new Intent(context, StepService.class).setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }

    /**
     * 날짜가 바뀌었는지 확인해 지난 날을 보관하고 알림·위젯을 갱신한다.
     * 리시버나 알람에서 불러도 안전하고, 같은 날짜에 여러 번 불러도 결과가 같다.
     */
    public static void performDateRollover(Context context) {
        StepStore store = StepStore.get(context);
        store.tracker().forceDateRollover(LocalDate.now(), System.currentTimeMillis());
        store.save();
        PedometerWidgetProvider.updateAll(context);
        StepService svc = running;
        if (svc != null) {
            svc.refreshNotification();
            svc.broadcastUpdate();
        }
    }

    /** 목표 변경처럼 서비스 밖에서 값이 바뀌었을 때 알림만 새로 그린다. */
    public static void refreshIfRunning(Context context) {
        StepService svc = running;
        if (svc != null) {
            svc.refreshNotification();
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;

        createChannel();
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        registerStepSensor();

        Notification notification = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
            } else {
                startForeground(NOTIFICATION_ID, notification);
            }
            foregroundStarted = true;
        } catch (RuntimeException e) {
            // Android 14+: 'health' 유형은 ACTIVITY_RECOGNITION 권한이 있어야 하고,
            // 백그라운드 시작 제한에 걸리면 IllegalStateException 이 날 수 있다.
            Log.w(TAG, "startForeground 거부됨", e);
            running = null;
            unregisterSensor();
            stopSelf();
            return;
        }

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(dateReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            registerReceiver(dateReceiver, filter);
        }

        StepStore store = StepStore.get(this);
        store.tracker().forceDateRollover(LocalDate.now(), System.currentTimeMillis());
        store.save();

        refreshNotification();
        PedometerWidgetProvider.updateAll(this);
        MidnightAlarm.schedule(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action) || action == null) {
            if (running != this || !foregroundStarted) {
                // 권한 거부 등으로 시작하지 못한 경우다.
                stopSelf();
                return START_NOT_STICKY;
            }
            if (!sensorRegistered) {
                registerStepSensor();
            }
            StepStore store = StepStore.get(this);
            store.tracker().forceDateRollover(LocalDate.now(), System.currentTimeMillis());
            store.save();
            refreshNotification();
            PedometerWidgetProvider.updateAll(this);
            MidnightAlarm.schedule(this);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(widgetUpdater);
        unregisterSensor();
        try {
            unregisterReceiver(dateReceiver);
        } catch (IllegalArgumentException ignored) {
            // 등록 전에 종료된 경우
        }
        if (running == this) {
            running = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ------------------------------------------------------------ sensor

    private void registerStepSensor() {
        if (sensorManager == null) {
            return;
        }
        stepCounter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (stepCounter != null) {
            sensorRegistered = sensorManager.registerListener(this, stepCounter, SensorManager.SENSOR_DELAY_NORMAL);
        }
        if (!sensorRegistered) {
            stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
            if (stepDetector != null) {
                sensorRegistered = sensorManager.registerListener(this, stepDetector, SensorManager.SENSOR_DELAY_UI);
            }
        }
    }

    private void unregisterSensor() {
        if (sensorManager != null) {
            try {
                sensorManager.unregisterListener(this);
            } catch (Exception ignored) {
            }
        }
        sensorRegistered = false;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        StepStore store = StepStore.get(this);
        StepTracker tracker = store.tracker();
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        int type = event.sensor.getType();
        if (type == Sensor.TYPE_STEP_COUNTER) {
            tracker.onCounterReading((long) event.values[0], today, readBootCount(), now);
        } else if (type == Sensor.TYPE_STEP_DETECTOR) {
            tracker.onStepDetected(today, now);
        } else {
            return;
        }
        store.save();
        refreshNotification();
        broadcastUpdate();

        long wait = WIDGET_THROTTLE_MS - (now - lastWidgetUpdate);
        handler.removeCallbacks(widgetUpdater);
        if (wait <= 0) {
            lastWidgetUpdate = now;
            PedometerWidgetProvider.updateAll(this);
        } else {
            handler.postDelayed(widgetUpdater, wait);
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // no-op
    }

    private int readBootCount() {
        try {
            return Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (Exception e) {
            return -1;
        }
    }

    // ------------------------------------------------------------ notification

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "걸음수 측정",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("앱을 닫아도 오늘 걸음수를 세며, 이 조용한 알림에 오늘 걸음수를 보여 줍니다.");
        channel.setShowBadge(false);
        channel.setSound(null, null);
        channel.enableVibration(false);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        StepStore store = StepStore.get(this);
        StepTracker tracker = store.tracker();
        long steps = tracker.getTodaySteps();
        int goal = tracker.getGoalSteps();
        int percent = StepFormat.goalPercent(steps, goal);

        String text;
        if (stepCounter == null && stepDetector == null) {
            text = "이 휴대폰에는 걸음 센서가 없어요";
        } else if (!sensorRegistered) {
            text = "활동 인식 권한을 허용하면 걸음수를 세기 시작해요";
        } else {
            text = "목표 " + StepFormat.formatSteps(goal) + "보 · " + percent + "% · 약 "
                    + StepFormat.distanceText(steps) + " km";
        }

        PendingIntent contentIntent = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_steps)
                .setContentTitle("오늘 " + StepFormat.formatSteps(steps) + "보")
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build();
    }

    public void refreshNotification() {
        if (!foregroundStarted) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, buildNotification());
    }

    private void broadcastUpdate() {
        Intent i = new Intent(ACTION_STEPS_UPDATED).setPackage(getPackageName());
        sendBroadcast(i);
    }
}
