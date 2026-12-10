package com.regta3.android;

import android.content.SharedPreferences;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Per-title controller profile for one controller model. Bindings are stored
 * the way SDL's Android driver numbers things: buttons by SDL controller
 * button index (Android already reports gamepad keycodes in that order) and
 * axes by position in the device's sorted axis list. The engine turns the
 * file into an SDL game controller mapping for the matching device.
 *
 * Profiles are keyed by vendor, product and name, not by device id, so two
 * identical controllers share one profile.
 */
public final class ControllerProfile {
    public static final String[] BUTTON_ACTIONS = {
            "a", "b", "x", "y", "back", "guide", "start", "leftstick", "rightstick",
            "leftshoulder", "rightshoulder", "dpup", "dpdown", "dpleft", "dpright"};
    public static final String[] AXIS_ACTIONS = {
            "leftx", "lefty", "rightx", "righty", "lefttrigger", "righttrigger"};

    public final int[] button = new int[BUTTON_ACTIONS.length];
    public final int[] axis = new int[AXIS_ACTIONS.length];
    public final boolean[] axisInverted = new boolean[AXIS_ACTIONS.length];
    public float deadzoneLeft = 0.3f;
    public float deadzoneRight = 0.3f;
    public boolean preferred;

    /** Android keycode to SDL button index, as SDL_sysjoystick.c does it. */
    public static int sdlButtonForKeycode(int keycode) {
        switch (keycode) {
            case KeyEvent.KEYCODE_BUTTON_A: return 0;
            case KeyEvent.KEYCODE_BUTTON_B: return 1;
            case KeyEvent.KEYCODE_BUTTON_X: return 2;
            case KeyEvent.KEYCODE_BUTTON_Y: return 3;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_BACK: return 4;
            case KeyEvent.KEYCODE_BUTTON_MODE: return 5;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_MENU: return 6;
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return 7;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return 8;
            case KeyEvent.KEYCODE_BUTTON_L1: return 9;
            case KeyEvent.KEYCODE_BUTTON_R1: return 10;
            case KeyEvent.KEYCODE_DPAD_UP: return 11;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 12;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 13;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 14;
            case KeyEvent.KEYCODE_BUTTON_L2: return 15;
            case KeyEvent.KEYCODE_BUTTON_R2: return 16;
            case KeyEvent.KEYCODE_BUTTON_C: return 17;
            case KeyEvent.KEYCODE_BUTTON_Z: return 18;
            default: return -1;
        }
    }

    public static String buttonName(int sdlButton) {
        String[] names = {"A", "B", "X", "Y", "Back/Select", "Guide/Mode", "Start/Menu",
                "Left stick click", "Right stick click", "Left bumper", "Right bumper",
                "D-pad up", "D-pad down", "D-pad left", "D-pad right",
                "Left trigger (button)", "Right trigger (button)", "C", "Z"};
        return sdlButton >= 0 && sdlButton < names.length ? names[sdlButton] : "None";
    }

    public static boolean isGamepad(InputDevice d) {
        if (d == null) {
            return false;
        }
        int sources = d.getSources();
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    /** The SDL axis ids for a device, in the order SDL's Android code sorts them. */
    public static List<Integer> sdlAxes(InputDevice d) {
        List<InputDevice.MotionRange> ranges = new ArrayList<>(d.getMotionRanges());
        Collections.sort(ranges, new Comparator<InputDevice.MotionRange>() {
            int sortKey(int axis) {
                if (axis == MotionEvent.AXIS_GAS) {
                    axis = MotionEvent.AXIS_BRAKE;
                } else if (axis == MotionEvent.AXIS_BRAKE) {
                    axis = MotionEvent.AXIS_GAS;
                }
                if (axis == MotionEvent.AXIS_Z) {
                    axis = MotionEvent.AXIS_RZ - 1;
                } else if (axis > MotionEvent.AXIS_Z && axis < MotionEvent.AXIS_RZ) {
                    --axis;
                }
                return axis;
            }

            @Override
            public int compare(InputDevice.MotionRange a, InputDevice.MotionRange b) {
                return sortKey(a.getAxis()) - sortKey(b.getAxis());
            }
        });
        List<Integer> out = new ArrayList<>();
        for (InputDevice.MotionRange r : ranges) {
            if ((r.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) {
                continue;
            }
            if (r.getAxis() == MotionEvent.AXIS_HAT_X || r.getAxis() == MotionEvent.AXIS_HAT_Y) {
                continue;
            }
            out.add(r.getAxis());
        }
        return out;
    }

    private static int indexOf(List<Integer> axes, int androidAxis) {
        int i = axes.indexOf(androidAxis);
        return i;
    }

    public static ControllerProfile defaults(InputDevice d) {
        ControllerProfile p = new ControllerProfile();
        for (int i = 0; i < BUTTON_ACTIONS.length; i++) {
            p.button[i] = i;
        }
        List<Integer> axes = d == null ? Collections.emptyList() : sdlAxes(d);
        int[] wanted = {MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
                MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER};
        for (int i = 0; i < AXIS_ACTIONS.length; i++) {
            int idx = indexOf(axes, wanted[i]);
            if (idx < 0 && i >= 4) {
                // Moga-style triggers report gas/brake instead of LTRIGGER/RTRIGGER
                idx = indexOf(axes, i == 4 ? MotionEvent.AXIS_BRAKE : MotionEvent.AXIS_GAS);
            }
            p.axis[i] = idx;
        }
        return p;
    }

    /** Profile storage key shared by identical controllers. */
    public static String key(InputDevice d) {
        return String.format(Locale.ROOT, "%04x:%04x:%s", d.getVendorId(), d.getProductId(), d.getName());
    }

    private static String prefKey(String titleId, InputDevice d, String suffix) {
        return "ctrl_" + titleId + "_" + key(d) + "_" + suffix;
    }

    public static boolean hasProfile(SharedPreferences prefs, String titleId, InputDevice d) {
        return prefs.contains(prefKey(titleId, d, "button_a"));
    }

    public static ControllerProfile load(SharedPreferences prefs, String titleId, InputDevice d) {
        ControllerProfile p = defaults(d);
        if (!hasProfile(prefs, titleId, d)) {
            return p;
        }
        for (int i = 0; i < BUTTON_ACTIONS.length; i++) {
            p.button[i] = prefs.getInt(prefKey(titleId, d, "button_" + BUTTON_ACTIONS[i]), p.button[i]);
        }
        for (int i = 0; i < AXIS_ACTIONS.length; i++) {
            p.axis[i] = prefs.getInt(prefKey(titleId, d, "axis_" + AXIS_ACTIONS[i]), p.axis[i]);
            p.axisInverted[i] = prefs.getBoolean(prefKey(titleId, d, "axisinv_" + AXIS_ACTIONS[i]), false);
        }
        p.deadzoneLeft = prefs.getFloat(prefKey(titleId, d, "deadzone_left"), p.deadzoneLeft);
        p.deadzoneRight = prefs.getFloat(prefKey(titleId, d, "deadzone_right"), p.deadzoneRight);
        p.preferred = prefs.getBoolean(prefKey(titleId, d, "preferred"), false);
        return p;
    }

    public void save(SharedPreferences prefs, String titleId, InputDevice d) {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < BUTTON_ACTIONS.length; i++) {
            e.putInt(prefKey(titleId, d, "button_" + BUTTON_ACTIONS[i]), button[i]);
        }
        for (int i = 0; i < AXIS_ACTIONS.length; i++) {
            e.putInt(prefKey(titleId, d, "axis_" + AXIS_ACTIONS[i]), axis[i]);
            e.putBoolean(prefKey(titleId, d, "axisinv_" + AXIS_ACTIONS[i]), axisInverted[i]);
        }
        e.putFloat(prefKey(titleId, d, "deadzone_left"), deadzoneLeft);
        e.putFloat(prefKey(titleId, d, "deadzone_right"), deadzoneRight);
        if (preferred) {
            // Only one preferred controller per title.
            for (InputDevice other : connected()) {
                if (other != null && !other.equals(d)) {
                    e.putBoolean(prefKey(titleId, other, "preferred"), false);
                }
            }
        }
        e.putBoolean(prefKey(titleId, d, "preferred"), preferred);
        e.apply();
    }

    public static List<InputDevice> connected() {
        List<InputDevice> out = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (isGamepad(d)) {
                out.add(d);
            }
        }
        return out;
    }

