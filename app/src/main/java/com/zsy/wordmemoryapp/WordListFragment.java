package com.zsy.wordmemoryapp;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

import java.util.List;

/**
 * 单词列表页：RecyclerView 展示数据库中的单词，点击条目进入详情页编辑。
 * 新增单词也走详情页表单（wordId = -1）。
 *
 * <p>数据链路：Room -> WordRepository -> WordViewModel(LiveData) -> Fragment。
 * 观察 LiveData 即可在数据变化时自动刷新界面；首次读取完成前展示 Loading UI，
 * 查询失败时展示错误态与重试按钮。</p>
 */
public class WordListFragment extends Fragment implements WordAdapter.OnWordActionListener {

    private WordViewModel viewModel;
    private WordAdapter adapter;

    private TextView tvDueInfo;
    private TextView tvEmpty;
    private RecyclerView rvWords;
    private View loadingGroup;
    private View errorGroup;
    private TextView tvListError;

    /** 当前是否处于加载中、错误信息与最近一次拿到的单词列表，用于统一决定四种状态。 */
    private boolean loading = true;
    private String errorText;
    private String currentQuery = "";
    private List<Word> latestWords;

    public WordListFragment() {
        super(R.layout.fragment_word_list);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(WordViewModel.class);

        tvDueInfo = view.findViewById(R.id.tvDueInfo);
        tvEmpty = view.findViewById(R.id.tvEmpty);
        rvWords = view.findViewById(R.id.rvWords);
        loadingGroup = view.findViewById(R.id.loadingGroup);
        errorGroup = view.findViewById(R.id.errorGroup);
        tvListError = view.findViewById(R.id.tvListError);
        MaterialButton btnNewWord = view.findViewById(R.id.btnNewWord);
        MaterialButton btnRetry = view.findViewById(R.id.btnRetry);
        EditText etSearch = view.findViewById(R.id.etSearch);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                currentQuery = s == null ? "" : s.toString().trim();
                viewModel.setKeyword(currentQuery);
            }
        });

        adapter = new WordAdapter(this);
        rvWords.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvWords.setAdapter(adapter);

        btnNewWord.setOnClickListener(v -> openDetail(WordDetailFragment.NEW_WORD_ID));
        btnRetry.setOnClickListener(v -> viewModel.retry());

        // 加载状态：数据库首次读取完成前显示 Loading
        viewModel.isLoading().observe(getViewLifecycleOwner(), isLoading -> {
            loading = isLoading != null && isLoading;
            renderContent();
        });

        // 观察数据库：新增/删除/修改后 Room 会自动推送最新数据，搜索时推送匹配结果
        viewModel.getDisplayWords().observe(getViewLifecycleOwner(), words -> {
            latestWords = words;
            renderContent();
        });

        // 错误态：查询失败时展示错误信息与重试
        viewModel.getError().observe(getViewLifecycleOwner(), error -> {
            errorText = error;
            renderContent();
        });

        viewModel.getDueWords().observe(getViewLifecycleOwner(), this::showDueWords);

        viewModel.getMessage().observe(getViewLifecycleOwner(), message -> {
            if (!TextUtils.isEmpty(message)) {
                UiUtils.showToast(requireContext(), message);
            }
        });

        viewModel.refreshDueWords();
    }

    /** 统一控制四种状态：加载中 / 有数据 / 空列表 / 错误。 */
    private void renderContent() {
        boolean hasError = !TextUtils.isEmpty(errorText);
        boolean isEmpty = latestWords == null || latestWords.isEmpty();

        errorGroup.setVisibility(hasError ? View.VISIBLE : View.GONE);
        if (hasError) {
            tvListError.setText(errorText);
        }

        boolean showLoading = !hasError && loading;
        loadingGroup.setVisibility(showLoading ? View.VISIBLE : View.GONE);
        rvWords.setVisibility(!hasError && !loading && !isEmpty ? View.VISIBLE : View.GONE);
        tvEmpty.setVisibility(!hasError && !loading && isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            tvEmpty.setText(TextUtils.isEmpty(currentQuery)
                    ? R.string.word_list_empty : R.string.word_list_no_match);
        }

        if (adapter != null) {
            adapter.submitList(latestWords);
        }
    }

    private void showDueWords(List<Word> dueWords) {
        int count = dueWords == null ? 0 : dueWords.size();
        if (count == 0) {
            tvDueInfo.setText(R.string.due_empty);
            return;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(count, 3); i++) {
            if (i > 0) {
                names.append("、");
            }
            names.append(dueWords.get(i).getWord());
        }
        if (count > 3) {
            names.append(" 等");
        }
        tvDueInfo.setText(getString(R.string.due_count_with_names, count, names.toString()));
    }

    private void openDetail(long wordId) {
        Bundle args = new Bundle();
        args.putLong(WordDetailFragment.ARG_WORD_ID, wordId);
        NavHostFragment.findNavController(WordListFragment.this)
                .navigate(R.id.action_wordList_to_wordDetail, args);
    }

    // ==================== 列表条目事件 ====================

    @Override
    public void onWordClick(Word word) {
        openDetail(word.getId());
    }

    @Override
    public void onToggleMastered(Word word) {
        viewModel.toggleMastered(word);
    }

    @Override
    public void onDelete(Word word) {
        viewModel.deleteWord(word);
    }
}
