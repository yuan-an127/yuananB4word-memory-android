package com.zsy.wordmemoryapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 通知栏「稍后复习」按钮的接收器：把已到期的待复习记录整体推迟 10 分钟，
 * 并关闭提醒通知。数据库写入在后台线程完成，避免阻塞主线程。
 */
public class ReviewSnoozeReceiver extends BroadcastReceiver {

    private static final String TAG = "ReviewSnoozeReceiver";

    public static final String ACTION_SNOOZE = "com.zsy.wordmemoryapp.action.SNOOZE_REVIEW";
    private static final long SNOOZE_MINUTES = 10L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_SNOOZE.equals(intent.getAction())) {
            return;
        }
        final PendingResult pendingResult = goAsync();
        final Context appContext = context.getApplicationContext();
        final ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            try {
                long now = System.currentTimeMillis();
                long until = now + SNOOZE_MINUTES * 60 * 1000L;
                int updated = AppDatabase.getInstance(appContext)
                        .wordDao()
                        .deferDueReviews(now, until);
                Log.i(TAG, "稍后复习：已推迟 " + updated + " 条待复习记录 " + SNOOZE_MINUTES + " 分钟");
            } catch (Exception e) {
                Log.e(TAG, "稍后复习失败", e);
            } finally {
                NotificationHelper.cancel(appContext);
                executor.shutdown();
                pendingResult.finish();
            }
        });
    }
}
