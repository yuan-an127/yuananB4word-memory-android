package com.zsy.wordmemoryapp;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * 复习提醒 Worker：在后台统计待复习单词数量并发出通知。
 * 运行在 WorkManager 的后台线程，不会阻塞主线程。
 */
public class ReviewReminderWorker extends Worker {

    private static final String TAG = "ReviewReminderWorker";

    public ReviewReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        try {
            int dueCount = AppDatabase.getInstance(context).wordDao()
                    .countDueWords(System.currentTimeMillis());
            NotificationHelper.showReviewReminder(context, dueCount);
            return Result.success();
        } catch (Exception e) {
            Log.e(TAG, "复习提醒任务执行失败", e);
            return Result.retry();
        }
    }
}
