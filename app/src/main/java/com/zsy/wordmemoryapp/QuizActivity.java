package com.zsy.wordmemoryapp;

import android.content.res.ColorStateList;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 单词小测试模式：从词库随机抽取单词，展示 4 个释义选项，答完给出得分。
 *
 * <p>边界处理：</p>
 * <ul>
 *     <li>词库为空：展示空态并引导去添加单词；</li>
 *     <li>单词不足 4 个 / 释义重复：选项数量自适应，不会死循环；</li>
 *     <li>全部答完：展示得分页，可再来一次。</li>
 * </ul>
 */
public class QuizActivity extends AppCompatActivity {

    private static final int MAX_QUESTIONS = 10;
    private static final int MAX_OPTIONS = 4;
    private static final int COLOR_CORRECT = Color.parseColor("#2E7D32");
    private static final int COLOR_WRONG = Color.parseColor("#C62828");

    private TextView tvProgress;
    private TextView tvQuestion;
    private TextView tvFeedback;
    private TextView tvResult;
    private LinearLayout optionsContainer;
    private View quizGroup;
    private View loadingGroup;
    private View emptyGroup;
    private View resultGroup;
    private MaterialButton btnNext;

    private final List<Question> questions = new ArrayList<>();
    private int index = 0;
    private int score = 0;
    private boolean answered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quiz);

        tvProgress = findViewById(R.id.tvQuizProgress);
        tvQuestion = findViewById(R.id.tvQuizQuestion);
        tvFeedback = findViewById(R.id.tvQuizFeedback);
        tvResult = findViewById(R.id.tvQuizResult);
        optionsContainer = findViewById(R.id.quizOptions);
        quizGroup = findViewById(R.id.quizGroup);
        loadingGroup = findViewById(R.id.quizLoading);
        emptyGroup = findViewById(R.id.quizEmpty);
        resultGroup = findViewById(R.id.quizResultGroup);
        btnNext = findViewById(R.id.btnQuizNext);
        MaterialButton btnAgain = findViewById(R.id.btnQuizAgain);

        findViewById(R.id.btnQuizBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnQuizEmptyAdd).setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
        btnNext.setOnClickListener(v -> goNext());
        btnAgain.setOnClickListener(v -> startQuiz());

        loadWords();
    }

    /** 读取词库：为空或失败时展示空态，不崩溃。 */
    private void loadWords() {
        showOnly(loadingGroup);
        WordRepository.getInstance(this).getAllWords(new WordRepository.Callback<List<Word>>() {
            @Override
            public void onResult(List<Word> words) {
                if (words == null || words.isEmpty()) {
                    showOnly(emptyGroup);
                    return;
                }
                buildQuestions(words);
                startQuiz();
            }

            @Override
            public void onError(Throwable e) {
                showOnly(emptyGroup);
            }
        });
    }

    /** 随机抽题、随机干扰项；选项数量受词库大小与去重后的释义数量限制。 */
    private void buildQuestions(List<Word> words) {
        questions.clear();
        List<Word> shuffled = new ArrayList<>(words);
        Collections.shuffle(shuffled, new Random(System.nanoTime()));

        Set<String> distinctMeanings = new HashSet<>();
        for (Word word : words) {
            distinctMeanings.add(word.getMeaning());
        }
        int optionTarget = Math.min(MAX_OPTIONS, Math.max(1, distinctMeanings.size()));

        Random random = new Random();
        int count = Math.min(MAX_QUESTIONS, shuffled.size());
        for (int i = 0; i < count; i++) {
            Word word = shuffled.get(i);
            List<String> options = new ArrayList<>();
            options.add(word.getMeaning());

            int attempts = 0;
            while (options.size() < optionTarget && attempts < 200) {
                attempts++;
                Word other = words.get(random.nextInt(words.size()));
                if (!options.contains(other.getMeaning())) {
                    options.add(other.getMeaning());
                }
            }
            Collections.shuffle(options, random);
            questions.add(new Question(word.getWord(), options,
                    options.indexOf(word.getMeaning())));
        }
    }

    private void startQuiz() {
        index = 0;
        score = 0;
        if (questions.isEmpty()) {
            showOnly(emptyGroup);
            return;
        }
        showOnly(quizGroup);
        renderQuestion();
    }

    private void renderQuestion() {
        answered = false;
        Question question = questions.get(index);

        tvProgress.setText(getString(R.string.quiz_progress, index + 1, questions.size()));
        tvQuestion.setText(question.word);
        tvFeedback.setVisibility(View.GONE);
        btnNext.setVisibility(View.GONE);

        optionsContainer.removeAllViews();
        for (int i = 0; i < question.options.size(); i++) {
            final int choice = i;
            MaterialButton option = new MaterialButton(this);
            option.setText(question.options.get(i));
            option.setAllCaps(false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = getResources().getDimensionPixelSize(R.dimen.quiz_option_gap);
            option.setLayoutParams(params);
            option.setOnClickListener(v -> answer(choice));
            optionsContainer.addView(option);
        }
    }

    private void answer(int choice) {
        if (answered) {
            return;
        }
        answered = true;
        Question question = questions.get(index);
        boolean correct = choice == question.correctIndex;
        if (correct) {
            score++;
        }

        for (int i = 0; i < optionsContainer.getChildCount(); i++) {
            MaterialButton option = (MaterialButton) optionsContainer.getChildAt(i);
            option.setEnabled(false);
            if (i == question.correctIndex) {
                option.setBackgroundTintList(ColorStateList.valueOf(COLOR_CORRECT));
            } else if (i == choice) {
                option.setBackgroundTintList(ColorStateList.valueOf(COLOR_WRONG));
            }
        }

        tvFeedback.setText(correct ? R.string.quiz_correct : R.string.quiz_wrong);
        tvFeedback.setVisibility(View.VISIBLE);
        btnNext.setText(index == questions.size() - 1
                ? R.string.quiz_finish : R.string.quiz_next);
        btnNext.setVisibility(View.VISIBLE);
    }

    private void goNext() {
        if (index >= questions.size() - 1) {
            showResult();
            return;
        }
        index++;
        renderQuestion();
    }

    private void showResult() {
        showOnly(resultGroup);
        tvResult.setText(getString(R.string.quiz_result, score, questions.size()));
    }

    private void showOnly(View target) {
        quizGroup.setVisibility(target == quizGroup ? View.VISIBLE : View.GONE);
        loadingGroup.setVisibility(target == loadingGroup ? View.VISIBLE : View.GONE);
        emptyGroup.setVisibility(target == emptyGroup ? View.VISIBLE : View.GONE);
        resultGroup.setVisibility(target == resultGroup ? View.VISIBLE : View.GONE);
    }

    /** 一道选择题。 */
    private static class Question {
        final String word;
        final List<String> options;
        final int correctIndex;

        Question(String word, List<String> options, int correctIndex) {
            this.word = word;
            this.options = options;
            this.correctIndex = correctIndex;
        }
    }
}