    /** First connected controller with a profile for this title, preferring the flagged one. */
    public static InputDevice pickForLaunch(SharedPreferences prefs, String titleId) {
        InputDevice fallback = null;
        for (InputDevice d : connected()) {
            if (!hasProfile(prefs, titleId, d)) {
                continue;
            }
            if (prefs.getBoolean(prefKey(titleId, d, "preferred"), false)) {
                return d;
            }
            if (fallback == null) {
                fallback = d;
            }
        }
        return fallback;
    }

    /** The engine-side file: key=value lines, see psAndroidSetupControllers(). */
    public String toFile(InputDevice d) {
        StringBuilder sb = new StringBuilder();
        sb.append("vendor=").append(d.getVendorId()).append('\n');
        sb.append("product=").append(d.getProductId()).append('\n');
        sb.append("name=").append(d.getName().replace('\n', ' ')).append('\n');
        if (preferred) {
            sb.append("preferred=").append(d.getName().replace('\n', ' ')).append('\n');
        }
        sb.append(String.format(Locale.ROOT, "deadzone_left=%.2f%n", deadzoneLeft));
        sb.append(String.format(Locale.ROOT, "deadzone_right=%.2f%n", deadzoneRight));
        for (int i = 0; i < BUTTON_ACTIONS.length; i++) {
            if (button[i] >= 0) {
                sb.append(BUTTON_ACTIONS[i]).append("=b").append(button[i]).append('\n');
            }
        }
        for (int i = 0; i < AXIS_ACTIONS.length; i++) {
            if (axis[i] >= 0) {
                sb.append(AXIS_ACTIONS[i]).append("=a").append(axis[i]).append(axisInverted[i] ? "~" : "").append('\n');
            }
        }
        return sb.toString();
    }

    public String describeButton(int actionIndex) {
        return buttonName(button[actionIndex]);
    }

    public String describeAxis(int actionIndex, List<Integer> axes) {
        int idx = axis[actionIndex];
        if (idx < 0 || idx >= axes.size()) {
            return "None";
        }
        String name;
        switch (axes.get(idx)) {
            case MotionEvent.AXIS_X: name = "Left stick X"; break;
            case MotionEvent.AXIS_Y: name = "Left stick Y"; break;
            case MotionEvent.AXIS_Z: name = "Z"; break;
            case MotionEvent.AXIS_RX: name = "RX"; break;
            case MotionEvent.AXIS_RY: name = "RY"; break;
            case MotionEvent.AXIS_RZ: name = "Right stick Y / RZ"; break;
            case MotionEvent.AXIS_LTRIGGER: name = "Left trigger"; break;
            case MotionEvent.AXIS_RTRIGGER: name = "Right trigger"; break;
            case MotionEvent.AXIS_BRAKE: name = "Brake (left trigger)"; break;
            case MotionEvent.AXIS_GAS: name = "Gas (right trigger)"; break;
            default: name = "Axis " + axes.get(idx); break;
        }
        return name + (axisInverted[actionIndex] ? " (inverted)" : "");
    }
}
