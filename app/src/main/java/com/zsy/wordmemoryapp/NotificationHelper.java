package com.zsy.wordmemoryapp;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/**
 * 伴生模块通知中心：创建通知渠道并发送复习提醒通知。
 */
public final class NotificationHelper {

    private static final String TAG = "NotificationHelper";

    public static final String CHANNEL_ID = "review_reminder";
    public static final int NOTIFICATION_ID = 1001;
    /** 点击通知打开 App 并直接进入复习页。 */
    public static final String EXTRA_OPEN_REVIEW = "extra_open_review";

    private NotificationHelper() {
    }

    /** 创建通知渠道（Android 8.0+），重复创建会覆盖同名渠道的配置。 */
    public static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription(context.getString(R.string.notification_channel_desc));
            manager.createNotificationChannel(channel);
        }
    }

    /** 是否已获得通知权限（Android 13+ 需要 POST_NOTIFICATIONS）。 */
    public static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    /** 发送复习提醒；没有通知权限时降级为只写日志，不崩溃。 */
    public static void showReviewReminder(Context context, int dueCount) {
        createChannel(context);
        if (!canPostNotifications(context)) {
            Log.w(TAG, "通知权限未授予，跳过本次提醒（降级）");
            return;
        }

        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_OPEN_REVIEW, true);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // 通知内按钮：稍后复习（把到期记录整体推迟，并关闭通知）
        Intent snoozeIntent = new Intent(context, ReviewSnoozeReceiver.class)
                .setAction(ReviewSnoozeReceiver.ACTION_SNOOZE);
        PendingIntent snoozePendingIntent = PendingIntent.getBroadcast(context, 1, snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String content = dueCount > 0
                ? context.getString(R.string.notification_content_due, dueCount)
                : context.getString(R.string.notification_content_idle);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(content)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(content))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .addAction(0, context.getString(R.string.notification_action_snooze),
                        snoozePendingIntent);

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build());
            Log.i(TAG, "已发送复习提醒通知，待复习：" + dueCount);
        } catch (SecurityException e) {
            Log.e(TAG, "发送通知失败", e);
        }
    }

    /** 关闭提醒通知（「稍后复习」后调用）。 */
    public static void cancel(Context context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID);
    }
}
