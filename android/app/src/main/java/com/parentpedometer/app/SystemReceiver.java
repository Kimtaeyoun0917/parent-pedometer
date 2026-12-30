package com.parentpedometer.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 부팅·앱 업데이트·날짜/시간 변경·자정 알람을 받아 서비스를 다시 켜고 날짜 처리를 이어 준다.
 */
public class SystemReceiver extends BroadcastReceiver {

    private static final String TAG = "SystemReceiver";
    public static final String ACTION_MIDNIGHT = "com.parentpedometer.app.action.MIDNIGHT";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (action == null) {
            return;
        }
        switch (action) {
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                startServiceSafely(context);
                MidnightAlarm.schedule(context);
                StepService.performDateRollover(context);
                break;
            case ACTION_MIDNIGHT:
            case Intent.ACTION_DATE_CHANGED:
            case Intent.ACTION_TIME_CHANGED:
            case Intent.ACTION_TIMEZONE_CHANGED:
                StepService.performDateRollover(context);
                MidnightAlarm.schedule(context);
                break;
            default:
                break;
        }
    }

    private void startServiceSafely(Context context) {
        try {
            StepService.start(context);
        } catch (Exception e) {
            Log.w(TAG, "서비스를 다시 시작하지 못했습니다", e);
        }
    }
}
