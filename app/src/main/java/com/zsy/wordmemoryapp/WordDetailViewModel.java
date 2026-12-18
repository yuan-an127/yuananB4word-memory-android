package com.zsy.wordmemoryapp;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单词详情页的 ViewModel：负责按 id 读取单词，以及新增 / 编辑 / 删除的持久化。
 * ViewModel 销毁后异步回调直接丢弃，避免持已销毁界面的引用造成泄漏。
 */
public class WordDetailViewModel extends AndroidViewModel {

    private final WordRepository repository;
    private final MutableLiveData<Word> word = new MutableLiveData<>();
    private final MutableLiveData<String> message = new MutableLiveData<>();
    /** 保存或删除成功后置为 true，界面据此返回列表。 */
    private final MutableLiveData<Boolean> done = new MutableLiveData<>();
    /** 编辑模式的加载状态与错误态。 */
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(false);
    private final MutableLiveData<String> error = new MutableLiveData<>();
    /** AI 生成释义的加载状态与结果。 */
    private final MutableLiveData<Boolean> aiLoading = new MutableLiveData<>(false);
    private final MutableLiveData<String> aiMeaning = new MutableLiveData<>();

    private final DeepSeekApi deepSeekApi = new DeepSeekApi();
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();

    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public WordDetailViewModel(@NonNull Application application) {
        super(application);
        repository = WordRepository.getInstance(application);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelled.set(true);
        aiExecutor.shutdownNow();
    }

    public LiveData<Word> getWord() {
        return word;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<Boolean> getDone() {
        return done;
    }

    public LiveData<Boolean> getLoading() {
        return loading;
    }

    public LiveData<String> getError() {
        return error;
    }

    public LiveData<Boolean> getAiLoading() {
        return aiLoading;
    }

    public LiveData<String> getAiMeaning() {
        return aiMeaning;
    }

    /** 调用 DeepSeek API 为当前输入的单词生成中文释义（后台线程，带取消标记）。 */
    public void generateMeaning(String wordText) {
        if (wordText == null || wordText.trim().isEmpty()) {
            message.setValue("请先输入单词");
            return;
        }
        if (Boolean.TRUE.equals(aiLoading.getValue())) {
            return;
        }
        final String word = wordText.trim();
        aiLoading.setValue(true);
        aiExecutor.execute(() -> {
            try {
                String meaning = deepSeekApi.getWordExplain(word);
                if (cancelled.get()) {
                    return;
                }
                aiLoading.postValue(false);
                aiMeaning.postValue(meaning);
                message.postValue("AI 已生成释义");
            } catch (DeepSeekApi.ApiKeyException e) {
                failAi("密钥错误：" + e.getMessage());
            } catch (DeepSeekApi.NetworkTimeoutException e) {
                failAi("网络超时：" + e.getMessage());
            } catch (Exception e) {
                failAi("AI 请求失败：" + e.getMessage());
            }
        });
    }

    private void failAi(String msg) {
        if (cancelled.get()) {
            return;
        }
        aiLoading.postValue(false);
        message.postValue(msg);
    }

    /** 编辑模式：按 id 读取已有单词。 */
    public void load(long wordId) {
        if (wordId <= 0) {
            return;
        }
        loading.setValue(true);
        error.setValue(null);
        repository.getWordById(wordId, new WordRepository.Callback<Word>() {
            @Override
            public void onResult(Word loaded) {
                if (cancelled.get()) {
                    return;
                }
                loading.setValue(false);
                if (loaded == null) {
                    error.setValue("单词加载失败：数据不存在");
                    return;
                }
                word.setValue(loaded);
            }

            @Override
            public void onError(Throwable e) {
                if (cancelled.get()) {
                    return;
                }
                loading.setValue(false);
                error.setValue("单词加载失败：" + (e.getMessage() == null ? "数据库异常" : e.getMessage()));
            }
        });
    }

    /** 保存：wordId > 0 为更新，否则为新增（同时生成首条复习记录）。 */
    public void save(long wordId, String wordText, String meaning, int difficulty, int memoryState) {
        Word newWord = new Word(wordText, meaning, difficulty, memoryState);
        if (wordId > 0) {
            newWord.setId(wordId);
            repository.updateWord(newWord, new WordRepository.Callback<Integer>() {
                @Override
                public void onResult(Integer ignored) {
                    if (!cancelled.get()) {
                        message.setValue("已保存修改：" + wordText);
                        done.setValue(true);
                    }
                }

                @Override
                public void onError(Throwable e) {
                    if (!cancelled.get()) {
                        message.setValue("保存失败：" + e.getMessage());
                    }
                }
            });
        } else {
            repository.insertWordWithFirstReview(newWord, new WordRepository.Callback<Long>() {
                @Override
                public void onResult(Long id) {
                    if (cancelled.get()) {
                        return;
                    }
                    if (id != null && id > 0) {
                        message.setValue("已添加：" + wordText);
                        done.setValue(true);
                    } else {
                        message.setValue("保存失败：" + wordText);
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
    }

    /** 删除单词，关联的复习记录会级联删除。 */
    public void delete(Word word) {
        repository.deleteWord(word, new WordRepository.Callback<Integer>() {
            @Override
            public void onResult(Integer ignored) {
                if (!cancelled.get()) {
                    message.setValue("已删除：" + word.getWord());
                    done.setValue(true);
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
}
