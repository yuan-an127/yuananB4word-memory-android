package com.zsy.wordmemoryapp;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 复习页 ViewModel：生成当日复习队列，按“一次一个单词”的答题流程推进，
 * 并根据「记住 / 忘记」调用艾宾浩斯算法安排下次复习。
 */
public class ReviewViewModel extends AndroidViewModel {

    private final WordRepository repository;

    /** 当前正在作答的单词。 */
    private final MutableLiveData<Word> currentWord = new MutableLiveData<>();
    /** 当前第几个（从 1 开始）与队列总数，用于进度展示。 */
    private final MutableLiveData<Integer> currentIndex = new MutableLiveData<>(0);
    private final MutableLiveData<Integer> totalCount = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> loading = new MutableLiveData<>(true);
    /** 队列为空或全部答完。 */
    private final MutableLiveData<Boolean> finished = new MutableLiveData<>(true);
    private final MutableLiveData<String> message = new MutableLiveData<>();
    /** 错误态：队列加载失败时展示，并提供重试。 */
    private final MutableLiveData<String> error = new MutableLiveData<>();

    private final List<Word> queue = new ArrayList<>();
    private int index = 0;
    private boolean answering = false;

    /** ViewModel 销毁后置为 true，异步回调不再更新 UI（避免内存泄漏）。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    public ReviewViewModel(@NonNull Application application) {
        super(application);
        repository = WordRepository.getInstance(application);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelled.set(true);
        queue.clear();
    }

    public LiveData<Word> getCurrentWord() {
        return currentWord;
    }

    public LiveData<Integer> getCurrentIndex() {
        return currentIndex;
    }

    public LiveData<Integer> getTotalCount() {
        return totalCount;
    }

    public LiveData<Boolean> isLoading() {
        return loading;
    }

    public LiveData<Boolean> getFinished() {
        return finished;
    }

    public LiveData<String> getMessage() {
        return message;
    }

    public LiveData<String> getError() {
        return error;
    }

    /** 生成当日复习队列：先取待复习记录，再用 {@link ReviewScheduler} 算法筛出已到期的。 */
    public void loadQueue() {
        if (answering) {
            // 正在提交答题结果时不要重置队列，避免下标越界 / 结果丢失
            return;
        }
        loading.setValue(true);
        error.setValue(null);
        final long now = System.currentTimeMillis();
        repository.getPendingReviewRecords(new WordRepository.Callback<List<ReviewRecord>>() {
            @Override
            public void onResult(List<ReviewRecord> records) {
                if (cancelled.get()) {
                    return;
                }
                List<ReviewRecord> dueRecords = ReviewScheduler.buildDailyQueue(records, now);
                if (dueRecords.isEmpty()) {
                    queue.clear();
                    index = 0;
                    loading.setValue(false);
                    publish();
                    return;
                }
                final Map<Long, Long> dueTimeByWord = new HashMap<>();
                List<Long> wordIds = new ArrayList<>();
                for (ReviewRecord record : dueRecords) {
                    wordIds.add(record.getWordId());
                    dueTimeByWord.put(record.getWordId(), record.getNextReviewTime());
                }
                repository.getWordsByIds(wordIds, new WordRepository.Callback<List<Word>>() {
                    @Override
                    public void onResult(List<Word> words) {
                        if (cancelled.get()) {
                            return;
                        }
                        queue.clear();
                        if (words != null) {
                            Collections.sort(words, (left, right) -> Long.compare(
                                    dueTimeByWord.get(left.getId()), dueTimeByWord.get(right.getId())));
                            queue.addAll(words);
                        }
                        index = 0;
                        loading.setValue(false);
                        publish();
                    }

                    @Override
                    public void onError(Throwable e) {
                        failLoading(e);
                    }
                });
            }

            @Override
            public void onError(Throwable e) {
                failLoading(e);
            }
        });
    }

