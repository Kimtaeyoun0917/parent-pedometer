package com.parentpedometer.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.parentpedometer.app.core.StepTracker;

import java.time.ZoneId;

/** StepTracker 상태를 SharedPreferences 에 저장하고 프로세스에 하나만 둔다. */
public final class StepStore {

    private static final String PREFS = "pedometer_state";
    private static final String KEY_STATE = "state";

    private static StepStore instance;

    private final SharedPreferences prefs;
    private final StepTracker tracker;

    private StepStore(Context context) {
        Context app = context.getApplicationContext();
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        tracker = StepTracker.deserialize(prefs.getString(KEY_STATE, null), ZoneId.systemDefault());
    }

    public static synchronized StepStore get(Context context) {
        if (instance == null) {
            instance = new StepStore(context);
        }
        return instance;
    }

    public StepTracker tracker() {
        return tracker;
    }

    public synchronized void save() {
        prefs.edit().putString(KEY_STATE, tracker.serialize()).apply();
    }
}
