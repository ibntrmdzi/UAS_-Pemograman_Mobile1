package com.example.todolist;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;

public class NotesAdapter extends RecyclerView.Adapter<NotesAdapter.VH> {

    public interface OnItemActionListener {
        void onEdit(int position, NoteModel note);
        void onDelete(int position, NoteModel note);
    }

    private final Context ctx;
    private final ArrayList<NoteModel> list;
    private final OnItemActionListener listener;

    // Backward-compatible constructor
    public NotesAdapter(Context ctx, ArrayList<NoteModel> list) {
        this(ctx, list, null);
    }

    // Preferred constructor with listener
    public NotesAdapter(Context ctx, ArrayList<NoteModel> list, OnItemActionListener listener) {
        this.ctx = ctx;
        this.list = list != null ? list : new ArrayList<>();
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(ctx).inflate(R.layout.item_note, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        NoteModel n = list.get(position);
        holder.title.setText(n.getTitle() != null ? n.getTitle() : "");
        holder.snippet.setText(n.getContent() != null ? n.getContent() : "");

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            NoteModel note = list.get(pos);
            if (listener != null) listener.onEdit(pos, note);
            else if (ctx instanceof MainActivity) ((MainActivity) ctx).openEditForIndex(pos, note);
        });

        holder.itemView.setOnLongClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return true;
            NoteModel note = list.get(pos);
            if (listener != null) listener.onDelete(pos, note);
            else {
                // fallback: if no listener, trigger edit as default
                if (ctx instanceof MainActivity) ((MainActivity) ctx).openEditForIndex(pos, note);
            }
            return true;
        });
    }

    @Override
    public int getItemCount() { return list.size(); }

    public static class VH extends RecyclerView.ViewHolder {
        TextView title, snippet;
        public VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_note_title);
            snippet = itemView.findViewById(R.id.tv_note_snippet);
        }
    }
}
