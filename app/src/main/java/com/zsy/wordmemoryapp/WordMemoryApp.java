package com.zsy.wordmemoryapp;

import android.app.Application;

/**
 * 自定义 Application：启动时应用用户保存的深色/浅色主题。
 */
public class WordMemoryApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
    }
}