    /** 作答：记住 {@link ReviewRecord#RESULT_KNOWN} / 忘记 {@link ReviewRecord#RESULT_FORGOT}。 */
    public void answer(int result) {
        Word word = currentWord.getValue();
        if (word == null || answering || cancelled.get()) {
            return;
        }
        answering = true;
        repository.getReviewRecordsForWord(word.getId(), new WordRepository.Callback<List<ReviewRecord>>() {
            @Override
            public void onResult(List<ReviewRecord> records) {
                if (cancelled.get()) {
                    return;
                }
                ReviewRecord pending = findPending(records);
                if (pending == null) {
                    // 没有待复习记录时直接跳到下一个，避免卡住
                    message.setValue("「" + word.getWord() + "」没有待复习记录");
                    advance();
                    return;
                }

                long now = System.currentTimeMillis();
                int oldStage = pending.getReviewStage();
                int newStage = ReviewScheduler.nextStage(oldStage, result);
                long nextTime = ReviewScheduler.nextReviewTime(oldStage, result, now);

                // 1. 本次复习结果写回历史记录
                pending.setReviewResult(result);
                pending.setReviewedAt(now);
                repository.updateReviewRecord(pending, new WordRepository.Callback<Integer>() {
                    @Override
                    public void onResult(Integer ignored) {
                        // 2. 按算法生成下一次待复习记录
                        repository.insertReviewRecord(
                                ReviewRecord.pending(word.getId(), newStage, nextTime),
                                new WordRepository.Callback<Long>() {
                                    @Override
                                    public void onResult(Long recordId) {
                                        if (cancelled.get()) {
                                            return;
                                        }
                                        String label = result == ReviewRecord.RESULT_KNOWN ? "记住了"
                                                : (result == ReviewRecord.RESULT_VAGUE ? "有点模糊" : "忘记了");
                                        message.setValue("「" + word.getWord() + "」" + label
                                                + "，下次复习：" + formatTime(nextTime));
                                        // 3. 到达最后阶段视为已掌握
                                        if (ReviewScheduler.isMasteredStage(newStage)) {
                                            word.setMemoryState(Word.STATE_MASTERED);
                                            repository.updateWord(word, new WordRepository.Callback<Integer>() {
                                                @Override
                                                public void onResult(Integer ignored) {
                                                }
                                            });
                                        }
                                        advance();
                                    }

                                    @Override
                                    public void onError(Throwable e) {
                                        failAnswer(e);
                                    }
                                });
                    }

                    @Override
                    public void onError(Throwable e) {
                        failAnswer(e);
                    }
                });
            }

            @Override
            public void onError(Throwable e) {
                failAnswer(e);
            }
        });
    }

    /** 错误态重试。 */
    public void retry() {
        error.setValue(null);
        loadQueue();
    }

    private void failLoading(Throwable e) {
        if (cancelled.get()) {
            return;
        }
        loading.setValue(false);
        error.setValue("复习队列加载失败：" + (e.getMessage() == null ? "数据库异常" : e.getMessage()));
    }

    private void failAnswer(Throwable e) {
        if (cancelled.get()) {
            return;
        }
        answering = false;
        message.setValue("复习记录保存失败：" + (e.getMessage() == null ? "数据库异常" : e.getMessage()));
    }

    /** 进入下一个单词；全部答完则展示空态。 */
    private void advance() {
        index++;
        answering = false;
        publish();
    }

    private void publish() {
        // 边界保护：队列为 0 或答题过程中队列变化时不越界
        if (index < 0) {
            index = 0;
        }
        if (index > queue.size()) {
            index = queue.size();
        }
        boolean done = queue.isEmpty() || index >= queue.size();
        totalCount.setValue(queue.size());
        currentIndex.setValue(done ? queue.size() : index + 1);
        finished.setValue(done);
        currentWord.setValue(done ? null : queue.get(index));
    }

    private ReviewRecord findPending(List<ReviewRecord> records) {
        if (records == null) {
            return null;
        }
        for (ReviewRecord record : records) {
            if (record.isPending()) {
                return record;
            }
        }
        return null;
    }

    private String formatTime(long time) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(time));
    }
}
