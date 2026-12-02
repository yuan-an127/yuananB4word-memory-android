package com.zsy.wordmemoryapp;

import android.content.Context;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.StringRes;

/**
 * UI 通用工具：统一 Toast 样式入口，避免各页面提示风格不一致。
 */
public final class UiUtils {

    private UiUtils() {
    }

    public static void showToast(Context context, CharSequence message) {
        if (context == null || TextUtils.isEmpty(message)) {
            return;
        }
        Toast.makeText(context.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }

    public static void showToast(Context context, @StringRes int messageRes) {
        if (context == null) {
            return;
        }
        Toast.makeText(context.getApplicationContext(), messageRes, Toast.LENGTH_SHORT).show();
    }
}
