package com.regta3.android;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Plain directory browser backed by ordinary file APIs, which full storage
 * access makes available on shared and removable storage. Returns the chosen
 * folder as a filesystem path.
 */
public class FolderPickerActivity extends AppCompatActivity {
    public static final String EXTRA_PATH = "com.regta3.android.PATH";

    private File current;
    private TextView pathView;
    private ListView list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String start = getIntent().getStringExtra(EXTRA_PATH);
        current = start != null ? new File(start) : Environment.getExternalStorageDirectory();
        if (!current.isDirectory()) {
            current = Environment.getExternalStorageDirectory();
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        pathView = new TextView(this);
        pathView.setTextSize(14);
        pathView.setPadding(0, 0, 0, pad);
        root.addView(pathView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER);

        MaterialButton up = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        up.setText(R.string.folder_up);
        up.setOnClickListener(v -> {
            File parent = current.getParentFile();
            if (parent != null && parent.canRead()) {
                current = parent;
                refresh();
            }
        });
        buttons.addView(up, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        MaterialButton storage = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        storage.setText(R.string.folder_storage_root);
        storage.setOnClickListener(v -> chooseStorage());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sp.leftMargin = pad / 2;
        buttons.addView(storage, sp);
        root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        list = new ListView(this);
        list.setOnItemClickListener((parent, view, position, id) -> {
            File dir = (File) parent.getItemAtPosition(position);
            if (dir.canRead()) {
                current = dir;
                refresh();
            } else {
                Toast.makeText(this, R.string.folder_unreadable, Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        MaterialButton use = new MaterialButton(this);
        use.setText(R.string.folder_use);
        use.setOnClickListener(v -> {
            Intent result = new Intent();
            result.putExtra(EXTRA_PATH, current.getAbsolutePath());
            setResult(RESULT_OK, result);
            finish();
        });
        LinearLayout.LayoutParams up2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        up2.topMargin = pad;
        root.addView(use, up2);

        setContentView(root);
        refresh();
    }

    private void chooseStorage() {
        List<File> roots = new ArrayList<>();
        roots.add(Environment.getExternalStorageDirectory());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            StorageManager manager = getSystemService(StorageManager.class);
            if (manager != null) {
                for (StorageVolume volume : manager.getStorageVolumes()) {
                    File dir = volume.getDirectory();
                    if (dir != null && !roots.contains(dir) && dir.isDirectory() && dir.canRead()) {
                        roots.add(dir);
                    }
                }
            }
        }
        if (roots.size() == 1) {
            current = roots.get(0);
            refresh();
            return;
        }
        String[] labels = new String[roots.size()];
        for (int i = 0; i < roots.size(); i++) {
            labels[i] = roots.get(i).getAbsolutePath();
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.folder_storage_root)
                .setItems(labels, (dialog, index) -> {
                    current = roots.get(index);
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void refresh() {
        pathView.setText(current.getAbsolutePath());
        File[] entries = current.listFiles();
        List<File> dirs = new ArrayList<>();
        if (entries != null) {
            Arrays.sort(entries);
            for (File f : entries) {
                if (f.isDirectory() && !f.getName().startsWith(".")) {
                    dirs.add(f);
                }
            }
        }
        list.setAdapter(new ArrayAdapter<File>(this, android.R.layout.simple_list_item_1, dirs) {
            @Override
            public android.view.View getView(int position, android.view.View convertView, ViewGroup parent) {
                android.view.View row = super.getView(position, convertView, parent);
                File f = getItem(position);
                ((TextView) row).setText(f.canRead() ? f.getName() : f.getName() + "  (no access)");
                return row;
            }
        });
    }
}
