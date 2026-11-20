package com.zsy.wordmemoryapp;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

/**
 * 伴生模块 P3：通知提醒中心（独立可运行入口，也可从设置页进入）。
 * 负责创建通知渠道、申请通知权限、配置/取消 WorkManager 每日复习提醒。
 */
public class CompanionActivity extends AppCompatActivity {

    private TextView tvPermission;
    private TextView tvSchedule;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> updatePermissionState(granted));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_companion);

        NotificationHelper.createChannel(this);

        tvPermission = findViewById(R.id.tvCompanionPermission);
        tvSchedule = findViewById(R.id.tvCompanionSchedule);

        Button btnPermission = findViewById(R.id.btnRequestNotificationPermission);
        Button btnSchedule = findViewById(R.id.btnScheduleReminder);
        Button btnCancel = findViewById(R.id.btnCancelReminder);
        Button btnTest = findViewById(R.id.btnTestNotification);
        Button btnBack = findViewById(R.id.btnCompanionBack);

        btnPermission.setOnClickListener(v -> requestNotificationPermission());
        btnSchedule.setOnClickListener(v -> {
            ReminderScheduler.scheduleDaily(this);
            tvSchedule.setText(R.string.companion_schedule_on);
            Toast.makeText(this, R.string.companion_scheduled, Toast.LENGTH_SHORT).show();
        });
        btnCancel.setOnClickListener(v -> {
            ReminderScheduler.cancel(this);
            tvSchedule.setText(R.string.companion_schedule_off);
            Toast.makeText(this, R.string.companion_cancelled, Toast.LENGTH_SHORT).show();
        });
        btnTest.setOnClickListener(v -> {
            ReminderScheduler.runOnce(this);
            Toast.makeText(this, R.string.companion_test_triggered, Toast.LENGTH_SHORT).show();
        });
        btnBack.setOnClickListener(v -> finish());

        updatePermissionState(NotificationHelper.canPostNotifications(this));
        updateScheduleState();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !NotificationHelper.canPostNotifications(this)) {
            requestNotificationPermission();
        }
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            updatePermissionState(true);
        }
    }

    private void updatePermissionState(boolean granted) {
        tvPermission.setText(granted
                ? R.string.companion_permission_granted
                : R.string.companion_permission_denied);
        tvPermission.setTextColor(granted
                ? MaterialColors.getColor(tvPermission, com.google.android.material.R.attr.colorOnSurface)
                : ContextCompat.getColor(this, android.R.color.holo_red_dark));
    }

    private void updateScheduleState() {
        boolean scheduled = ReminderScheduler.isScheduled(this);
        tvSchedule.setText(scheduled
                ? R.string.companion_schedule_on
                : R.string.companion_schedule_off);
    }
}
