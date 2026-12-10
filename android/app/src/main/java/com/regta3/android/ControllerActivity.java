package com.regta3.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Controller setup for one title: pick a controller, mark the preferred one,
 * tune left/right stick dead zones with a live preview, and rebind buttons,
 * sticks and triggers. Changes are saved immediately.
 */
public class ControllerActivity extends AppCompatActivity {
    public static final String EXTRA_TITLE = "com.regta3.android.TITLE";

    private static final int NO_CAPTURE = -1;
    private static final int CAPTURE_BUTTON_BASE = 1000;
    private static final int CAPTURE_AXIS_BASE = 2000;

    private final LauncherUi ui = new LauncherUi(this);
    private Title title;
    private SharedPreferences prefs;
    private Spinner deviceSpinner;
    private LinearLayout tuningPanel;
    private LinearLayout devicePanel;
    private TextView noDevices;
    private TextView profileDetails;
    private MaterialCheckBox preferred;
    private List<InputDevice> devices = Collections.emptyList();
    private StickPreview leftPreview;
    private StickPreview rightPreview;
    private LinearLayout buttonRows;
    private LinearLayout axisRows;
    private InputDevice device;
    private ControllerProfile profile;
    private List<Integer> axes;
    private int capturing = NO_CAPTURE;

    private final InputManager.InputDeviceListener deviceListener = new InputManager.InputDeviceListener() {
        @Override
        public void onInputDeviceAdded(int deviceId) {
            runOnUiThread(ControllerActivity.this::populateDevices);
        }

        @Override
        public void onInputDeviceRemoved(int deviceId) {
            runOnUiThread(() -> {
                if (device != null && device.getId() == deviceId) {
                    capturing = NO_CAPTURE;
                    Toast.makeText(ControllerActivity.this, R.string.controller_disconnected, Toast.LENGTH_SHORT).show();
                }
                populateDevices();
            });
        }

        @Override
        public void onInputDeviceChanged(int deviceId) {
            runOnUiThread(ControllerActivity.this::populateDevices);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        title = Title.byId(getIntent().getStringExtra(EXTRA_TITLE));
        if (title == null) {
            finish();
            return;
        }
        prefs = getSharedPreferences(GameFolders.PREFS, MODE_PRIVATE);
        buildUi();
        ((InputManager) getSystemService(Context.INPUT_SERVICE)).registerInputDeviceListener(deviceListener, null);
    }

    @Override
    protected void onDestroy() {
        ((InputManager) getSystemService(Context.INPUT_SERVICE)).unregisterInputDeviceListener(deviceListener);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (title != null) {
            LauncherUi.hideSystemBars(getWindow());
        }
    }

    private void buildUi() {
        int accent = LauncherUi.accent(title);
        boolean wide = getResources().getConfiguration().screenWidthDp >= 760;
        LinearLayout content = ui.column();
        content.addView(ui.header(getString(R.string.controller_title, title.portName),
                R.string.controller_back, accent, this::onBackPressed), LauncherUi.matchWrap());

        LinearLayout controller = ui.section(R.string.controller_device);
        noDevices = ui.text(getText(R.string.controller_none), 14, LauncherUi.MUTED, false);
        ui.addRow(controller, noDevices, 8);

        LinearLayout choice = new LinearLayout(this);
        choice.setGravity(Gravity.CENTER_VERTICAL);
        deviceSpinner = ui.dropdown();
        deviceSpinner.setContentDescription(getText(R.string.controller_device));
        LinearLayout.LayoutParams selectorParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        selectorParams.setMarginEnd(ui.dp(8));
        choice.addView(deviceSpinner, selectorParams);
        deviceSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position >= 0 && position < devices.size() && device != devices.get(position)) {
                    selectDevice(devices.get(position));
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                if (devices.isEmpty()) {
                    selectDevice(null);
                }
            }
        });

        MaterialButton refresh = ui.button(R.string.controller_refresh, false, accent);
        refresh.setOnClickListener(v -> populateDevices());
        LinearLayout.LayoutParams refreshParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        choice.addView(refresh, refreshParams);
        ui.addRow(controller, choice, 10);

        preferred = new MaterialCheckBox(this);
        preferred.setText(getString(R.string.controller_preferred, title.portName));
        preferred.setTextColor(LauncherUi.TEXT);
        preferred.setMinimumHeight(ui.dp(48));
        preferred.setButtonTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}}, new int[]{accent, LauncherUi.MUTED}));
        ui.addRow(controller, preferred, 4);
        profileDetails = ui.text("", 13, LauncherUi.MUTED, false);
        controller.addView(profileDetails, LauncherUi.matchWrap());

        tuningPanel = ui.column();
        if (wide) {
            LinearLayout panels = new LinearLayout(this);
            panels.addView(controller, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 4));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 6);
            params.setMarginStart(ui.dp(16));
            panels.addView(tuningPanel, params);
            ui.addRow(content, panels, 16);
        } else {
            ui.addRow(content, controller, 16);
            ui.addRow(content, tuningPanel, 12);
        }
        devicePanel = ui.column();
        content.addView(devicePanel, LauncherUi.matchWrap());
        setContentView(ui.page(content, wide ? 940 : 640, false));
        populateDevices();
    }

    private void populateDevices() {
        int previousId = device != null ? device.getId() : -1;
        devices = ControllerProfile.connected();
        List<String> names = new ArrayList<>();
        int selected = 0;
        for (int i = 0; i < devices.size(); i++) {
            InputDevice item = devices.get(i);
            names.add(item.getName());
            if (item.getId() == previousId) {
                selected = i;
            }
        }
        noDevices.setVisibility(devices.isEmpty() ? View.VISIBLE : View.GONE);
        deviceSpinner.setVisibility(devices.isEmpty() ? View.GONE : View.VISIBLE);
        deviceSpinner.setAdapter(ui.dropdownOptions(names));
        if (devices.isEmpty()) {
            selectDevice(null);
        } else {
            deviceSpinner.setSelection(selected);
            selectDevice(devices.get(selected));
        }
    }

    private void selectDevice(InputDevice selected) {
        device = selected;
        capturing = NO_CAPTURE;
        tuningPanel.removeAllViews();
        devicePanel.removeAllViews();
        int visibility = device != null ? View.VISIBLE : View.GONE;
        tuningPanel.setVisibility(visibility);
        devicePanel.setVisibility(visibility);
        preferred.setVisibility(visibility);
        profileDetails.setVisibility(visibility);
        preferred.setOnCheckedChangeListener(null);
        if (device == null) {
            profile = null;
            leftPreview = null;
            rightPreview = null;
            return;
        }

        profile = ControllerProfile.load(prefs, title.id, device);
        axes = ControllerProfile.sdlAxes(device);
        preferred.setChecked(profile.preferred);
        preferred.setOnCheckedChangeListener((button, checked) -> {
            profile.preferred = checked;
            profile.save(prefs, title.id, device);
        });
        profileDetails.setText(getString(R.string.controller_profile_key, String.format(Locale.ROOT,
                "%04x:%04x", device.getVendorId(), device.getProductId())));

        Configuration config = getResources().getConfiguration();
        LinearLayout sticks = ui.section(R.string.controller_deadzones);
        LinearLayout previews = new LinearLayout(this);
        boolean stackSticks = config.screenWidthDp < 340 || config.fontScale >= 1.4f;
        previews.setOrientation(stackSticks ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int accent = LauncherUi.accent(title);
        leftPreview = new StickPreview(this, accent);
        rightPreview = new StickPreview(this, accent);
        LinearLayout left = deadzoneColumn(true, leftPreview, accent);
        LinearLayout right = deadzoneColumn(false, rightPreview, accent);
        if (stackSticks) {
            previews.addView(left, LauncherUi.matchWrap());
            ui.addRow(previews, right, 8);
        } else {
            previews.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            params.setMarginStart(ui.dp(12));
            previews.addView(right, params);
        }
        sticks.addView(ui.text(getText(R.string.controller_preview), 13, LauncherUi.MUTED, false),
                LauncherUi.matchWrap());
        ui.addRow(sticks, previews, 10);
        tuningPanel.addView(sticks, LauncherUi.matchWrap());

        LinearLayout buttons = ui.section(R.string.controller_buttons);
        buttonRows = ui.column();
        ui.addRow(buttons, buttonRows, 8);
        LinearLayout sticksAndTriggers = ui.section(R.string.controller_axes);
        sticksAndTriggers.addView(ui.text(getText(R.string.controller_axis_hint), 13,
                LauncherUi.MUTED, false), LauncherUi.matchWrap());
        axisRows = ui.column();
        ui.addRow(sticksAndTriggers, axisRows, 8);
        if (config.screenWidthDp >= 760) {
            LinearLayout bindings = new LinearLayout(this);
            bindings.addView(buttons, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            params.setMarginStart(ui.dp(16));
            bindings.addView(sticksAndTriggers, params);
            ui.addRow(devicePanel, bindings, 12);
        } else {
            ui.addRow(devicePanel, buttons, 12);
            ui.addRow(devicePanel, sticksAndTriggers, 12);
        }

        MaterialButton reset = ui.button(R.string.controller_reset, false, accent);
        reset.setOnClickListener(v -> {
            ControllerProfile fresh = ControllerProfile.defaults(device);
            fresh.preferred = profile.preferred;
            fresh.save(prefs, title.id, device);
            selectDevice(device);
        });
        ui.addRow(devicePanel, reset, 12);
        rebuildRows();
    }

    private LinearLayout deadzoneColumn(boolean left, StickPreview preview, int accent) {
        LinearLayout card = ui.column();
        card.setBackground(ui.rounded(LauncherUi.CONTROL, 12));
        card.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(4));
        int name = left ? R.string.controller_left_stick : R.string.controller_right_stick;
        int progress = Math.round((left ? profile.deadzoneLeft : profile.deadzoneRight) * 100);
        TextView label = ui.text(getString(R.string.controller_deadzone_value, getText(name), progress),
                14, LauncherUi.TEXT, true);
        label.setGravity(Gravity.CENTER);
        card.addView(label, LauncherUi.matchWrap());

        preview.setDeadZone(left ? profile.deadzoneLeft : profile.deadzoneRight);
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(96)));

        SeekBar seek = new SeekBar(this);
        seek.setContentDescription(getText(name));
        seek.setMax(50);
        seek.setProgress(progress);
        seek.setThumbTintList(ColorStateList.valueOf(accent));
        seek.setProgressTintList(ColorStateList.valueOf(accent));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                float deadZone = progress / 100f;
                if (left) {
                    profile.deadzoneLeft = deadZone;
                } else {
                    profile.deadzoneRight = deadZone;
                }
                label.setText(getString(R.string.controller_deadzone_value, getText(name), progress));
                preview.setDeadZone(deadZone);
                if (fromUser) {
                    profile.save(prefs, title.id, device);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        card.addView(seek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(48)));
        return card;
    }

    private void rebuildRows() {
        View focused = getCurrentFocus();
        Object focusedBinding = focused == null ? null : focused.getTag();
        buttonRows.removeAllViews();
        axisRows.removeAllViews();
        for (int i = 0; i < ControllerProfile.BUTTON_ACTIONS.length; i++) {
            buttonRows.addView(bindingRow(getString(actionLabel(ControllerProfile.BUTTON_ACTIONS[i])),
                    profile.describeButton(i), CAPTURE_BUTTON_BASE + i, -1), LauncherUi.matchWrap());
        }
        for (int i = 0; i < ControllerProfile.AXIS_ACTIONS.length; i++) {
            axisRows.addView(bindingRow(getString(actionLabel(ControllerProfile.AXIS_ACTIONS[i])),
                    profile.describeAxis(i, axes), CAPTURE_AXIS_BASE + i, i), LauncherUi.matchWrap());
        }
        if (focusedBinding != null) {
            View replacement = devicePanel.findViewWithTag(focusedBinding);
            if (replacement != null) {
                replacement.requestFocus();
            }
        }
    }

    private static int actionLabel(String action) {
        switch (action) {
            case "a": return R.string.button_action_a;
            case "b": return R.string.button_action_b;
            case "x": return R.string.button_action_x;
            case "y": return R.string.button_action_y;
            case "back": return R.string.button_action_back;
            case "guide": return R.string.button_action_guide;
            case "start": return R.string.button_action_start;
            case "leftstick": return R.string.button_action_leftstick;
            case "rightstick": return R.string.button_action_rightstick;
            case "leftshoulder": return R.string.button_action_leftshoulder;
            case "rightshoulder": return R.string.button_action_rightshoulder;
            case "dpup": return R.string.button_action_dpup;
            case "dpdown": return R.string.button_action_dpdown;
            case "dpleft": return R.string.button_action_dpleft;
            case "dpright": return R.string.button_action_dpright;
            case "leftx": return R.string.axis_action_leftx;
            case "lefty": return R.string.axis_action_lefty;
            case "rightx": return R.string.axis_action_rightx;
            case "righty": return R.string.axis_action_righty;
            case "lefttrigger": return R.string.axis_action_lefttrigger;
            case "righttrigger": return R.string.axis_action_righttrigger;
            default: return R.string.app_name;
        }
    }

    private View bindingRow(String label, String value, int code, int axisIndex) {
        int accent = LauncherUi.accent(title);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(3), 0, ui.dp(3));
        TextView name = ui.text(label, 14, LauncherUi.MUTED, false);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        nameParams.setMarginEnd(ui.dp(8));
        row.addView(name, nameParams);

        boolean listening = capturing == code;
        MaterialButton assignment = ui.button(0, listening, accent);
        assignment.setTag(code);
        assignment.setText(listening
                ? getText(axisIndex >= 0 ? R.string.controller_capture_axis : R.string.controller_capture_button)
                : value);
        assignment.setContentDescription(getString(R.string.controller_binding_for, label, assignment.getText()));
        assignment.setMaxLines(2);
        assignment.setEllipsize(TextUtils.TruncateAt.END);
        assignment.setOnClickListener(v -> {
            capturing = listening ? NO_CAPTURE : code;
            rebuildRows();
        });
        row.addView(assignment, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));

        if (axisIndex >= 0 && profile.axis[axisIndex] >= 0) {
            boolean inverted = profile.axisInverted[axisIndex];
            MaterialButton invert = ui.button(0, false, accent);
            invert.setTag(-code);
            invert.setText(inverted ? "−" : "+");
            invert.setContentDescription(getString(
                    inverted ? R.string.controller_restore_direction : R.string.controller_invert, label));
            invert.setOnClickListener(v -> {
                profile.axisInverted[axisIndex] = !profile.axisInverted[axisIndex];
                profile.save(prefs, title.id, device);
                rebuildRows();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ui.dp(52), ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginStart(ui.dp(8));
            row.addView(invert, params);
        }
        return row;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (capturing >= CAPTURE_BUTTON_BASE && capturing < CAPTURE_AXIS_BASE
                && event.getAction() == KeyEvent.ACTION_DOWN
                && (event.getSource() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {
            int button = ControllerProfile.sdlButtonForKeycode(event.getKeyCode());
            if (button >= 0 && device != null && event.getDeviceId() == device.getId()) {
                profile.button[capturing - CAPTURE_BUTTON_BASE] = button;
                finishCapture();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (device == null || event.getDeviceId() != device.getId()
                || (event.getSource() & InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) {
            return super.dispatchGenericMotionEvent(event);
        }
        if (leftPreview != null && rightPreview != null) {
            leftPreview.setStick(axisValue(event, MotionEvent.AXIS_X), axisValue(event, MotionEvent.AXIS_Y));
            rightPreview.setStick(axisValue(event, MotionEvent.AXIS_Z), axisValue(event, MotionEvent.AXIS_RZ));
        }
        if (capturing >= CAPTURE_AXIS_BASE) {
            int best = -1;
            float bestValue = 0.5f;
            for (int i = 0; i < axes.size(); i++) {
                float v = event.getAxisValue(axes.get(i));
                if (Math.abs(v) > Math.abs(bestValue)) {
                    bestValue = v;
                    best = i;
                }
            }
            if (best >= 0) {
                profile.axis[capturing - CAPTURE_AXIS_BASE] = best;
                profile.axisInverted[capturing - CAPTURE_AXIS_BASE] = false;
                finishCapture();
            }
        }
        // Stick motion is for the preview and capture. Letting it fall through can
        // turn it into navigation keys that move a focused dead-zone slider.
        return true;
    }

    private static float axisValue(MotionEvent event, int axis) {
        float v = event.getAxisValue(axis);
        return Math.abs(v) < 0.08f ? 0f : Math.max(-1f, Math.min(1f, v));
    }

    private void finishCapture() {
        capturing = NO_CAPTURE;
        profile.save(prefs, title.id, device);
        rebuildRows();
    }

    @Override
    public void onBackPressed() {
        if (capturing != NO_CAPTURE) {
            capturing = NO_CAPTURE;
            rebuildRows();
            return;
        }
        super.onBackPressed();
    }

    /** Draws one stick as a dot inside a ring, with the dead zone as an inner circle. */
    static final class StickPreview extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint zone = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float dotRadius;
        private float x, y;
        private float deadZone;

        StickPreview(Context context, int accent) {
            super(context);
            float density = getResources().getDisplayMetrics().density;
            dotRadius = 5 * density;
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(density);
            ring.setColor(LauncherUi.MUTED);
            zone.setColor((accent & 0x00ffffff) | 0x45000000);
            dot.setColor(accent);
        }

        void setDeadZone(float dz) {
            deadZone = dz;
            invalidate();
        }

        void setStick(float x, float y) {
            if (this.x != x || this.y != y) {
                this.x = x;
                this.y = y;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.max(0, Math.min(cx, cy) - dotRadius * 2);
            canvas.drawCircle(cx, cy, r, ring);
            canvas.drawCircle(cx, cy, r * deadZone, zone);
            canvas.drawCircle(cx + x * r, cy + y * r, dotRadius, dot);
        }
    }
}
