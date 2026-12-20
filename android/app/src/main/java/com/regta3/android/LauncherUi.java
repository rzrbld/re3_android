package com.regta3.android;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.widget.TooltipCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import java.util.List;

final class LauncherUi {
    static final int BACKGROUND = 0xff101218;
    static final int SURFACE = 0xff191d25;
    static final int CONTROL = 0xff262c36;
    static final int TEXT = 0xfff2f3f5;
    static final int MUTED = 0xffb5bdca;
    static final int ERROR = 0xffffa69e;
    static final int AMBER = 0xfff4c542;

    private final Context context;

    LauncherUi(Context context) {
        this.context = context;
    }

    int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static int accent(Title title) {
        if (title == Title.SA) return 0xff84daa1;
        return title == Title.GTA3 ? AMBER : 0xfff481b7;
    }

    static int coverArt(Title title) {
        if (title == Title.SA) return R.drawable.cover_sa;
        return title == Title.GTA3 ? R.drawable.cover_gta3 : R.drawable.cover_vc;
    }

    static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void addRow(LinearLayout column, View view, int topMargin) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(topMargin);
        column.addView(view, params);
    }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    GradientDrawable rounded(int fill, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        return background;
    }

    TextView text(CharSequence text, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    MaterialButton button(int label, boolean primary, int accent) {
        MaterialButton button = new MaterialButton(context);
        if (label != 0) {
            button.setText(label);
        }
        button.setAllCaps(false);
        button.setLetterSpacing(0);
        button.setTextSize(15);
        button.setCornerRadius(dp(12));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(dp(52));
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        button.setGravity(Gravity.CENTER);

        int[][] states = {
                {-android.R.attr.state_enabled}, {android.R.attr.state_focused}, {}
        };
        button.setBackgroundTintList(new ColorStateList(states,
                new int[]{0xff303641, primary ? accent : 0xff3a424f, primary ? accent : CONTROL}));
        ColorStateList foreground = new ColorStateList(states,
                new int[]{0xffa3acbb, primary ? BACKGROUND : TEXT, primary ? BACKGROUND : TEXT});
        button.setTextColor(foreground);
        button.setIconTint(foreground);
        button.setStrokeWidth(dp(2));
        button.setStrokeColor(new ColorStateList(states,
                new int[]{Color.TRANSPARENT, primary ? TEXT : accent, Color.TRANSPARENT}));
        button.setRippleColor(ColorStateList.valueOf(primary ? 0x30000000 : 0x30ffffff));
        return button;
    }

    MaterialButton playButton(int accent) {
        MaterialButton play = button(R.string.launch, true, accent);
        play.setIconResource(R.drawable.ic_launcher_play);
        play.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        play.setIconSize(dp(20));
        play.setIconPadding(dp(6));
        return play;
    }

    MaterialButton iconButton(int icon, CharSequence label, int accent) {
        MaterialButton button = button(0, false, accent);
        button.setIconResource(icon);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconSize(dp(22));
        button.setIconPadding(0);
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(label);
        TooltipCompat.setTooltipText(button, label);
        return button;
    }

    LinearLayout header(CharSequence title, int backLabel, int accent, Runnable goBack) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        MaterialButton back = iconButton(R.drawable.ic_launcher_back, context.getText(backLabel), accent);
        back.setOnClickListener(v -> goBack.run());
        row.addView(back, new LinearLayout.LayoutParams(dp(52), dp(52)));

        TextView heading = text(title, 27, TEXT, true);
        ViewCompat.setAccessibilityHeading(heading, true);
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        headingParams.setMarginStart(dp(14));
        row.addView(heading, headingParams);
        return row;
    }

    LinearLayout section(int title) {
        LinearLayout section = column();
        section.setPadding(dp(16), dp(14), dp(16), dp(14));
        section.setBackground(rounded(SURFACE, 18));
        TextView heading = text(context.getText(title), 18, TEXT, true);
        ViewCompat.setAccessibilityHeading(heading, true);
        section.addView(heading, matchWrap());
        return section;
    }

    Spinner dropdown() {
        Spinner spinner = new Spinner(context, Spinner.MODE_DROPDOWN);
        spinner.setId(View.generateViewId());
        spinner.setBackgroundResource(R.drawable.bg_launcher_dropdown);
        spinner.setPopupBackgroundDrawable(rounded(SURFACE, 10));
        spinner.setMinimumHeight(dp(48));
        spinner.setPaddingRelative(0, 0, dp(32), 0);
        return spinner;
    }

    ArrayAdapter<String> dropdownOptions(List<String> labels) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, R.layout.spinner_item, labels);
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        return adapter;
    }

    LinearLayout accessNotice(Runnable requestAccess) {
        LinearLayout notice = column();
        notice.setBackground(rounded(0xff30291c, 16));
        notice.setPadding(dp(14), dp(12), dp(14), dp(12));
        notice.addView(text(context.getText(R.string.access_required), 14, TEXT, false), matchWrap());
        MaterialButton grant = button(R.string.grant_access, false, AMBER);
        grant.setOnClickListener(v -> requestAccess.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        notice.addView(grant, params);
        return notice;
    }

    View page(LinearLayout content, int maxWidth, boolean showArtwork) {
        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(BACKGROUND);
        if (showArtwork) {
            ImageView backdrop = new ImageView(context);
            backdrop.setImageResource(R.drawable.bg_main_image);
            backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
            backdrop.setAlpha(0.42f);
            backdrop.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
            View scrim = new View(context);
            scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x90101218, 0x20101218, 0xe8101218}));
            root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        }

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout widthLimit = new FrameLayout(context) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int width = Math.min(MeasureSpec.getSize(widthSpec), dp(maxWidth));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
            }
        };
        scroll.addView(widthLimit, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER_HORIZONTAL));
        widthLimit.addView(content, new FrameLayout.LayoutParams(-1, -2));
        content.setPadding(dp(16), dp(20), dp(16), dp(20));
        ViewCompat.setOnApplyWindowInsetsListener(scroll, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        return root;
    }

    static void hideSystemBars(Window window) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams params = window.getAttributes();
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(params);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }
}
