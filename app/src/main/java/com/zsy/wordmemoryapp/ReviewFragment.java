package com.zsy.wordmemoryapp;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.button.MaterialButton;

/**
 * 复习测试页：一次展示一个待复习单词，用户选择「记住了 / 忘记了」后，
 * 由艾宾浩斯算法更新复习记录并切换到下一个单词；队列为空时展示空态，
 * 加载失败时展示错误态与重试按钮。
 */
public class ReviewFragment extends Fragment {

    private ReviewViewModel viewModel;

    private TextView tvProgress;
    private TextView tvWord;
    private TextView tvMeaning;
    private TextView tvEmpty;
    private TextView tvReviewError;
    private View quizGroup;
    private View loading;
    private View errorGroup;

    private MaterialButton btnRemember;
    private MaterialButton btnForget;
    private MaterialButton btnVague;
    private MaterialButton btnShowMeaning;
    /** 当前单词是否已揭示释义（先回忆、再看释义）。 */
    private boolean meaningRevealed = false;

    public ReviewFragment() {
        super(R.layout.fragment_review);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ReviewViewModel.class);

        tvProgress = view.findViewById(R.id.tvReviewProgress);
        tvWord = view.findViewById(R.id.tvReviewWord);
        tvMeaning = view.findViewById(R.id.tvReviewMeaning);
        tvEmpty = view.findViewById(R.id.tvReviewEmpty);
        tvReviewError = view.findViewById(R.id.tvReviewError);
        quizGroup = view.findViewById(R.id.quizGroup);
        loading = view.findViewById(R.id.pbReviewLoading);
        errorGroup = view.findViewById(R.id.reviewErrorGroup);
        btnRemember = view.findViewById(R.id.btnRemember);
        btnForget = view.findViewById(R.id.btnForget);
        btnVague = view.findViewById(R.id.btnVague);
        btnShowMeaning = view.findViewById(R.id.btnShowMeaning);
        MaterialButton btnRetry = view.findViewById(R.id.btnReviewRetry);

        btnRemember.setOnClickListener(v -> viewModel.answer(ReviewRecord.RESULT_KNOWN));
        btnForget.setOnClickListener(v -> viewModel.answer(ReviewRecord.RESULT_FORGOT));
        btnVague.setOnClickListener(v -> viewModel.answer(ReviewRecord.RESULT_VAGUE));
        btnShowMeaning.setOnClickListener(v -> {
            meaningRevealed = true;
            updateUi();
        });
        btnRetry.setOnClickListener(v -> viewModel.retry());

        viewModel.getCurrentWord().observe(getViewLifecycleOwner(), word -> {
            meaningRevealed = false;
            tvWord.setText(word == null ? "" : word.getWord());
            tvMeaning.setText(word == null ? "" : word.getMeaning());
            updateUi();
        });
        viewModel.getCurrentIndex().observe(getViewLifecycleOwner(), index -> updateUi());
        viewModel.getTotalCount().observe(getViewLifecycleOwner(), total -> updateUi());
        viewModel.getFinished().observe(getViewLifecycleOwner(), finished -> updateUi());
        viewModel.isLoading().observe(getViewLifecycleOwner(), isLoading -> updateUi());
        viewModel.getError().observe(getViewLifecycleOwner(), error -> {
            if (!TextUtils.isEmpty(error)) {
                tvReviewError.setText(error);
            }
            updateUi();
        });

        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (!TextUtils.isEmpty(message)) {
                UiUtils.showToast(requireContext(), message);
            }
        });

        viewModel.loadQueue();
    }

    @Override
    public void onResume() {
        super.onResume();
        // 上一轮已经答完时，回到页面自动重新生成队列（可能刚导入了词库/新增了单词）
        if (viewModel != null
                && Boolean.TRUE.equals(viewModel.getFinished().getValue())
                && !Boolean.TRUE.equals(viewModel.isLoading().getValue())
                && TextUtils.isEmpty(viewModel.getError().getValue())) {
            viewModel.loadQueue();
        }
    }

    private void updateUi() {
        boolean isLoading = Boolean.TRUE.equals(viewModel.isLoading().getValue());
        boolean isFinished = Boolean.TRUE.equals(viewModel.getFinished().getValue());
        boolean hasError = !TextUtils.isEmpty(viewModel.getError().getValue());
        Word word = viewModel.getCurrentWord().getValue();
        Integer index = viewModel.getCurrentIndex().getValue();
        Integer total = viewModel.getTotalCount().getValue();
        int currentIndex = index == null ? 0 : index;
        int totalCount = total == null ? 0 : total;

        errorGroup.setVisibility(hasError ? View.VISIBLE : View.GONE);
        loading.setVisibility(!hasError && isLoading ? View.VISIBLE : View.GONE);

        boolean showQuiz = !hasError && !isLoading && !isFinished && word != null;
        quizGroup.setVisibility(showQuiz ? View.VISIBLE : View.GONE);
        btnRemember.setEnabled(showQuiz);
        btnForget.setEnabled(showQuiz);
        btnVague.setEnabled(showQuiz);
        btnShowMeaning.setVisibility(showQuiz && !meaningRevealed ? View.VISIBLE : View.GONE);
        tvMeaning.setVisibility(showQuiz && meaningRevealed ? View.VISIBLE : View.GONE);

        boolean showEmpty = !hasError && !isLoading && !showQuiz;
        tvEmpty.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        if (showEmpty) {
            tvEmpty.setText(totalCount > 0 ? R.string.review_finished : R.string.review_empty);
        }

        if (hasError) {
            tvProgress.setText(R.string.review_progress_default);
        } else if (showQuiz) {
            tvProgress.setText(getString(R.string.review_progress, currentIndex, totalCount));
        } else if (isFinished && totalCount > 0) {
            tvProgress.setText(getString(R.string.review_progress, totalCount, totalCount));
        } else {
            tvProgress.setText(R.string.review_progress_default);
        }
    }
}
