package com.regta3.android;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import org.libsdl.app.SDLActivity;
import org.libsdl.app.SDLControllerManager;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs one engine inside SDL's Android activity. The launcher starts a
 * subclass with the title id; the imported game folder becomes the engine's
 * working directory. Saves live in userfiles inside that game directory.
 *
 * Each title declares its own android:process, so engine global state never
 * survives into another title. The process is ended when the engine quits
 * because the engines cannot be re-initialised inside one process.
 */
public abstract class GameActivity extends SDLActivity {
    public static final String EXTRA_TITLE = "com.regta3.android.TITLE";
    public static final String EXTRA_RENDERER = "com.regta3.android.RENDERER";
    public static final String EXTRA_VULKAN_DRIVER = "com.regta3.android.VULKAN_DRIVER";
    public static final String EXTRA_RENDER_SCALE = "com.regta3.android.RENDER_SCALE";
    public static final String EXTRA_FPS_COUNTER = "com.regta3.android.FPS_COUNTER";
    public static final String EXTRA_MAX_FPS = "com.regta3.android.MAX_FPS";

    public static final String EXTRA_SECONDARY_MAP = "com.regta3.android.SECONDARY_MAP";

    private SecondaryMapPresentation secondaryMap;
    private DisplayManager displayManager;
    private final DisplayManager.DisplayListener mapDisplayListener = new DisplayManager.DisplayListener() {
        @Override
        public void onDisplayAdded(int id) {
            updateSecondaryMap();
        }

        @Override
        public void onDisplayRemoved(int id) {
            updateSecondaryMap();
        }

        @Override
        public void onDisplayChanged(int id) {
            updateSecondaryMap();
        }
    };

    @Override
    protected String[] getLibraries() {
        Title t = title();
        Renderer renderer = Renderer.byId(getIntent().getStringExtra(EXTRA_RENDERER));
        if (!renderer.isAvailable(getApplicationContext(), t)) {
            throw new IllegalStateException("Renderer " + renderer.id + " is unavailable");
        }
        return new String[]{"SDL2", renderer.library(t)};
    }

    @Override
    protected String[] getArguments() {
        Title t = title();
        Context ctx = getApplicationContext();
        String game = GameFolders.gamePath(ctx, t);
        File config = GameFolders.configDir(ctx, t);
        if (game == null) {
            throw new IllegalStateException("No game folder selected for " + t.name);
        }
        if (!config.isDirectory() && !config.mkdirs()) {
            throw new IllegalStateException("Cannot create config directory " + config);
        }
        List<String> args = new ArrayList<>();
        args.add("--game-dir");
        args.add(game);
        args.add("--config-dir");
        args.add(config.getAbsolutePath());
        args.add("--render-scale");
        args.add(String.valueOf(getIntent().getIntExtra(EXTRA_RENDER_SCALE, 100)));
        if (getIntent().getBooleanExtra(EXTRA_FPS_COUNTER, false)) {
            args.add("--fps-counter");
        }
        args.add("--max-fps");
        args.add(String.valueOf(getIntent().getIntExtra(EXTRA_MAX_FPS, 30)));
        return args.toArray(new String[0]);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DriverPackages.prepareLaunch(this, title(),
                Renderer.byId(getIntent().getStringExtra(EXTRA_RENDERER)),
                getIntent().getStringExtra(EXTRA_VULKAN_DRIVER));
        super.onCreate(savedInstanceState);
        hideSystemBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        gameResumed = true;
        getWindow().getDecorView().post(this::restoreControllerFocus);
    }

    private boolean gameResumed;

    @Override
    protected void onPause() {
        gameResumed = false;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            restoreControllerFocus();
        }
    }

    // SDL can remain RESUMED across a window focus change on multi-display
    // devices. In that case its surface resume callback does not run again.
    private void restoreControllerFocus() {
        View surface = mSurface;
        if (!gameResumed || surface == null || mScreenKeyboardShown
                || !surface.hasWindowFocus() || !surface.isShown() || isFinishing()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && surface.isAttachedToWindow()) {
            surface.requestUnbufferedDispatch(InputDevice.SOURCE_CLASS_JOYSTICK);
        }
        if (surface.isFocused()) {
            return;
        }
        View focused = getCurrentFocus();
        if (focused == null || focused == getWindow().getDecorView() || focused == mLayout) {
            surface.requestFocus();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Repair focus before dispatch so the first press reaches SDL exactly once.
        if (event.isFromSource(InputDevice.SOURCE_GAMEPAD)
                || event.isFromSource(InputDevice.SOURCE_DPAD)
                || KeyEvent.isGamepadButton(event.getKeyCode())) {
            restoreControllerFocus();
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        // The Retroid sends both sticks and D-pad hats as joystick motion.
        // Route that stream once, without requiring a key to navigate the view tree.
        if (event.isFromSource(InputDevice.SOURCE_CLASS_JOYSTICK)
                && event.getActionMasked() == MotionEvent.ACTION_MOVE
                && gameResumed && !mBrokenLibraries && !mScreenKeyboardShown
                && mSurface != null && mSurface.hasWindowFocus() && mSurface.isShown()) {
            if (!mSurface.isFocused()) {
                restoreControllerFocus();
            }
            if (mSurface.isFocused()) {
                return SDLControllerManager.handleJoystickMotionEvent(event);
            }
        }
        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!mBrokenLibraries && getIntent().getBooleanExtra(EXTRA_SECONDARY_MAP, false)) {
            displayManager = getSystemService(DisplayManager.class);
            displayManager.registerDisplayListener(mapDisplayListener, null);
            updateSecondaryMap();
        }
    }

    @Override
    protected void onStop() {
        if (displayManager != null) {
            displayManager.unregisterDisplayListener(mapDisplayListener);
            displayManager = null;
        }
        closeSecondaryMap();
        super.onStop();
    }

    private void updateSecondaryMap() {
        if (displayManager == null) {
            return;
        }
        Display display = SecondaryMapPresentation.findDisplay(
                this, getWindowManager().getDefaultDisplay().getDisplayId());
        if (secondaryMap != null && display != null && secondaryMap.isShowing()
                && display.getDisplayId() == secondaryMap.getDisplay().getDisplayId()) {
            return;
        }
        closeSecondaryMap();
        String path = GameFolders.gamePath(this, title());
        if (display != null && path != null) {
            SecondaryMapPresentation map = new SecondaryMapPresentation(this, display, new File(path), title());
            try {
                map.show();
                secondaryMap = map;
            } catch (WindowManager.InvalidDisplayException e) {
                Log.w("SecondaryMap", "Second screen became unavailable", e);
            }
        }
    }

    private void closeSecondaryMap() {
        if (secondaryMap != null) {
            secondaryMap.dismiss();
            secondaryMap = null;
        }
    }

    /** Immersive full screen: no status or navigation bar, draw into the cutout. */
    private void hideSystemBars() {
        Window w = getWindow();
        if (w == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            w.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = w.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            }
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            Process.killProcess(Process.myPid());
        }
    }

    protected Title title() {
        Title t = Title.byId(getIntent().getStringExtra(EXTRA_TITLE));
        if (t == null) {
            throw new IllegalArgumentException("Missing title extra");
        }
        return t;
    }
}
