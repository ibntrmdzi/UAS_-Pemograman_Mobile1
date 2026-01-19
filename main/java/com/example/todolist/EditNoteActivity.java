package com.example.todolist;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class EditNoteActivity extends AppCompatActivity {

    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_CONTENT = "extra_content";
    public static final String EXTRA_INDEX = "extra_index";
    public static final String EXTRA_DELETE = "extra_delete"; // flag for delete

    private EditText etTitle;
    private EditText etContent;
    private ImageButton btnBack;
    private TextView btnCancel;
    private TextView btnSave;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit_note);

        etTitle = findViewById(R.id.et_title_full);
        etContent = findViewById(R.id.et_content_full);
        btnBack = findViewById(R.id.btn_back);
        btnCancel = findViewById(R.id.btn_cancel_full);
        btnSave = findViewById(R.id.btn_save_full);

        // populate if editing
        Intent in = getIntent();
        if (in != null) {
            String t = in.getStringExtra(EXTRA_TITLE);
            String c = in.getStringExtra(EXTRA_CONTENT);
            if (t != null) etTitle.setText(t);
            if (c != null) etContent.setText(c);
        }

        View.OnClickListener finishCancel = v -> {
            setResult(RESULT_CANCELED);
            finish();
        };

        btnBack.setOnClickListener(finishCancel);
        btnCancel.setOnClickListener(finishCancel);

        btnSave.setOnClickListener(v -> {
            String title = etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
            String content = etContent.getText() != null ? etContent.getText().toString().trim() : "";
            int idx = getIntent().getIntExtra(EXTRA_INDEX, -1);

            // if title empty and editing existing note -> ask to delete
            if (TextUtils.isEmpty(title)) {
                if (idx >= 0) {
                    new AlertDialog.Builder(EditNoteActivity.this)
                            .setTitle("Hapus Catatan")
                            .setMessage("Judul dikosongkan. Hapus catatan ini?")
                            .setPositiveButton("Hapus", (dialog, which) -> {
                                Intent out = new Intent();
                                out.putExtra(EXTRA_INDEX, idx);
                                out.putExtra(EXTRA_DELETE, true);
                                setResult(RESULT_OK, out);
                                finish();
                            })
                            .setNegativeButton("Batal", null)
                            .show();
                } else {
                    // creating new and left empty -> just cancel
                    setResult(RESULT_CANCELED);
                    finish();
                }
                return;
            }

            // normal save
            Intent out = new Intent();
            out.putExtra(EXTRA_TITLE, title);
            out.putExtra(EXTRA_CONTENT, content);
            if (idx >= 0) out.putExtra(EXTRA_INDEX, idx);
            setResult(RESULT_OK, out);
            finish();
        });
    }
}
