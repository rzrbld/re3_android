package com.regta3.android;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class TitleSettingsActivity extends AppCompatActivity {
    private static final int REQUEST_STORAGE = 1;

    private SharedPreferences prefs;
    private Title title;
    private final LauncherUi ui = new LauncherUi(this);
    private View accessNotice;
    private TextView folderStatus;
    private TextView folderDetail;
    private MaterialButton play;
    private Spinner screenSpinner;
    private Spinner rendererSpinner;
    private LinearLayout driverArea;
    private Spinner driverSpinner;
    private TextView driverStatus;
    private MaterialButton importDriver;
    private MaterialButton removeDriver;
    private MaterialButton retryDriver;
    private boolean importingDriver;
    private Spinner resolutionSpinner;
    private Spinner frameLimitSpinner;
    private int[] displayIds;
    private static final String KEY_SCALE = "render_scale_";
    private static final String KEY_FPS = "fps_counter_";
    private static final String KEY_MAXFPS = "max_fps_";
    private static final String KEY_RENDERER = "renderer_";
    private static final int[] SCALES = {100, 85, 75, 66, 50};
    private final ActivityResultLauncher<Intent> pickFolder =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != RESULT_OK || result.getData() == null) {
                    return;
                }
                String path = result.getData().getStringExtra(FolderPickerActivity.EXTRA_PATH);
                // This settings screen owns the title, even after activity recreation.
                if (path == null || path.isEmpty() || title == null) {
                    return;
                }
                GameFolders.setGamePath(this, title, path);
                GameFolders.Validation v = GameFolders.validate(new File(path), title);
                if (!v.valid) {
                    Toast.makeText(this, v.message, Toast.LENGTH_LONG).show();
                }
                refreshAll();
            });

    private final ActivityResultLauncher<String[]> pickDriverZip = registerForActivityResult(
            new ActivityResultContracts.OpenDocument() {
                @Override
                public Intent createIntent(Context context, String[] types) {
                    return super.createIntent(context, types).putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                }
            }, uri -> importDriver(uri, false));
    private final ActivityResultLauncher<Uri> pickDriverFolder = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree() {
                @Override
                public Intent createIntent(Context context, Uri initialUri) {
                    return super.createIntent(context, initialUri).putExtra(Intent.EXTRA_LOCAL_ONLY, true);
                }
            }, uri -> importDriver(uri, true));

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(GameFolders.PREFS, MODE_PRIVATE);
        title = Title.byId(getIntent().getStringExtra(GameActivity.EXTRA_TITLE));
        if (title == null) {
            finish();
            return;
        }
        buildUi();
        LauncherUi.hideSystemBars(getWindow());

        // Debug hook so scripts/emulator-launch.sh can point a title at a folder.
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            String path = getIntent().getStringExtra("game_path");
            String titleId = getIntent().getStringExtra(GameActivity.EXTRA_TITLE);
            Title t = Title.byId(titleId);
            if (path != null && t != null) {
                GameFolders.setGamePath(this, t, path);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        LauncherUi.hideSystemBars(getWindow());
        refreshAll();
        populateDrivers();
        showLaunchErrors();
    }

    private Spinner settingRow(LinearLayout section, int label, boolean labelsAbove) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(labelsAbove ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView labelView = ui.text(getText(label), 14, LauncherUi.MUTED, false);
        Spinner spinner = ui.dropdown();
        labelView.setLabelFor(spinner.getId());
        if (labelsAbove) {
            row.addView(labelView, LauncherUi.matchWrap());
            ui.addRow(row, spinner, 4);
        } else {
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 2);
            labelParams.setMarginEnd(ui.dp(12));
            row.addView(labelView, labelParams);
            row.addView(spinner, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 3));
        }
        ui.addRow(section, row, 8);
        return spinner;
    }

    private void buildUi() {
        int accent = LauncherUi.accent(title);
        Configuration config = getResources().getConfiguration();
        boolean wide = config.screenWidthDp >= 760;
        boolean labelsAbove = config.screenWidthDp < 420 || config.fontScale >= 1.3f;
        LinearLayout column = ui.column();
        column.addView(ui.header(getString(R.string.settings_title, title.portName),
                R.string.back_to_launcher, accent, this::finish), LauncherUi.matchWrap());

        accessNotice = ui.accessNotice(() -> StorageAccess.requestFullAccess(this, REQUEST_STORAGE));
        ui.addRow(column, accessNotice, 12);

        LinearLayout gameSection = ui.section(R.string.game_setup);
        folderStatus = ui.text("", 14, LauncherUi.MUTED, true);
        ui.addRow(gameSection, folderStatus, 8);
        folderDetail = ui.text("", 14, LauncherUi.MUTED, false);
        ui.addRow(gameSection, folderDetail, 4);

        MaterialButton select = ui.button(R.string.select_folder, false, accent);
        select.setOnClickListener(v -> {
            Intent intent = new Intent(this, FolderPickerActivity.class);
            String current = GameFolders.gamePath(this, title);
            if (current != null) {
                intent.putExtra(FolderPickerActivity.EXTRA_PATH, current);
            }
            pickFolder.launch(intent);
        });
        ui.addRow(gameSection, select, 12);

        MaterialButton controllers = ui.button(R.string.controllers, false, accent);
        controllers.setOnClickListener(v -> startActivity(new Intent(this, ControllerActivity.class)
                .putExtra(ControllerActivity.EXTRA_TITLE, title.id)));
        ui.addRow(gameSection, controllers, 8);

        LinearLayout displaySection = ui.section(R.string.display_performance);
        screenSpinner = settingRow(displaySection, R.string.screen_label, labelsAbove);
        rendererSpinner = settingRow(displaySection, R.string.renderer_label, labelsAbove);
        driverArea = ui.column();
        driverSpinner = settingRow(driverArea, R.string.vulkan_driver_label, labelsAbove);
        driverStatus = ui.text("", 13, LauncherUi.MUTED, false);
        ui.addRow(driverArea, driverStatus, 4);
        importDriver = ui.button(R.string.vulkan_driver_import, false, accent);
        importDriver.setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.vulkan_driver_import)
                .setItems(new CharSequence[]{getText(R.string.vulkan_driver_zip),
                        getText(R.string.vulkan_driver_folder)}, (dialog, choice) -> {
                    if (choice == 0) {
                        pickDriverZip.launch(new String[]{"*/*"});
                    } else {
                        pickDriverFolder.launch(null);
                    }
                }).show());
        ui.addRow(driverArea, importDriver, 8);
        removeDriver = ui.button(R.string.vulkan_driver_remove, false, accent);
        retryDriver = ui.button(R.string.vulkan_driver_retry, false, accent);
        ui.addRow(driverArea, retryDriver, 8);
        ui.addRow(driverArea, removeDriver, 8);
        driverArea.setVisibility(View.GONE);
        ui.addRow(displaySection, driverArea, 0);
        ColorStateList checkTint = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, LauncherUi.MUTED});
        if (title == Title.SA) {
            ui.addRow(displaySection, ui.text(getText(R.string.sa_settings), 14, LauncherUi.MUTED, false), 8);
        } else {
            resolutionSpinner = settingRow(displaySection, R.string.resolution_label, labelsAbove);
            frameLimitSpinner = settingRow(displaySection, R.string.frame_limit_label, labelsAbove);
            MaterialCheckBox fpsBox = new MaterialCheckBox(this);
            fpsBox.setText(R.string.fps_counter);
            fpsBox.setTextColor(LauncherUi.TEXT);
            fpsBox.setMinimumHeight(ui.dp(48));
            fpsBox.setButtonTintList(checkTint);
            fpsBox.setChecked(prefs.getBoolean(KEY_FPS + title.id, false));
            fpsBox.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean(KEY_FPS + title.id, checked).apply());
            ui.addRow(displaySection, fpsBox, 4);
        }

        MaterialCheckBox mapBox = new MaterialCheckBox(this);
        mapBox.setText(R.string.secondary_map);
        mapBox.setTextColor(LauncherUi.TEXT);
        mapBox.setMinimumHeight(ui.dp(48));
        mapBox.setButtonTintList(checkTint);
        mapBox.setChecked(prefs.getBoolean(SecondaryMapPresentation.PREFERENCE + title.id, false));
        mapBox.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(SecondaryMapPresentation.PREFERENCE + title.id, checked).apply();
            populateScreens();
            populateResolutions();
        });
        ui.addRow(displaySection, mapBox, 4);
        TextView credit = ui.text(getString(R.string.secondary_map_credit), 13, LauncherUi.MUTED, false);
        credit.setMinHeight(ui.dp(48));
        credit.setGravity(Gravity.CENTER_VERTICAL);
        credit.setOnClickListener(v -> {
            Intent source = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/gennariarmando/menu-map"));
            try {
                startActivity(source);
            } catch (android.content.ActivityNotFoundException e) {
                Toast.makeText(this, R.string.secondary_map_credit, Toast.LENGTH_SHORT).show();
            }
        });
        ui.addRow(displaySection, credit, 0);

        play = ui.playButton(accent);
        play.setOnClickListener(v -> launch(title));

        if (wide) {
            LinearLayout panels = new LinearLayout(this);
            LinearLayout setup = ui.column();
            setup.addView(gameSection, LauncherUi.matchWrap());
            ui.addRow(setup, play, 12);
            panels.addView(setup, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
            LinearLayout.LayoutParams displayParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 6);
            displayParams.setMarginStart(ui.dp(16));
            panels.addView(displaySection, displayParams);
            ui.addRow(column, panels, 16);
        } else {
            ui.addRow(column, gameSection, 16);
            ui.addRow(column, displaySection, 12);
            ui.addRow(column, play, 12);
        }

        setContentView(ui.page(column, wide ? 940 : 640, false));
        populateScreens();
        populateRenderers(title);
        populateResolutions();
        if (frameLimitSpinner != null) populateFrameLimits(title);
    }

    private void populateFrameLimits(Title t) {
        Spinner spinner = frameLimitSpinner;
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.frame_limit_fps, 30));
        labels.add(getString(R.string.frame_limit_fps, 60));
        labels.add(getString(R.string.frame_limit_unlimited));
        ArrayAdapter<String> adapter = ui.dropdownOptions(labels);
        spinner.setAdapter(adapter);
        int saved = prefs.getInt(KEY_MAXFPS + t.id, 30);
        spinner.setSelection(saved >= 60 ? 1 : saved <= 0 ? 2 : 0);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                prefs.edit().putInt(KEY_MAXFPS + t.id, position == 0 ? 30 : position == 1 ? 60 : 0).apply();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
    }

    private Display screenDisplay() {
        int id = mapUsesPrimaryScreen() ? Display.DEFAULT_DISPLAY : prefs.getInt(title.displayPreference(), 0);
        DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        for (Display d : dm.getDisplays()) {
            if (d.getDisplayId() == id) {
                return d;
            }
        }
        return dm.getDisplays()[0];
    }

    private void populateRenderers(Title t) {
        Spinner spinner = rendererSpinner;
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.renderer_gles));
        boolean vulkanAvailable = Renderer.VULKAN.isAvailable(this, t);
        if (vulkanAvailable) {
            labels.add(getString(R.string.renderer_vulkan));
        }
        ArrayAdapter<String> adapter = ui.dropdownOptions(labels);
        spinner.setAdapter(adapter);
        Renderer saved = selectedRenderer(t);
        spinner.setSelection(saved == Renderer.VULKAN ? 1 : 0);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                Renderer renderer = position == 1 ? Renderer.VULKAN : Renderer.GLES;
                prefs.edit().putString(KEY_RENDERER + t.id, renderer.id).apply();
                populateDrivers();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
    }

    private void populateDrivers() {
        boolean vulkan = selectedRenderer(title) == Renderer.VULKAN;
        boolean canImport = vulkan && DriverPackages.supported(this);
        driverArea.setVisibility(vulkan ? View.VISIBLE : View.GONE);
        if (!vulkan) {
            return;
        }
        List<DriverPackages.Driver> drivers = canImport ? DriverPackages.list(this) : new ArrayList<>();
        List<String> options = new ArrayList<>();
        options.add(getString(R.string.vulkan_driver_system));
        String selected = DriverPackages.selectedId(prefs, title);
        int selection = 0;
        for (DriverPackages.Driver driver : drivers) {
            options.add(driver.name);
            if (driver.id.equals(selected)) {
                selection = options.size() - 1;
            }
        }
        driverSpinner.setOnItemSelectedListener(null);
        driverSpinner.setAdapter(ui.dropdownOptions(options));
        driverSpinner.setSelection(selection);
        driverSpinner.setEnabled(canImport && !importingDriver && !drivers.isEmpty());
        importDriver.setEnabled(!importingDriver);
        importDriver.setVisibility(canImport ? View.VISIBLE : View.GONE);
        updateDriverStatus(selection == 0 ? null : drivers.get(selection - 1));
        driverSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                DriverPackages.Driver driver = position == 0 ? null : drivers.get(position - 1);
                DriverPackages.select(prefs, title, driver == null ? "" : driver.id);
                updateDriverStatus(driver);
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
    }

    private void updateDriverStatus(DriverPackages.Driver selected) {
        DriverPackages.Status status = DriverPackages.status(this, title);
        boolean failed = selected != null && status.failedFor(selected.id);
        int textVisibility = View.VISIBLE;
        if (importingDriver) {
            driverStatus.setText(R.string.vulkan_driver_importing);
        } else if (failed) {
            driverStatus.setText(R.string.vulkan_driver_fallback);
        } else if (!status.device.isEmpty()) {
            DriverPackages.Driver last = DriverPackages.find(this, status.id);
            String name = "custom".equals(status.state) && last != null
                    ? last.name : getString(R.string.vulkan_driver_system);
            driverStatus.setText(getString(R.string.vulkan_driver_last, name, status.device));
        } else {
            textVisibility = View.GONE;
        }
        driverStatus.setVisibility(textVisibility);
        retryDriver.setVisibility(failed && !importingDriver ? View.VISIBLE : View.GONE);
        retryDriver.setOnClickListener(v -> {
            DriverPackages.retry(this, title);
            updateDriverStatus(selected);
        });
        removeDriver.setVisibility(selected != null && !importingDriver ? View.VISIBLE : View.GONE);
        removeDriver.setOnClickListener(v -> {
            if (selected == null) {
                return;
            }
            try {
                DriverPackages.remove(selected);
                DriverPackages.select(prefs, title, "");
                populateDrivers();
            } catch (IOException e) {
                Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void importDriver(Uri uri, boolean folder) {
        if (uri == null || importingDriver || !DriverPackages.supported(this)) {
            return;
        }
        importingDriver = true;
        populateDrivers();
        Context context = getApplicationContext();
        Title importingFor = title;
        new Thread(() -> {
            try {
                DriverPackages.Driver imported = DriverPackages.importFrom(context, uri, folder);
                DriverPackages.select(context.getSharedPreferences(GameFolders.PREFS, MODE_PRIVATE),
                        importingFor, imported.id);
                runOnUiThread(this::finishDriverImport);
            } catch (IOException | RuntimeException e) {
                Log.w("VulkanDriver", "Driver import failed", e);
                runOnUiThread(() -> {
                    finishDriverImport();
                    Toast.makeText(context, getString(R.string.vulkan_driver_import_error,
                            e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        }, "VulkanDriverImport").start();
    }

    private void finishDriverImport() {
        importingDriver = false;
        if (!isDestroyed()) {
            populateDrivers();
        }
    }

    private Renderer selectedRenderer(Title t) {
        Renderer renderer = Renderer.byId(prefs.getString(KEY_RENDERER + t.id, Renderer.GLES.id));
        if (!renderer.isAvailable(this, t)) {
            renderer = Renderer.GLES;
            prefs.edit().putString(KEY_RENDERER + t.id, renderer.id).apply();
        }
        return renderer;
    }

    /** Lists the panel's size at each scale; the aspect ratio never changes. */
    private void populateResolutions() {
        if (resolutionSpinner == null) return;
        Spinner spinner = resolutionSpinner;
        Display.Mode mode = screenDisplay().getMode();
        int pw = mode.getPhysicalWidth(), ph = mode.getPhysicalHeight();
        if (pw < ph) {
            int tmp = pw; pw = ph; ph = tmp;   // the game runs in landscape
        }
        List<String> labels = new ArrayList<>();
        int saved = prefs.getInt(KEY_SCALE + title.id, 100), selected = 0;
        for (int i = 0; i < SCALES.length; i++) {
            int w = Math.round(pw * SCALES[i] / 100f), h = Math.round(ph * SCALES[i] / 100f);
            labels.add(SCALES[i] == 100
                    ? getString(R.string.resolution_native, w, h)
                    : getString(R.string.resolution_scaled, SCALES[i], w, h));
            if (SCALES[i] == saved) {
                selected = i;
            }
        }
        ArrayAdapter<String> adapter = ui.dropdownOptions(labels);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                prefs.edit().putInt(KEY_SCALE + title.id, SCALES[position]).apply();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
    }

    private boolean mapUsesPrimaryScreen() {
        return prefs.getBoolean(SecondaryMapPresentation.PREFERENCE + title.id, false)
                && SecondaryMapPresentation.findDisplay(this, Display.DEFAULT_DISPLAY) != null;
    }

    private void populateScreens() {
        DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        Display[] displays = dm.getDisplays();
        displayIds = new int[displays.length];
        List<String> labels = new ArrayList<>();
        int selected = 0;
        boolean mapUsesPrimary = mapUsesPrimaryScreen();
        int saved = mapUsesPrimary ? Display.DEFAULT_DISPLAY : prefs.getInt(title.displayPreference(), 0);
        for (int i = 0; i < displays.length; i++) {
            displayIds[i] = displays[i].getDisplayId();
            Display.Mode mode = displays[i].getMode();
            labels.add(getString(R.string.screen_entry, displays[i].getName(), mode.getPhysicalWidth(), mode.getPhysicalHeight()));
            if (displayIds[i] == saved) {
                selected = i;
            }
        }
        ArrayAdapter<String> adapter = ui.dropdownOptions(labels);
        screenSpinner.setOnItemSelectedListener(null);
        screenSpinner.setEnabled(!mapUsesPrimary);
        screenSpinner.setAdapter(adapter);
        screenSpinner.setSelection(selected);
        screenSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (!mapUsesPrimaryScreen()) {
                    prefs.edit().putInt(title.displayPreference(), displayIds[position]).apply();
                }
                populateResolutions();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
    }

    private void refreshAll() {
        boolean access = StorageAccess.hasFullAccess(this);
        accessNotice.setVisibility(access ? View.GONE : View.VISIBLE);
        GameFolders.Validation state = GameFolders.validateInstalled(this, title);
        play.setEnabled(access && state.valid);

        if (!access) {
            folderStatus.setText(R.string.status_blocked);
            folderStatus.setTextColor(LauncherUi.MUTED);
            folderDetail.setText(R.string.storage_hint);
        } else if (state.valid) {
            folderStatus.setText(R.string.status_ready);
            folderStatus.setTextColor(LauncherUi.accent(title));
            folderDetail.setText(GameFolders.gamePath(this, title));
        } else if (state.message.isEmpty()) {
            folderStatus.setText(R.string.status_missing);
            folderStatus.setTextColor(LauncherUi.MUTED);
            folderDetail.setText(getString(R.string.select_title_folder, title.name));
        } else {
            folderStatus.setText(state.missing != null ? R.string.status_invalid : R.string.status_gone);
            folderStatus.setTextColor(LauncherUi.ERROR);
            StringBuilder details = new StringBuilder(state.message);
            if (state.missing != null) {
                for (String file : state.missing) {
                    details.append("\n• ").append(file);
                }
            }
            folderDetail.setText(details);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshAll();
    }

    private void launch(Title t) {
        GameFolders.Validation v = GameFolders.validateInstalled(this, t);
        if (!StorageAccess.hasFullAccess(this)) {
            Toast.makeText(this, R.string.access_required, Toast.LENGTH_LONG).show();
            StorageAccess.requestFullAccess(this, REQUEST_STORAGE);
            return;
        }
        if (!v.valid) {
            Toast.makeText(this, R.string.launch_missing, Toast.LENGTH_SHORT).show();
            refreshAll();
            return;
        }
        if (t == Title.SA && !GameFolders.prepareSaSaves(new File(GameFolders.gamePath(this, t)))) {
            Toast.makeText(this, R.string.sa_save_folder_error, Toast.LENGTH_LONG).show();
            return;
        }
        writeControllerProfile(t);

        Intent intent = new Intent(this, t.activity);
        intent.putExtra(GameActivity.EXTRA_TITLE, t.id);
        intent.putExtra(GameActivity.EXTRA_RENDERER, selectedRenderer(t).id);
        intent.putExtra(GameActivity.EXTRA_VULKAN_DRIVER, DriverPackages.selectedId(prefs, t));
        intent.putExtra(GameActivity.EXTRA_RENDER_SCALE, prefs.getInt(KEY_SCALE + t.id, 100));
        intent.putExtra(GameActivity.EXTRA_FPS_COUNTER, prefs.getBoolean(KEY_FPS + t.id, false));
        intent.putExtra(GameActivity.EXTRA_MAX_FPS, prefs.getInt(KEY_MAXFPS + t.id, 30));
        boolean secondaryMap = prefs.getBoolean(SecondaryMapPresentation.PREFERENCE + t.id, false);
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
                ActivityOptions opts = ActivityOptions.makeBasic();
                opts.setLaunchDisplayId(displayId);
                startActivity(intent, opts.toBundle());
            } else {
                startActivity(intent);
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.launch_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    /** Hands the controller profile for this session to the engine; the file is read at start-up. */
    private void writeControllerProfile(Title t) {
        File config = GameFolders.configDir(this, t);
        File map = new File(config, "controller_map.txt");
        android.view.InputDevice device = ControllerProfile.pickForLaunch(prefs, t.id);
        try {
            if (device == null) {
                map.delete();
                return;
            }
            ControllerProfile profile = ControllerProfile.load(prefs, t.id, device);
            try (OutputStream out = new FileOutputStream(map)) {
                out.write(profile.toFile(device).getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            Log.w("Launcher", "could not write controller profile", e);
        }
    }

    /** Engines that cannot start write titles/<id>/last_error.txt before exiting. */
    private void showLaunchErrors() {
        for (Title t : Title.ALL) {
            File report = new File(GameFolders.configDir(this, t), "last_error.txt");
            if (!report.isFile()) {
                continue;
            }
            String message;
            try (FileInputStream in = new FileInputStream(report);
                 java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bytes.write(buf, 0, n);
                }
                message = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
            } catch (IOException e) {
                message = getString(R.string.launch_error_unknown);
            }
            report.delete();
            MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                    .setTitle(t.portName)
                    .setMessage(getString(R.string.launch_error, message))
                    .setPositiveButton(android.R.string.ok, null);
            if (Renderer.VULKAN == selectedRenderer(t)) {
                dialog.setNegativeButton(R.string.renderer_use_gles, (d, which) ->
                        prefs.edit().putString(KEY_RENDERER + t.id, Renderer.GLES.id).apply());
            }
            dialog.show();
        }
    }
}
