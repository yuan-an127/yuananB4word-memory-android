package com.zsy.wordmemoryapp;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * 数据仓库层：唯一负责访问 Room 的地方，向上只暴露异步回调与 LiveData。
 *
 * <p>说明：项目是 Java，无法直接使用 Kotlin 协程，这里用单线程
 * {@link ExecutorService}（等价于 Dispatchers.IO）执行数据库读写，再把结果
 * 切回主线程（等价于 withContext(Dispatchers.Main)），保证不阻塞 UI。</p>
 *
 * <p>所有读写都在 {@link #runAsync} 中执行，内部断言不在主线程，
 * 任何异常都会通过 {@link Callback#onError} 回到调用方，便于展示错误态。</p>
 */
public class WordRepository {

    private static final String TAG = "WordRepository";

    /** 统一的结果回调，回调在主线程执行；失败时回调 {@link #onError}。 */
    public interface Callback<T> {
        void onResult(T result);

        default void onError(Throwable error) {
        }
    }

    /** 词库批量导入进度回调（主线程）。 */
    public interface ImportProgress {
        void onProgress(int done, int total);
    }

    private static volatile WordRepository INSTANCE;

    private final WordDao wordDao;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private WordRepository(WordDao wordDao) {
        this.wordDao = wordDao;
    }

    public static WordRepository getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (WordRepository.class) {
                if (INSTANCE == null) {
                    WordDao dao = AppDatabase.getInstance(context.getApplicationContext()).wordDao();
                    INSTANCE = new WordRepository(dao);
                }
            }
        }
        return INSTANCE;
    }

    /**
     * 统一的数据库访问入口：切到 IO 线程执行，断言不在主线程，异常回调 onError。
     */
    private <T> void runAsync(Callback<T> callback, Supplier<T> task) {
        ioExecutor.execute(() -> {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                // 兜底保护：数据库操作绝不能在主线程执行
                throw new IllegalStateException("禁止在主线程访问数据库");
            }
            try {
                T result = task.get();
                postToMain(() -> callback.onResult(result));
            } catch (Exception e) {
                Log.e(TAG, "数据库操作失败", e);
                postToMain(() -> callback.onError(e));
            }
        });
    }

    // ==================== 单词：增 ====================

    /** 新增单词，同时生成一条立即到期的首次复习记录。回调参数为单词 id。 */
    public void insertWordWithFirstReview(@NonNull Word word, Callback<Long> callback) {
        runAsync(callback, () -> {
            long wordId = wordDao.insertWord(word);
            if (wordId > 0) {
                // 新单词先排进复习队列：立即可复习
                wordDao.insertReviewRecord(
                        ReviewRecord.pending(wordId, 0, System.currentTimeMillis()));
            }
            return wordId;
        });
    }

    /** 只插入单词，不生成复习记录。 */
    public void insertWord(@NonNull Word word, Callback<Long> callback) {
        runAsync(callback, () -> wordDao.insertWord(word));
    }

    // ==================== 单词：删 ====================

    /** 删除单词，关联的复习记录由外键级联删除。 */
    public void deleteWord(@NonNull Word word, Callback<Integer> callback) {
        runAsync(callback, () -> {
            wordDao.deleteWord(word);
            return 1;
        });
    }

    public void deleteWordById(long wordId, Callback<Integer> callback) {
        runAsync(callback, () -> {
            wordDao.deleteWordById(wordId);
            return 1;
        });
    }

    // ==================== 单词：改 ====================

    /** 更新单词（释义、难度、记忆状态等）。 */
    public void updateWord(@NonNull Word word, Callback<Integer> callback) {
        runAsync(callback, () -> {
            wordDao.updateWord(word);
            return 1;
        });
    }

    public void updateMemoryState(long wordId, int memoryState, Callback<Integer> callback) {
        runAsync(callback, () -> {
            wordDao.updateMemoryState(wordId, memoryState);
            return 1;
        });
    }

    // ==================== 单词：查 ====================

    /** 观察全部单词：Room 在数据变化时自动重新查询并推送，不需要手动刷新。 */
    public LiveData<List<Word>> observeAllWords() {
        return wordDao.observeAllWords();
    }

    /** 观察搜索结果：单词或释义包含关键词（空关键词由调用方走全部列表）。 */
    public LiveData<List<Word>> observeSearchWords(String keyword) {
        return wordDao.searchWords(keyword);
    }

    public void getWordById(long wordId, Callback<Word> callback) {
        runAsync(callback, () -> wordDao.getWordById(wordId));
    }

    public void getWord(String word, Callback<Word> callback) {
        runAsync(callback, () -> wordDao.getWord(word));
    }

    public void countWords(Callback<Integer> callback) {
        runAsync(callback, wordDao::countWords);
    }

    /** 查询全部单词（小测试模式出题用）。 */
    public void getAllWords(Callback<List<Word>> callback) {
        runAsync(callback, wordDao::getAllWords);
    }

    // ==================== 待复习单词 ====================

    /** 查询当前时刻所有到期的待复习单词。 */
    public void getDueWords(long now, Callback<List<Word>> callback) {
        runAsync(callback, () -> wordDao.getDueWords(now));
    }

    public void countDueWords(long now, Callback<Integer> callback) {
        runAsync(callback, () -> wordDao.countDueWords(now));
    }

    // ==================== 复习记录 ====================

    public void insertReviewRecord(@NonNull ReviewRecord record, Callback<Long> callback) {
        runAsync(callback, () -> wordDao.insertReviewRecord(record));
    }

    public void getReviewRecordsForWord(long wordId, Callback<List<ReviewRecord>> callback) {
        runAsync(callback, () -> wordDao.getReviewRecordsForWord(wordId));
    }

    public void updateReviewRecord(@NonNull ReviewRecord record, Callback<Integer> callback) {
        runAsync(callback, () -> {
            wordDao.updateReviewRecord(record);
            return 1;
        });
    }

    /** 按 id 批量查询单词（复习队列拼装用）。 */
    public void getWordsByIds(List<Long> ids, Callback<List<Word>> callback) {
        runAsync(callback, () -> wordDao.getWordsByIds(ids));
    }

    /** 所有待复习记录，用于艾宾浩斯算法生成队列。 */
    public void getPendingReviewRecords(Callback<List<ReviewRecord>> callback) {
        runAsync(callback, wordDao::getPendingReviewRecords);
    }

    // ==================== 词库导入 ====================

    /**
     * 批量导入单词：逐条写入 Room，同时为每个单词生成首条待复习记录。
     * 单条失败不影响整体导入。
     */
    public void importWords(@NonNull List<Word> words, ImportProgress progress, Callback<Integer> callback) {
        ioExecutor.execute(() -> {
            int total = words.size();
            int success = 0;
            for (int i = 0; i < total; i++) {
                try {
                    long wordId = wordDao.insertWord(words.get(i));
                    if (wordId > 0) {
                        wordDao.insertReviewRecord(
                                ReviewRecord.pending(wordId, 0, System.currentTimeMillis()));
                        success++;
                    }
                } catch (Exception e) {
                    Log.w(TAG, "导入单词失败：" + words.get(i).getWord(), e);
                }
                final int done = i + 1;
                postToMain(() -> progress.onProgress(done, total));
            }
            final int result = success;
            postToMain(() -> callback.onResult(result));
        });
    }

    private void postToMain(Runnable action) {
        mainHandler.post(action);
    }
}
