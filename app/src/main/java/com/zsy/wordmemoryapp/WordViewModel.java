package com.zsy.wordmemoryapp;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.Transformations;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单词页面的 ViewModel：界面只和它交互，它再调用 Repository，
 * 从而把“视图”和“数据访问”彻底分开；配置变化（旋转屏幕）时数据不丢失。
 */
public class WordViewModel extends AndroidViewModel {

    /** Loading 至少展示这么久，避免本地数据库返回太快导致 Loading 一闪而过。 */
    private static final long MIN_LOADING_MS = 500L;

    private final WordRepository repository;
    private final LiveData<List<Word>> allWords;
    private final LiveData<List<Word>> displayWords;
    private final MutableLiveData<String> keyword = new MutableLiveData<>("");
    private final MutableLiveData<List<Word>> dueWords =
            new MutableLiveData<>(Collections.emptyList());
    private final MutableLiveData<String> message = new MutableLiveData<>();
    private final MutableLiveData<String> error = new MutableLiveData<>();

    /** 列表加载状态：首次从数据库读取完成前为 true。 */
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(true);

    /** ViewModel 销毁后置为 true，异步回调不再更新 UI（避免内存泄漏与空指针）。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final long createdTime = System.currentTimeMillis();
    private final Runnable hideLoading = () -> loading.setValue(false);

    /** 单词表变化后：结束 Loading，并刷新“待复习”数量。 */
    private final Observer<List<Word>> wordsObserver = words -> {
        if (cancelled.get()) {
            return;
        }
        long remain = MIN_LOADING_MS - (System.currentTimeMillis() - createdTime);
        if (remain > 0) {
            mainHandler.postDelayed(hideLoading, remain);
        } else {
            loading.setValue(false);
        }
        refreshDueWords();
    };

    public WordViewModel(@NonNull Application application) {
        super(application);
        repository = WordRepository.getInstance(application);
        allWords = repository.observeAllWords();
        displayWords = Transformations.switchMap(keyword, query -> {
            if (query == null || query.trim().isEmpty()) {
                return allWords;
            }
            return repository.observeSearchWords(query.trim());
        });
        allWords.observeForever(wordsObserver);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelled.set(true);
        allWords.removeObserver(wordsObserver);
        mainHandler.removeCallbacks(hideLoading);
    }

    public LiveData<List<Word>> getAllWords() {
        return allWords;
    }

    /** 当前展示的列表：搜索时返回匹配结果，否则返回全部单词。 */
    public LiveData<List<Word>> getDisplayWords() {
        return displayWords;
    }

    public void setKeyword(String query) {
        keyword.setValue(query == null ? "" : query.trim());
    }

    public LiveData<List<Word>> getDueWords() {
        return dueWords;
    }

    /** 一次性提示消息（保存成功 / 删除成功 / 输入校验）。 */
    public LiveData<String> getMessage() {
        return message;
    }

    /** 错误态：加载待复习数据失败时展示，并提供重试。 */
    public LiveData<String> getError() {
        return error;
    }

    /** 列表 Loading 状态：Loading UI 直接观察它。 */
    public LiveData<Boolean> isLoading() {
        return loading;
    }

    // ==================== 增 ====================

    public void addWord(String wordText, String meaning, int difficulty) {
        if (wordText == null || wordText.trim().isEmpty()) {
            message.setValue("请输入单词");
            return;
        }
        String word = wordText.trim();
        String meaningText = meaning == null ? "" : meaning.trim();
        if (meaningText.isEmpty()) {
            meaningText = "（暂无释义）";
        }

        Word newWord = new Word(word, meaningText, difficulty, Word.STATE_LEARNING);
        repository.insertWordWithFirstReview(newWord, new WordRepository.Callback<Long>() {
            @Override
            public void onResult(Long wordId) {
                if (cancelled.get()) {
                    return;
                }
                if (wordId != null && wordId > 0) {
                    message.setValue("已保存：" + word);
                } else {
                    message.setValue("保存失败：" + word);
                }
            }

            @Override
            public void onError(Throwable e) {
                if (!cancelled.get()) {
                    message.setValue("保存失败：" + e.getMessage());
                }
            }
        });
    }

    // ==================== 删 ====================

    public void deleteWord(Word word) {
        repository.deleteWord(word, new WordRepository.Callback<Integer>() {
            @Override
            public void onResult(Integer ignored) {
                if (!cancelled.get()) {
                    message.setValue("已删除：" + word.getWord());
                }
            }

            @Override
            public void onError(Throwable e) {
                if (!cancelled.get()) {
                    message.setValue("删除失败：" + e.getMessage());
                }
            }
        });
    }

    // ==================== 改 ====================

    /** 在“学习中 / 已掌握”之间切换记忆状态。 */
    public void toggleMastered(Word word) {
        int nextState = word.getMemoryState() == Word.STATE_MASTERED
                ? Word.STATE_LEARNING
                : Word.STATE_MASTERED;
        word.setMemoryState(nextState);
        repository.updateWord(word, new WordRepository.Callback<Integer>() {
            @Override
            public void onResult(Integer ignored) {
                if (!cancelled.get()) {
                    message.setValue(word.getWord()
                            + (nextState == Word.STATE_MASTERED ? " 已标记为掌握" : " 已标记为学习中"));
                }
            }

            @Override
            public void onError(Throwable e) {
                if (!cancelled.get()) {
                    message.setValue("更新失败：" + e.getMessage());
                }
            }
        });
    }

    // ==================== 查 ====================

    /** 刷新待复习单词列表（由 Repository 在 IO 线程查询），失败时进入错误态。 */
    public void refreshDueWords() {
        repository.getDueWords(System.currentTimeMillis(), new WordRepository.Callback<List<Word>>() {
            @Override
            public void onResult(List<Word> list) {
                if (cancelled.get()) {
                    return;
                }
                error.setValue(null);
                dueWords.setValue(list == null ? Collections.emptyList() : list);
            }

            @Override
            public void onError(Throwable e) {
                if (!cancelled.get()) {
                    error.setValue("待复习数据加载失败：" + e.getMessage());
                }
            }
        });
    }

    /** 错误态下的重试。 */
    public void retry() {
        error.setValue(null);
        refreshDueWords();
    }
}
