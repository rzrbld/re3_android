package com.regta3.android;

import android.app.ActivityOptions;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class LauncherActivity extends AppCompatActivity {
    private static final int REQUEST_STORAGE = 1;
    private static final String KEY_SCALE = "render_scale_";
    private static final String KEY_FPS = "fps_counter_";
    private static final String KEY_MAXFPS = "max_fps_";
    private static final String KEY_RENDERER = "renderer_";
    private final LauncherUi ui = new LauncherUi(this);
    private SharedPreferences prefs;
    private LinearLayout covers;
    private View accessNotice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(GameFolders.PREFS, MODE_PRIVATE);
        buildUi();
        LauncherUi.hideSystemBars(getWindow());

        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            String path = getIntent().getStringExtra("game_path");
            String titleId = getIntent().getStringExtra(GameActivity.EXTRA_TITLE);
            Title title = Title.byId(titleId);
            if (path != null && title != null) {
                GameFolders.setGamePath(this, title, path);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        LauncherUi.hideSystemBars(getWindow());
        refreshAll();
        showLaunchErrors();
    }

    private void buildUi() {
        LinearLayout column = ui.column();
        accessNotice = ui.accessNotice(() -> StorageAccess.requestFullAccess(this, REQUEST_STORAGE));
        ui.addRow(column, accessNotice, 12);

        Configuration config = getResources().getConfiguration();
        int rowWidth = config.orientation == Configuration.ORIENTATION_LANDSCAPE ? 500 : 600;
        boolean wide = config.screenWidthDp >= rowWidth;
        covers = new LinearLayout(this);
        covers.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        ui.addRow(column, covers, 14);

        for (Title title : Title.ALL) {
            LinearLayout.LayoutParams params = wide
                    ? new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1)
                    : LauncherUi.matchWrap();
            if (title != Title.ALL.get(0)) {
                if (wide) {
                    params.setMarginStart(ui.dp(16));
                } else {
                    params.topMargin = ui.dp(16);
                }
            }
            covers.addView(buildCoverCard(title), params);
        }

        TextView attribution = ui.text(getText(R.string.attribution), 12, LauncherUi.MUTED, false);
        attribution.setGravity(Gravity.CENTER_HORIZONTAL);
        ui.addRow(column, attribution, 14);

        // Leave room for the card controls even on short landscape handheld screens.
        int maxCardWidth = wide ? Math.max(196, Math.min(412, config.screenHeightDp - 192)) : 412;
        setContentView(ui.page(column, wide ? (maxCardWidth + 16) * Title.ALL.size() + 16 : maxCardWidth + 32, true));
    }

    private View buildCoverCard(Title title) {
        Configuration config = getResources().getConfiguration();
        boolean compact = covers.getOrientation() == LinearLayout.HORIZONTAL
                && config.screenWidthDp < 690;
        int accent = LauncherUi.accent(title);
        LinearLayout card = ui.column();
        card.setTag(title.id);
        card.setBackground(ui.rounded(LauncherUi.SURFACE, 20));
        card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));

        ImageView cover = new ImageView(this) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int width = MeasureSpec.getSize(widthSpec);
                setMeasuredDimension(width, width);
            }
        };
        cover.setImageResource(LauncherUi.coverArt(title));
        cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
        cover.setBackground(ui.rounded(LauncherUi.BACKGROUND, 13));
        cover.setClipToOutline(true);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(cover, LauncherUi.matchWrap());

        LinearLayout content = ui.column();
        content.setPadding(ui.dp(6), ui.dp(9), ui.dp(6), ui.dp(6));
        card.addView(content, LauncherUi.matchWrap());

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = ui.text(title.portName, compact ? 17 : 20, LauncherUi.TEXT, true);
        ViewCompat.setAccessibilityHeading(name, true);
        TextView status = ui.text("", 13, LauncherUi.MUTED, true);
        status.setTag("status");
        status.setGravity(Gravity.END);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusParams.setMarginStart(ui.dp(8));
        if (compact || config.fontScale >= 1.3f) {
            content.addView(name, LauncherUi.matchWrap());
            content.addView(status, LauncherUi.matchWrap());
            status.setGravity(Gravity.START);
        } else {
            titleRow.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            titleRow.addView(status, statusParams);
            content.addView(titleRow, LauncherUi.matchWrap());
        }

        TextView detail = ui.text("", 13, LauncherUi.MUTED, false);
        detail.setTag("detail");
        detail.setMaxLines(compact ? 1 : 2);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(detail, LauncherUi.matchWrap());

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton play = ui.playButton(accent);
        if (compact) {
            play.setIcon(null);
            play.setPadding(0, 0, 0, 0);
        }
        play.setTag("play");
        play.setContentDescription(getString(R.string.play_title, title.portName));
        play.setOnClickListener(v -> launch(title));
        actions.addView(play, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        MaterialButton settings = ui.iconButton(R.drawable.ic_launcher_settings,
                getString(R.string.settings_title, title.portName), accent);
        settings.setOnClickListener(v -> startActivity(new Intent(this, TitleSettingsActivity.class)
                .putExtra(GameActivity.EXTRA_TITLE, title.id)));
        LinearLayout.LayoutParams settingsParams = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52));
        settingsParams.setMarginStart(ui.dp(compact ? 4 : 12));
        actions.addView(settings, settingsParams);
        ui.addRow(content, actions, 10);
        return card;
    }

    private void updateCover(Title title, GameFolders.Validation state, boolean access) {
        View card = covers.findViewWithTag(title.id);
        TextView status = card.findViewWithTag("status");
        TextView detail = card.findViewWithTag("detail");
        MaterialButton play = card.findViewWithTag("play");

        if (state.valid && access) {
            status.setText(R.string.status_ready);
            status.setTextColor(LauncherUi.accent(title));
            detail.setText(GameFolders.gamePath(this, title));
        } else if (!access) {
            status.setText(R.string.status_blocked);
            status.setTextColor(LauncherUi.MUTED);
            detail.setText(R.string.storage_hint);
        } else {
            boolean unavailable = state.missing == null && !state.message.isEmpty();
            status.setText(state.missing != null ? R.string.status_invalid
                    : unavailable ? R.string.status_gone : R.string.status_missing);
            status.setTextColor(state.missing != null || unavailable ? LauncherUi.ERROR : LauncherUi.MUTED);
            detail.setText(state.missing != null || unavailable ? R.string.settings_fix_folder
                    : R.string.settings_hint);
        }

        play.setEnabled(state.valid && access);
    }

    private void refreshAll() {
        boolean access = StorageAccess.hasFullAccess(this);
        accessNotice.setVisibility(access ? View.GONE : View.VISIBLE);
        for (Title title : Title.ALL) {
            updateCover(title, GameFolders.validateInstalled(this, title), access);
        }
    }

    private void launch(Title title) {
        GameFolders.Validation state = GameFolders.validateInstalled(this, title);
        if (!StorageAccess.hasFullAccess(this)) {
            Toast.makeText(this, R.string.access_required, Toast.LENGTH_LONG).show();
            StorageAccess.requestFullAccess(this, REQUEST_STORAGE);
            return;
        }
        if (!state.valid) {
            Toast.makeText(this, R.string.launch_missing, Toast.LENGTH_SHORT).show();
            updateCover(title, state, true);
            return;
        }
        if (title == Title.SA && !GameFolders.prepareSaSaves(new File(GameFolders.gamePath(this, title)))) {
            Toast.makeText(this, R.string.sa_save_folder_error, Toast.LENGTH_LONG).show();
            return;
        }
        writeControllerProfile(title);

        Intent intent = new Intent(this, title.activity);
        intent.putExtra(GameActivity.EXTRA_TITLE, title.id);
        Renderer renderer = Renderer.byId(prefs.getString(KEY_RENDERER + title.id, Renderer.GLES.id));
        intent.putExtra(GameActivity.EXTRA_RENDERER, renderer.isAvailable(this, title)
                ? renderer.id : Renderer.GLES.id);
        intent.putExtra(GameActivity.EXTRA_VULKAN_DRIVER, DriverPackages.selectedId(prefs, title));
        intent.putExtra(GameActivity.EXTRA_RENDER_SCALE, prefs.getInt(KEY_SCALE + title.id, 100));
        intent.putExtra(GameActivity.EXTRA_FPS_COUNTER, prefs.getBoolean(KEY_FPS + title.id, false));
        intent.putExtra(GameActivity.EXTRA_MAX_FPS, prefs.getInt(KEY_MAXFPS + title.id, 30));
        boolean secondaryMap = prefs.getBoolean(SecondaryMapPresentation.PREFERENCE + title.id, false);
        intent.putExtra(GameActivity.EXTRA_SECONDARY_MAP, secondaryMap);
        try {
            int displayId = prefs.getInt(title.displayPreference(), 0);
            boolean mapUsesPrimary = secondaryMap
                    && SecondaryMapPresentation.findDisplay(this, Display.DEFAULT_DISPLAY) != null;
            if (mapUsesPrimary || getSystemService(DisplayManager.class).getDisplay(displayId) == null) {
                displayId = Display.DEFAULT_DISPLAY;
            }
            if ((mapUsesPrimary || displayId != Display.DEFAULT_DISPLAY)
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ActivityOptions options = ActivityOptions.makeBasic();
                options.setLaunchDisplayId(displayId);
                startActivity(intent, options.toBundle());
            } else {
                startActivity(intent);
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.launch_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void writeControllerProfile(Title title) {
        File config = GameFolders.configDir(this, title);
        File map = new File(config, "controller_map.txt");
        android.view.InputDevice device = ControllerProfile.pickForLaunch(prefs, title.id);
        try {
            if (device == null) {
                map.delete();
                return;
            }
            ControllerProfile profile = ControllerProfile.load(prefs, title.id, device);
            try (OutputStream out = new FileOutputStream(map)) {
                out.write(profile.toFile(device).getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            Log.w("Launcher", "could not write controller profile", e);
        }
    }

    private void showLaunchErrors() {
        for (Title title : Title.ALL) {
            File report = new File(GameFolders.configDir(this, title), "last_error.txt");
            if (!report.isFile()) {
                continue;
            }
            String message;
            try (FileInputStream in = new FileInputStream(report);
                 java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) > 0) {
                    bytes.write(buffer, 0, count);
                }
                message = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
            } catch (IOException e) {
                message = getString(R.string.launch_error_unknown);
            }
            report.delete();
            MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                    .setTitle(title.portName)
                    .setMessage(getString(R.string.launch_error, message))
                    .setPositiveButton(android.R.string.ok, null);
            if (Renderer.VULKAN == Renderer.byId(prefs.getString(
                    KEY_RENDERER + title.id, Renderer.GLES.id))) {
                dialog.setNegativeButton(R.string.renderer_use_gles, (d, which) ->
                        prefs.edit().putString(KEY_RENDERER + title.id, Renderer.GLES.id).apply());
            }
            dialog.show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshAll();
    }
}
