package com.regta3.android;

import android.app.Presentation;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Live world map on a display separate from the SDL surface. */
final class SecondaryMapPresentation extends Presentation {
    static final String PREFERENCE = "secondary_map_";
    private static final int PANEL = 0xff161e2d;
    private static final int EDGE = 0xff455468;

    private final File game;
    private final Title title;
    private final float bound;
    private MapView mapView;
    private TextView status;
    private Button recenter;
    private Button clearWaypoint;
    private TextView waypointHint;
    private ExecutorService loader;

    SecondaryMapPresentation(Context context, Display display, File game, Title title) {
        super(context, display, android.R.style.Theme_Material_NoActionBar_Fullscreen);
        this.game = game;
        this.title = title;
        bound = title == Title.SA ? 3000f : 2000f;
    }

    static Display findDisplay(Context context, int excludedId) {
        DisplayManager manager = context.getSystemService(DisplayManager.class);
        Display[] displays = manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        for (Display display : displays) {
            if (display.getDisplayId() != excludedId) {
                return display;
            }
        }
        return null;
    }

    private static native void setTrackingEnabled(boolean enabled);
    private static native int readSnapshot(ByteBuffer buffer, int previous);
    private static native void requestWaypoint(boolean clear, float x, float y);

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        Context context = getContext();
        FrameLayout root = new FrameLayout(context);
        mapView = new MapView(context);
        root.addView(mapView, new FrameLayout.LayoutParams(-1, -1));

        status = new TextView(context);
        status.setText(R.string.secondary_map_loading);
        status.setTextColor(Color.WHITE);
        status.setTextSize(15);
        status.setGravity(Gravity.CENTER);
        status.setPadding(mapView.dp(20), mapView.dp(12), mapView.dp(20), mapView.dp(12));
        status.setBackground(panel());
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        LinearLayout controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout waypointControls = new FrameLayout(context);
        LinearLayout.LayoutParams waypointSlot = new LinearLayout.LayoutParams(0, -2, 1f);
        waypointSlot.setMarginEnd(mapView.dp(8));
        controls.addView(waypointControls, waypointSlot);

        waypointHint = new TextView(context);
        waypointHint.setText(R.string.secondary_map_waypoint_hint);
        waypointHint.setTextColor(Color.WHITE);
        waypointHint.setTextSize(13);
        waypointHint.setMaxLines(2);
        waypointHint.setPadding(mapView.dp(12), mapView.dp(8), mapView.dp(12), mapView.dp(8));
        waypointHint.setBackground(panel());
        waypointHint.setVisibility(View.GONE);
        waypointControls.addView(waypointHint, new FrameLayout.LayoutParams(-2, -2, Gravity.START));

        clearWaypoint = mapButton(context, R.string.secondary_map_clear_waypoint,
                () -> requestWaypoint(true, 0, 0));
        clearWaypoint.setVisibility(View.GONE);
        waypointControls.addView(clearWaypoint, new FrameLayout.LayoutParams(-2, -2, Gravity.START));

