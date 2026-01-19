package com.example.todolist;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final String PREFS = "notes_prefs";
    private static final String KEY_LIST = "notes_list";

    private ArrayList<NoteModel> noteList;
    private LayoutInflater inflater;
    private LinearLayout llCenterContainer;
    private ImageView btnPlus;
    private EditText etSearch;

    private RecyclerView rvNotes;
    private NotesAdapter adapter;

    private ActivityResultLauncher<Intent> addNoteLauncher;
    private ActivityResultLauncher<Intent> editNoteLauncher;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            setContentView(R.layout.activity_main);
        } catch (Exception e) {
            Log.e(TAG, "setContentView failed: " + e.getMessage(), e);
            Toast.makeText(this, "Layout load failed. Check activity_main.xml", Toast.LENGTH_LONG).show();
            return;
        }

        inflater = LayoutInflater.from(this);

        // find views
        llCenterContainer = findViewById(R.id.ll_center_container);
        btnPlus = findViewById(R.id.btn_plus);
        etSearch = findViewById(R.id.et_search);
        rvNotes = findViewById(R.id.rv_notes);

        // load data
        noteList = loadFromPrefs();
        if (noteList == null) noteList = new ArrayList<>();

        // set up RecyclerView adapter (optional)
        try {
            adapter = new NotesAdapter(this, noteList, new NotesAdapter.OnItemActionListener() {
                @Override
                public void onEdit(int position, NoteModel note) {
                    openEditForIndex(position, note);
                }
                @Override
                public void onDelete(int position, NoteModel note) {
                    // contoh: konfirmasi lalu hapus
                    new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                            .setTitle("Hapus Catatan")
                            .setMessage("Yakin ingin menghapus \"" + note.getTitle() + "\"?")
                            .setPositiveButton("Hapus", (d, w) -> {
                                noteList.remove(position);
                                saveToPrefs();
                                refreshCenterViews();
                                adapter.notifyDataSetChanged();
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                }
            });

        } catch (Exception e) {
            // adapter constructor may differ in your project; ignore if not used
            Log.w(TAG, "NotesAdapter setup skipped or failed: " + e.getMessage());
            adapter = null;
        }

        // ActivityResult launchers
        addNoteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    try {
                        if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                            Intent data = result.getData();
                            // if EditNoteActivity returns EXTRA_DELETE for a new note, ignore
                            boolean wantDelete = data.getBooleanExtra(EditNoteActivity.EXTRA_DELETE, false);
                            int index = data.getIntExtra(EditNoteActivity.EXTRA_INDEX, -1);

                            if (wantDelete) {
                                // shouldn't happen for add flow, ignore
                                return;
                            }

                            String title = data.getStringExtra(EditNoteActivity.EXTRA_TITLE);
                            String content = data.getStringExtra(EditNoteActivity.EXTRA_CONTENT);
                            NoteModel created = new NoteModel(title, content);
                            noteList.add(0, created);
                            saveToPrefs();
                            refreshCenterViews();
                            if (adapter != null) {
                                adapter.notifyItemInserted(0);
                                if (rvNotes != null) rvNotes.scrollToPosition(0);
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "addNoteLauncher handling failed: " + e.getMessage(), e);
                    }
                }
        );

        editNoteLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    try {
                        if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                            Intent data = result.getData();

                            // delete request from EditNoteActivity?
                            boolean wantDelete = data.getBooleanExtra(EditNoteActivity.EXTRA_DELETE, false);
                            int index = data.getIntExtra(EditNoteActivity.EXTRA_INDEX, -1);

                            if (wantDelete && index >= 0 && index < noteList.size()) {
                                noteList.remove(index);
                                saveToPrefs();
                                refreshCenterViews();
                                if (adapter != null) adapter.notifyDataSetChanged();
                                Toast.makeText(this, "Catatan dihapus", Toast.LENGTH_SHORT).show();
                                return;
                            }

                            // normal update or possible creation
                            String title = data.getStringExtra(EditNoteActivity.EXTRA_TITLE);
                            String content = data.getStringExtra(EditNoteActivity.EXTRA_CONTENT);

                            if (index >= 0 && index < noteList.size()) {
                                // update existing
                                NoteModel n = noteList.get(index);
                                n.setTitle(title);
                                n.setContent(content);
                                saveToPrefs();
                                refreshCenterViews();
                                if (adapter != null) adapter.notifyItemChanged(index);
                            } else {
                                // data returned without index -> treat as new
                                NoteModel created = new NoteModel(title, content);
                                noteList.add(0, created);
                                saveToPrefs();
                                refreshCenterViews();
                                if (adapter != null) {
                                    adapter.notifyItemInserted(0);
                                    if (rvNotes != null) rvNotes.scrollToPosition(0);
                                }
                            }
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "editNoteLauncher handling failed: " + e.getMessage(), e);
                    }
                }
        );

        // initial render
        refreshCenterViews();

        // plus button -> open EditNoteActivity for create
        if (btnPlus != null) {
            btnPlus.setOnClickListener(v -> {
                Intent i = new Intent(MainActivity.this, EditNoteActivity.class);
                addNoteLauncher.launch(i);
            });
        }

        // search hookup
        if (etSearch != null) {
            etSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
                @Override public void afterTextChanged(Editable s){}
                @Override
                public void onTextChanged(CharSequence s,int start,int before,int count){
                    filterCenter(s.toString());
                }
            });
        }
    }

    private void openEditForIndex(Object position, Object note) {
    }

    // Open edit and pass index + data
    public void openEditForIndex(int index, NoteModel note) {
        Intent i = new Intent(this, EditNoteActivity.class);
        i.putExtra(EditNoteActivity.EXTRA_INDEX, index);
        i.putExtra(EditNoteActivity.EXTRA_TITLE, note.getTitle());
        i.putExtra(EditNoteActivity.EXTRA_CONTENT, note.getContent());
        editNoteLauncher.launch(i);
    }

    // Create single note view (used by refreshCenterViews)
    private View createNoteView(NoteModel note, int index) {
        View v = inflater.inflate(R.layout.item_note, llCenterContainer, false);
        TextView tvTitle = v.findViewById(R.id.tv_note_title);
        TextView tvSnippet = v.findViewById(R.id.tv_note_snippet);

        tvTitle.setText(note.getTitle());
        String content = note.getContent() == null ? "" : note.getContent().trim();
        String snippet = content.length() > 120 ? content.substring(0, 120) + "…" : content;
        if (snippet.isEmpty()) snippet = "Belum ada isi.";
        tvSnippet.setText(snippet);

        // click -> edit
        v.setOnClickListener(view -> openEditForIndex(noteList.indexOf(note), note));

        // long-press -> confirm delete
        v.setOnLongClickListener(view -> {
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Hapus Catatan")
                    .setMessage("Yakin ingin menghapus catatan \"" + note.getTitle() + "\"?")
                    .setPositiveButton("Hapus", (dialog, which) -> {
                        boolean removed = noteList.remove(note);
                        if (removed) {
                            saveToPrefs();
                            refreshCenterViews();
                            if (adapter != null) adapter.notifyDataSetChanged();
                            Toast.makeText(MainActivity.this, "Catatan dihapus", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(MainActivity.this, "Gagal menghapus", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Batal", null)
                    .show();
            return true;
        });

        return v;
    }

    private void refreshCenterViews() {
        if (llCenterContainer == null) return;
        llCenterContainer.removeAllViews();

        if (noteList.isEmpty()) {
            View v = inflater.inflate(R.layout.item_note, llCenterContainer, false);
            ((TextView)v.findViewById(R.id.tv_note_title)).setText("Belum ada catatan");
            ((TextView)v.findViewById(R.id.tv_note_snippet)).setText("Tekan + untuk menambah catatan baru");
            v.setOnClickListener(null);
            llCenterContainer.addView(v);
            return;
        }

        for (int i = 0; i < noteList.size(); i++) {
            NoteModel n = noteList.get(i);
            View v = createNoteView(n, i);
            llCenterContainer.addView(v);
        }
    }

    private void filterCenter(String keyword) {
        if (llCenterContainer == null) return;
        llCenterContainer.removeAllViews();
        if (keyword == null || keyword.trim().isEmpty()) {
            refreshCenterViews();
            return;
        }
        String kw = keyword.toLowerCase();
        for (int i = 0; i < noteList.size(); i++) {
            NoteModel n = noteList.get(i);
            if (n.getTitle() == null) continue;
            if (!n.getTitle().toLowerCase().contains(kw)) continue;
            View v = createNoteView(n, i);
            llCenterContainer.addView(v);
        }
    }

    // SharedPreferences save/load
    private void saveToPrefs() {
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            JSONArray arr = new JSONArray();
            for (NoteModel n : noteList) {
                JSONObject o = new JSONObject();
                o.put("title", n.getTitle());
                o.put("content", n.getContent());
                o.put("createdAt", n.getCreatedAt());
                arr.put(o);
            }
            ed.putString(KEY_LIST, arr.toString());
            ed.apply();
        } catch (JSONException e) {
            Log.e(TAG, "saveToPrefs JSON error: " + e.getMessage(), e);
        } catch (Exception e) {
            Log.e(TAG, "saveToPrefs failed: " + e.getMessage(), e);
        }
    }

    private ArrayList<NoteModel> loadFromPrefs() {
        ArrayList<NoteModel> list = new ArrayList<>();
        try {
            SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String json = prefs.getString(KEY_LIST, null);
            if (json != null) {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    NoteModel n = new NoteModel();
                    n.setTitle(o.optString("title"));
                    n.setContent(o.optString("content"));
                    n.setCreatedAt(o.optLong("createdAt", System.currentTimeMillis()));
                    list.add(n);
                }
            }
        } catch (JSONException e) {
            Log.e(TAG, "loadFromPrefs JSON error: " + e.getMessage(), e);
        } catch (Exception e) {
            Log.e(TAG, "loadFromPrefs failed: " + e.getMessage(), e);
        }
        return list;
    }
}
