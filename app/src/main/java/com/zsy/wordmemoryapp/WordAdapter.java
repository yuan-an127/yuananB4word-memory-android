package com.zsy.wordmemoryapp;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

/**
 * 单词列表适配器：使用 ListAdapter + DiffUtil，只刷新变化的条目，
 * 避免 notifyDataSetChanged 造成的整表重绘，长列表滚动更流畅。
 */
public class WordAdapter extends ListAdapter<Word, WordAdapter.WordViewHolder> {

    public interface OnWordActionListener {
        void onWordClick(Word word);

        void onToggleMastered(Word word);

        void onDelete(Word word);
    }

    private static final DiffUtil.ItemCallback<Word> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Word>() {
                @Override
                public boolean areItemsTheSame(@NonNull Word oldItem, @NonNull Word newItem) {
                    return oldItem.getId() == newItem.getId();
                }

                @Override
                public boolean areContentsTheSame(@NonNull Word oldItem, @NonNull Word newItem) {
                    return oldItem.getWord().equals(newItem.getWord())
                            && oldItem.getMeaning().equals(newItem.getMeaning())
                            && oldItem.getDifficulty() == newItem.getDifficulty()
                            && oldItem.getMemoryState() == newItem.getMemoryState();
                }
            };

    private final OnWordActionListener listener;

    public WordAdapter(OnWordActionListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public WordViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_word, parent, false);
        return new WordViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull WordViewHolder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    static class WordViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvWord;
        private final TextView tvMeaning;
        private final TextView tvState;
        private final Button btnMastered;
        private final Button btnDelete;

        WordViewHolder(@NonNull View itemView) {
            super(itemView);
            tvWord = itemView.findViewById(R.id.tvItemWord);
            tvMeaning = itemView.findViewById(R.id.tvItemMeaning);
            tvState = itemView.findViewById(R.id.tvItemState);
            btnMastered = itemView.findViewById(R.id.btnItemMastered);
            btnDelete = itemView.findViewById(R.id.btnItemDelete);
        }

        void bind(Word word, OnWordActionListener listener) {
            tvWord.setText(word.getWord());
            tvMeaning.setText(word.getMeaning());

            boolean mastered = word.getMemoryState() == Word.STATE_MASTERED;
            tvState.setText(mastered ? R.string.state_mastered : R.string.state_learning);
            btnMastered.setText(mastered ? R.string.btn_unmark_mastered : R.string.btn_mark_mastered);

            itemView.setOnClickListener(v -> listener.onWordClick(word));
            btnMastered.setOnClickListener(v -> listener.onToggleMastered(word));
            btnDelete.setOnClickListener(v -> listener.onDelete(word));
        }
    }
}