        recenter = mapButton(context, R.string.secondary_map_recenter, mapView::recenter);
        recenter.setVisibility(View.INVISIBLE);
        controls.addView(recenter, new LinearLayout.LayoutParams(-2, -2));
        FrameLayout.LayoutParams footer = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        footer.setMargins(mapView.dp(16), mapView.dp(16), mapView.dp(16), mapView.dp(16));
        root.addView(controls, footer);
        setContentView(root);
        getWindow().setLayout(-1, -1);
    }

    private Button mapButton(Context context, int label, Runnable action) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setMinimumHeight(mapView.dp(48));
        button.setPadding(mapView.dp(16), mapView.dp(8), mapView.dp(16), mapView.dp(8));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), panel(), null));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void updateWaypointControls() {
        boolean canPlace = mapView.assets != null && mapView.hasPlayer;
        boolean hasWaypoint = mapView.waypointIndex >= 0;
        waypointHint.setVisibility(canPlace && !hasWaypoint ? View.VISIBLE : View.GONE);
        clearWaypoint.setVisibility(canPlace && hasWaypoint ? View.VISIBLE : View.GONE);
    }

    private GradientDrawable panel() {
        GradientDrawable background = new GradientDrawable();
        background.setColor(PANEL);
        background.setCornerRadius(mapView.dp(12));
        background.setStroke(mapView.dp(1), EDGE);
        return background;
    }

    @Override
    protected void onStart() {
        super.onStart();
        setTrackingEnabled(true);
        mapView.post(mapView.update);
        ExecutorService request = Executors.newSingleThreadExecutor();
        loader = request;
        request.execute(() -> {
            try {
                RadarMapAssets assets = RadarMapAssets.load(game, title);
                mapView.post(() -> {
                    if (loader == request) {
                        mapView.assets = assets;
                        mapView.updateIcons();
                        mapView.invalidate();
                        status.setVisibility(View.GONE);
                        recenter.setVisibility(View.VISIBLE);
                        updateWaypointControls();
                    }
                });
            } catch (IOException e) {
                Log.w("SecondaryMap", "Could not load radar map", e);
                mapView.post(() -> {
                    if (loader == request) {
                        status.setText(R.string.secondary_map_unavailable);
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        request.shutdown();
    }

    @Override
    protected void onStop() {
        loader.shutdownNow();
        loader = null;
        mapView.removeCallbacks(mapView.update);
        setTrackingEnabled(false);
        super.onStop();
    }

    private final class MapView extends View {
        private static final int MARKERS = 256;
        private static final int HEADER_BYTES = 20;
        private static final int MARKER_BYTES = 44;
        private static final int ICON_BYTES = 32;
        private static final int UPDATE_MS = 40;

        private final ByteBuffer snapshot = ByteBuffer.allocateDirect(
                HEADER_BYTES + MARKER_BYTES * MARKERS).order(ByteOrder.nativeOrder());
        private final Bitmap[] markerIcons = new Bitmap[MARKERS];
        private final byte[] iconName = new byte[ICON_BYTES];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF rect = new RectF();
        private final Path arrow = new Path();
        private final Path waypointPin = new Path();
        private final GestureDetector drag;
        private final ScaleGestureDetector pinch;
        private final Runnable update = new Runnable() {
            @Override
            public void run() {
                int next = readSnapshot(snapshot, revision);
                if (next != revision) {
                    revision = next;
                    boolean hadPlayer = hasPlayer;
                    boolean hadWaypoint = waypointIndex >= 0;
                    markerCount = snapshot.getInt(0);
                    hasPlayer = markerCount >= 0;
                    waypointIndex = snapshot.getInt(16);
                    playerX = snapshot.getFloat(4);
                    playerY = snapshot.getFloat(8);
                    heading = (float) Math.toDegrees(snapshot.getFloat(12));
                    if (hasPlayer && following) {
                        centerX = playerX;
                        centerY = playerY;
                        clampCenter();
                    }
                    if (assets != null) {
                        updateIcons();
                    }
                    if (hadPlayer != hasPlayer || hadWaypoint != (waypointIndex >= 0)) {
                        updateWaypointControls();
                    }
                    invalidate();
                }
                postDelayed(this, UPDATE_MS);
            }
        };

        private RadarMapAssets assets;
        private int revision;
        private int markerCount;
        private int waypointIndex = -1;
        private boolean hasPlayer;
        private float playerX;
        private float playerY;
        private float heading;
        private float centerX;
        private float centerY;
        private float zoom = 2.2f;
        private boolean following = true;
        private boolean multiTouch;

        MapView(Context context) {
            super(context);
            setContentDescription(context.getString(R.string.secondary_map));
            arrow.moveTo(0, -dp(12));
            arrow.lineTo(dp(8), dp(8));
            arrow.lineTo(0, dp(4));
            arrow.lineTo(-dp(8), dp(8));
            arrow.close();
            waypointPin.moveTo(0, 0);
            waypointPin.cubicTo(-dp(4), -dp(6), -dp(9), -dp(10), -dp(9), -dp(16));
            waypointPin.cubicTo(-dp(9), -dp(28), dp(9), -dp(28), dp(9), -dp(16));
            waypointPin.cubicTo(dp(9), -dp(10), dp(4), -dp(6), 0, 0);
            waypointPin.close();

            drag = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent event) {
                    return true;
                }

                @Override
                public boolean onSingleTapUp(MotionEvent event) {
                    if (!multiTouch && assets != null && hasPlayer) {
                        float scale = scale();
                        float x = centerX + (event.getX() - getWidth() / 2f) / scale;
                        float y = centerY - (event.getY() - getHeight() / 2f) / scale;
                        if (x >= -bound && x <= bound && y >= -bound && y <= bound) {
                            requestWaypoint(false, x, y);
                        }
                    }
                    return true;
                }

                @Override
                public boolean onScroll(MotionEvent down, MotionEvent move, float dx, float dy) {
                    if (!multiTouch && assets != null) {
                        following = false;
                        centerX += dx / scale();
                        centerY -= dy / scale();
                        clampCenter();
                        invalidate();
                    }
                    return true;
                }
            });
            drag.setOnDoubleTapListener(null);
            pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    if (assets == null) {
                        return false;
                    }
                    float old = scale();
                    zoom = Math.max(1f, Math.min(8f, zoom * detector.getScaleFactor()));
                    float shift = 1f / old - 1f / scale();
                    following = false;
                    centerX += (detector.getFocusX() - getWidth() / 2f) * shift;
                    centerY -= (detector.getFocusY() - getHeight() / 2f) * shift;
                    clampCenter();
                    invalidate();
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
        }

        int dp(float value) {
            return Math.round(value * getResources().getDisplayMetrics().density);
        }

        private float scale() {
            return Math.max(1, Math.min(getWidth(), getHeight())) * zoom / (2 * bound);
        }

        private void clampCenter() {
            float x = Math.max(0, bound - getWidth() / (2 * scale()));
            float y = Math.max(0, bound - getHeight() / (2 * scale()));
            centerX = Math.max(-x, Math.min(x, centerX));
            centerY = Math.max(-y, Math.min(y, centerY));
        }

        void recenter() {
            following = true;
            centerX = playerX;
            centerY = playerY;
            clampCenter();
            invalidate();
        }

        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (following) {
                recenter();
            } else {
                clampCenter();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                multiTouch = false;
            }
            if (event.getPointerCount() > 1) {
                multiTouch = true;
            }
            pinch.onTouchEvent(event);
            drag.onTouchEvent(event);
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(PANEL);
            if (assets == null) {
                return;
            }
            float scale = scale();
            float left = getWidth() / 2f - centerX * scale;
            float top = getHeight() / 2f + centerY * scale;
            float extent = bound * scale;
            rect.set(left - extent, top - extent, left + extent, top + extent);
            canvas.drawBitmap(assets.map, null, rect, paint);
            int radius = dp(11);
            for (int i = 0; i < markerCount; i++) {
                if (i == waypointIndex) {
                    continue;
                }
                int offset = HEADER_BYTES + i * MARKER_BYTES;
                float x = left + snapshot.getFloat(offset) * scale;
                float y = top - snapshot.getFloat(offset + 4) * scale;
                Bitmap icon = markerIcons[i];
                if (icon == null) {
                    paint.setColor(PANEL);
                    canvas.drawCircle(x, y, dp(6), paint);
                    paint.setColor(snapshot.getInt(offset + 8));
                    canvas.drawCircle(x, y, dp(4), paint);
                } else {
                    rect.set(x - radius, y - radius, x + radius, y + radius);
                    canvas.drawBitmap(icon, null, rect, paint);
                }
            }
            if (waypointIndex >= 0 && waypointIndex < markerCount) {
                int offset = HEADER_BYTES + waypointIndex * MARKER_BYTES;
                drawWaypoint(canvas, left + snapshot.getFloat(offset) * scale,
                        top - snapshot.getFloat(offset + 4) * scale);
            }
            if (hasPlayer) {
                canvas.save();
                canvas.translate(left + playerX * scale, top - playerY * scale);
                canvas.rotate(heading);
                paint.setColor(PANEL);
                paint.setStrokeWidth(dp(4));
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawPath(arrow, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xff9ae4ff);
                canvas.drawPath(arrow, paint);
                canvas.restore();
            }
        }

        private void drawWaypoint(Canvas canvas, float x, float y) {
            canvas.save();
            canvas.translate(x, y);
            paint.setColor(PANEL);
            paint.setStrokeWidth(dp(3));
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(waypointPin, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffff5c68);
            canvas.drawPath(waypointPin, paint);
            paint.setColor(PANEL);
            canvas.drawCircle(0, -dp(16), dp(3), paint);
            canvas.restore();
        }

        private void updateIcons() {
            for (int i = 0; i < markerCount; i++) {
                int start = HEADER_BYTES + i * MARKER_BYTES + 12;
                int length = 0;
                for (int j = 0; j < iconName.length; j++) {
                    byte value = snapshot.get(start + j);
                    if (value == 0) {
                        break;
                    }
                    iconName[length++] = value >= 'A' && value <= 'Z' ? (byte) (value + 'a' - 'A') : value;
                }
                markerIcons[i] = length == 0 ? null
                        : assets.icons.get(new String(iconName, 0, length, StandardCharsets.US_ASCII));
            }
        }
    }
}
