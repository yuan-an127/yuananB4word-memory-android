package com.zsy.wordmemoryapp;

import android.content.Intent;
import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * 主界面：只负责承载 Navigation 宿主和底部导航，具体页面由 Fragment 实现。
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavHostFragment navHostFragment = (NavHostFragment)
                getSupportFragmentManager().findFragmentById(R.id.navHostFragment);
        if (navHostFragment != null) {
            final NavController navController = navHostFragment.getNavController();
            // 底部导航与导航图联动：点击 tab 自动切换页面
            NavigationUI.setupWithNavController(bottomNav, navController);
            // 第四个「测试」不是导航目的地：点击打开 QuizActivity，并保持当前选中项
            bottomNav.setOnItemSelectedListener(item -> {
                if (item.getItemId() == R.id.quizTab) {
                    startActivity(new Intent(MainActivity.this, QuizActivity.class));
                    return false;
                }
                return NavigationUI.onNavDestinationSelected(item, navController);
            });
        }

        // 从复习提醒通知进入时，直接切到「复习」页
        if (getIntent() != null
                && getIntent().getBooleanExtra(NotificationHelper.EXTRA_OPEN_REVIEW, false)) {
            bottomNav.setSelectedItemId(R.id.reviewFragment);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null
                && intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_REVIEW, false)) {
            BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
            bottomNav.setSelectedItemId(R.id.reviewFragment);
        }
    }
}
