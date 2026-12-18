package com.zsy.wordmemoryapp;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * 设置页：伴生模块入口、词库导入（含存储权限申请与拒绝降级）、DeepSeek / Room 调试。
 */
public class SettingsFragment extends Fragment {

    private static final String TAG = "DeepSeekTest";
    private static final String DB_TAG = "WordDbTest";
    private static final String IMPORT_TAG = "WordImport";

    private final DeepSeekApi deepSeekApi = new DeepSeekApi();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    /** 正在执行的词库文件读取任务，页面销毁时取消，避免回调泄漏。 */
    private Future<?> importTask;

    private TextView tvTestResult;
    private TextView tvDbResult;
    private TextView tvImportProgress;
    private Button btnTestConnection;
    private Button btnTestDb;
    private Button btnImportAsset;
    private Button btnImportFile;
    private ProgressBar pbImport;
    private ProgressBar pbMastery;
    private TextView tvStatsSummary;
    private TextView tvStatsReview;
    private TextView tvStatsError;
    private StatsViewModel statsViewModel;

    /** 系统文件选择器：读取本地 JSON 词库（SAF 授权，无需存储权限）。 */
    private final ActivityResultLauncher<String[]> openJsonLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    importFromUri(uri);
                }
            });

    /** Android 12 及以下的存储读取权限申请；被拒绝时降级为内置词库导入。 */
    private final ActivityResultLauncher<String> storagePermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    openJsonLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
                } else {
                    showPermissionDeniedFallback();
                }
            });

    public SettingsFragment() {
        super(R.layout.fragment_settings);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvTestResult = view.findViewById(R.id.tvTestResult);
        tvDbResult = view.findViewById(R.id.tvDbResult);
        tvImportProgress = view.findViewById(R.id.tvImportProgress);
        pbImport = view.findViewById(R.id.pbImport);
        btnTestConnection = view.findViewById(R.id.btnTestConnection);
        btnTestDb = view.findViewById(R.id.btnTestDb);
        btnImportAsset = view.findViewById(R.id.btnImportAsset);
        btnImportFile = view.findViewById(R.id.btnImportFile);
        MaterialButton btnOpenCompanion = view.findViewById(R.id.btnOpenCompanion);
        MaterialButton btnOpenQuiz = view.findViewById(R.id.btnOpenQuiz);

        btnTestConnection.setOnClickListener(v -> testDeepSeekConnection());
        btnTestDb.setOnClickListener(v -> testDatabase());
        btnImportAsset.setOnClickListener(v -> importFromAssets());
        btnImportFile.setOnClickListener(v -> requestStoragePermissionThenPickFile());
        btnOpenCompanion.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CompanionActivity.class)));
        btnOpenQuiz.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), QuizActivity.class)));

        // 学习统计（Kotlin 协程 + viewModelScope）
        pbMastery = view.findViewById(R.id.pbMastery);
        tvStatsSummary = view.findViewById(R.id.tvStatsSummary);
        tvStatsReview = view.findViewById(R.id.tvStatsReview);
        tvStatsError = view.findViewById(R.id.tvStatsError);
        statsViewModel = new ViewModelProvider(this).get(StatsViewModel.class);
        statsViewModel.getStats().observe(getViewLifecycleOwner(), stats -> {
            if (stats == null) {
                return;
            }
            tvStatsSummary.setText(getString(R.string.stats_summary,
                    stats.getTotal(), stats.getMastered(), stats.getDue()));
            tvStatsReview.setText(getString(R.string.stats_review,
                    stats.getReviewed(), stats.getAccuracyPercent(), stats.getTodayReviewed()));
            pbMastery.setProgress(stats.getMasteryPercent());
        });
        statsViewModel.getError().observe(getViewLifecycleOwner(), error -> {
            boolean hasError = error != null && !error.isEmpty();
            tvStatsError.setVisibility(hasError ? View.VISIBLE : View.GONE);
            if (hasError) {
                tvStatsError.setText(error);
            }
        });

        // 外观：深色模式开关（SharedPreferences 持久化）
        MaterialSwitch switchDarkMode = view.findViewById(R.id.switchDarkMode);
        switchDarkMode.setChecked(ThemeManager.isDarkMode(requireContext()));
        switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) ->
                ThemeManager.setDarkMode(requireContext(), isChecked));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (statsViewModel != null) {
            statsViewModel.refresh();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (importTask != null) {
            importTask.cancel(true);
        }
        executor.shutdownNow();
    }

    // ==================== 词库导入：权限与降级 ====================

    /** 选择本地文件前检查存储权限：Android 12 及以下需要 READ_EXTERNAL_STORAGE。 */
    private void requestStoragePermissionThenPickFile() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {

            if (shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                new AlertDialog.Builder(requireContext())
                        .setTitle(R.string.storage_permission_title)
                        .setMessage(R.string.storage_permission_rationale)
                        .setPositiveButton(R.string.storage_permission_request,
                                (dialog, which) -> storagePermissionLauncher.launch(
                                        Manifest.permission.READ_EXTERNAL_STORAGE))
                        .setNegativeButton(R.string.storage_permission_use_asset,
                                (dialog, which) -> showPermissionDeniedFallback())
                        .show();
            } else {
                storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            return;
        }
        openJsonLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
    }

    /** 权限被拒绝的降级提示：改用内置词库导入。 */
    private void showPermissionDeniedFallback() {
        Log.w(IMPORT_TAG, "存储权限被拒绝，降级为内置词库导入");
        tvImportProgress.setText(R.string.storage_permission_denied_hint);
        if (!isAdded()) {
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.storage_permission_denied_title)
                .setMessage(R.string.storage_permission_denied_message)
                .setPositiveButton(R.string.storage_permission_import_asset,
                        (dialog, which) -> importFromAssets())
                .setNegativeButton(R.string.storage_permission_cancel, null)
                .show();
    }

    // ==================== 词库导入：读取与写入 ====================

    private void importFromAssets() {
        final Context appContext = requireContext().getApplicationContext();
        setImporting(true);
        tvImportProgress.setText(R.string.import_reading);
        importTask = executor.submit(() -> {
            try {
                List<Word> words = WordBankImporter.readFromAssets(
                        appContext, WordBankImporter.DEFAULT_ASSET);
                Log.i(IMPORT_TAG, "读取内置词库成功：" + words.size() + " 个单词");
                startImport(appContext, words);
            } catch (Exception e) {
                postImportError(e);
            }
        });
    }

    private void importFromUri(@NonNull Uri uri) {
        final Context appContext = requireContext().getApplicationContext();
        setImporting(true);
        tvImportProgress.setText(R.string.import_reading);
        importTask = executor.submit(() -> {
            try {
                List<Word> words = WordBankImporter.readFromUri(appContext, uri);
                Log.i(IMPORT_TAG, "读取所选文件成功：" + words.size() + " 个单词");
                startImport(appContext, words);
            } catch (Exception e) {
                postImportError(e);
            }
        });
    }

    /** 调用 Repository 批量写入 Room，并在主线程更新进度。 */
    private void startImport(Context appContext, List<Word> words) {
        WordRepository.getInstance(appContext).importWords(words,
                (done, total) -> postToUi(() -> {
                    tvImportProgress.setText(getString(R.string.import_progress, done, total));
                    pbImport.setProgress(total == 0 ? 0 : done * 100 / total);
                }),
                success -> postToUi(() -> {
                    setImporting(false);
                    tvImportProgress.setText(getString(R.string.import_done, success));
                    UiUtils.showToast(requireContext(), getString(R.string.import_done, success));
                }));
    }

    private void postImportError(Exception e) {
        Log.e(IMPORT_TAG, "词库导入失败", e);
        final String reason = e.getMessage() == null ? e.toString() : e.getMessage();
        postToUi(() -> {
            setImporting(false);
            tvImportProgress.setText(getString(R.string.import_failed, reason));
            UiUtils.showToast(requireContext(), getString(R.string.import_failed, reason));
        });
    }

    private void setImporting(boolean importing) {
        pbImport.setVisibility(importing ? View.VISIBLE : View.GONE);
        if (importing) {
            pbImport.setProgress(0);
        }
        btnImportAsset.setEnabled(!importing);
        btnImportFile.setEnabled(!importing);
    }

    // ==================== DeepSeek API 调试 ====================

    /** 【测试连接】按钮：在子线程请求 DeepSeek，把结果写回 TextView，同时打印 Logcat。 */
    private void testDeepSeekConnection() {
        Log.i(TAG, "开始测试 DeepSeek API 连接...");
        btnTestConnection.setEnabled(false);
        tvTestResult.setText("正在连接 DeepSeek API ...");

        executor.execute(() -> {
            String resultText;
            try {
                deepSeekApi.testConnection();
                Log.i(TAG, "✅ 请求成功：DeepSeek API 可正常访问");
                resultText = "✅ 请求成功：DeepSeek API 可正常访问";
            } catch (DeepSeekApi.ApiKeyException e) {
                Log.e(TAG, "❌ 密钥错误：" + e.getMessage());
                resultText = "❌ 密钥错误：" + e.getMessage() + "\n请检查 DeepSeekApi 中的 API_KEY";
            } catch (DeepSeekApi.NetworkTimeoutException e) {
                Log.e(TAG, "⏱️ 网络超时：" + e.getMessage());
                resultText = "⏱️ 网络超时：请检查手机网络后重试";
            } catch (IOException e) {
                Log.e(TAG, "❌ 请求失败：" + e.getMessage());
                resultText = "❌ 请求失败：" + e.getMessage();
            } catch (Exception e) {
                Log.e(TAG, "❌ 未知错误：" + e);
                resultText = "❌ 未知错误：" + e.getMessage();
            }

            final String text = resultText;
            postToUi(() -> {
                tvTestResult.setText(text);
                btnTestConnection.setEnabled(true);
            });
        });
    }

    // ==================== Room 数据库调试 ====================

    /**
     * 【测试数据库】按钮：插入示例单词与艾宾浩斯复习记录，查询待复习单词，
     * 把结果写回 TextView，并在 Logcat（TAG = WordDbTest）打印详细过程。
     */
    private void testDatabase() {
        Log.i(DB_TAG, "开始测试 Room 数据库：Word / ReviewRecord / WordDao / 迁移配置 ...");
        btnTestDb.setEnabled(false);
        tvDbResult.setText("正在测试数据库 ...");

        final Context appContext = requireContext().getApplicationContext();
        executor.execute(() -> {
            String resultText;
            try {
                WordDao dao = AppDatabase.getInstance(appContext).wordDao();

                // 清空旧数据，方便重复点击测试（先删子表，避免外键约束）
                dao.deleteAllReviewRecords();
                dao.deleteAllWords();

                long now = System.currentTimeMillis();

                // 1. 单词实体：单词 / 释义 / 难度 / 记忆状态
                long abandonId = dao.insertWord(new Word("abandon", "v. 放弃；抛弃", 3, Word.STATE_LEARNING));
                long efficientId = dao.insertWord(new Word("efficient", "adj. 高效的", 2, Word.STATE_UNLEARNED));
                long resilientId = dao.insertWord(new Word("resilient", "adj. 有韧性的", 4, Word.STATE_LEARNING));

                // 2. 复习记录实体：abandon 已到期待复习，其余按艾宾浩斯间隔排到以后
                dao.insertReviewRecord(ReviewRecord.pending(abandonId, 0, now - 1000L));
                dao.insertReviewRecord(ReviewRecord.pending(efficientId, 0,
                        now + ReviewRecord.intervalOf(0)));
                dao.insertReviewRecord(ReviewRecord.pending(resilientId, 1,
                        now + ReviewRecord.intervalOf(1)));

                // 3. 查询待复习单词
                List<Word> dueWords = dao.getDueWords(now);
                StringBuilder dueNames = new StringBuilder();
                for (Word word : dueWords) {
                    if (dueNames.length() > 0) {
                        dueNames.append("、");
                    }
                    dueNames.append(word.getWord());
                }

                // 4. 更新记忆状态，验证 DAO 的“改”
                dao.updateMemoryState(abandonId, Word.STATE_MASTERED);

                String summary = "单词 " + dao.countWords() + " 个，待复习 " + dueWords.size()
                        + " 个" + (dueWords.isEmpty() ? "" : "（" + dueNames + "）");
                Log.i(DB_TAG, "✅ 数据库测试成功：" + summary);
                Log.i(DB_TAG, "全部单词：" + dao.getAllWords());
                Log.i(DB_TAG, "abandon 的复习记录：" + dao.getReviewRecordsForWord(abandonId));

                resultText = "✅ 数据库测试成功\n" + summary + "\n详细日志见 Logcat（TAG：" + DB_TAG + "）";
            } catch (Exception e) {
                Log.e(DB_TAG, "❌ 数据库测试失败：" + e);
                resultText = "❌ 数据库测试失败：" + e.getMessage();
            }

            final String text = resultText;
            postToUi(() -> {
                tvDbResult.setText(text);
                btnTestDb.setEnabled(true);
            });
        });
    }

    /** Fragment 已经销毁时不再回写 UI，避免 NullPointerException。 */
    private void postToUi(Runnable action) {
        if (!isAdded()) {
            return;
        }
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) {
                action.run();
            }
        });
    }
}
