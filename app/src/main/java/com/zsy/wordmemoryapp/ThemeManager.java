package com.zsy.wordmemoryapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * 主题管理器：在应用内切换深色/浅色模式，并持久化到 SharedPreferences。
 */
public final class ThemeManager {

    private static final String PREFS = "app_settings";
    private static final String KEY_DARK = "dark_mode";

    private ThemeManager() {
    }

    /** 启动时应用用户上次选择的主题；未设置过则跟随系统。 */
    public static void applySavedTheme(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.contains(KEY_DARK)) {
            boolean dark = sp.getBoolean(KEY_DARK, false);
            AppCompatDelegate.setDefaultNightMode(
                    dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
        }
    }

    /** 当前是否处于深色模式（优先读取用户选择，否则读取系统配置）。 */
    public static boolean isDarkMode(Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (sp.contains(KEY_DARK)) {
            return sp.getBoolean(KEY_DARK, false);
        }
        int uiMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 切换主题并持久化，Activity 会自动重建以应用新主题。 */
    public static void setDarkMode(Context context, boolean dark) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_DARK, dark).apply();
        AppCompatDelegate.setDefaultNightMode(
                dark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
    }
}
