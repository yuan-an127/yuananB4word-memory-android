package com.zsy.wordmemoryapp;

import android.content.Context;

import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * 复习提醒调度器：配置 WorkManager 每日定时任务，并提供手动触发/取消。
 */
public final class ReminderScheduler {

    public static final String UNIQUE_WORK_NAME = "review_reminder_daily";

    private ReminderScheduler() {
    }

    /** 每天提醒一次：首次 15 分钟后执行，之后每 24 小时一次。 */
    public static void scheduleDaily(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ReviewReminderWorker.class, 1, TimeUnit.DAYS)
                .setInitialDelay(15, TimeUnit.MINUTES)
                .addTag("review_reminder")
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request);
    }

    /** 取消每日提醒。 */
    public static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME);
    }

    /** 立即执行一次提醒（用于测试通知是否正常）。 */
    public static void runOnce(Context context) {
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(ReviewReminderWorker.class).build();
        WorkManager.getInstance(context).enqueue(request);
    }

    /** 是否已经配置过每日提醒。 */
    public static boolean isScheduled(Context context) {
        try {
            return !WorkManager.getInstance(context)
                    .getWorkInfosForUniqueWork(UNIQUE_WORK_NAME)
                    .get()
                    .isEmpty();
        } catch (Exception e) {
            return false;
        }
    }
}
