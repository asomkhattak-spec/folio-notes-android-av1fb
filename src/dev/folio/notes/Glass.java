package dev.folio.notes;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;

/** Shared glass palette, drawable factories, and ambient background for the tool screens. */
public final class Glass {
    // Palette fields are refreshed by applyTheme() at the start of every screen
    // so the 30 theme presets flow through all native and canvas UI.
    public static int BG = 0xFF0B0B12;
    public static int ACCENT = 0xFFFFD60A;
    public static int ACCENT_FG = 0xFF17171E;
    public static int BG_TOP = 0xFF151522;
    public static int BG_MID = 0xFF0D0D16;
    public static int BG_BOTTOM = 0xFF07070C;
    public static int GLOW1 = 0xFFFFD60A;
    public static int GLOW2 = 0xFFBF5AF2;
    public static int GLOW3 = 0xFF0A84FF;
    public static String THEME_ID = FolioTheme.DEFAULT_ID;
    public static String THEME_NAME = "Amber Glass";
    public static final int TEXT = 0xFFF6F6FB;
    public static final int TEXT_BODY = 0xFFD6D6E3;
    public static final int MUTED = 0xFF8F8FA3;
    public static final int DIM = 0xFF727286;
    public static final int DANGER = 0xFFFF6B6B;
    public static final int SUCCESS = 0xFF30D158;

    private Glass() {}

    public static void applyTheme(Context context) {
        FolioTheme theme = FolioTheme.current(context);
        BG = theme.bgMid;
        ACCENT = theme.accent;
        ACCENT_FG = theme.accentFg;
        BG_TOP = theme.bgTop;
        BG_MID = theme.bgMid;
        BG_BOTTOM = theme.bgBottom;
        GLOW1 = theme.glow1;
        GLOW2 = theme.glow2;
        GLOW3 = theme.glow3;
        THEME_ID = theme.id;
        THEME_NAME = theme.name;
    }

    public static int blend(int a, int b, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int aa = (int) (((a >> 24) & 0xFF) * (1f - clamped) + ((b >> 24) & 0xFF) * clamped);
        int rr = (int) (((a >> 16) & 0xFF) * (1f - clamped) + ((b >> 16) & 0xFF) * clamped);
        int gg = (int) (((a >> 8) & 0xFF) * (1f - clamped) + ((b >> 8) & 0xFF) * clamped);
        int bb = (int) (((a) & 0xFF) * (1f - clamped) + ((b) & 0xFF) * clamped);
        return (aa << 24) | (rr << 16) | (gg << 8) | bb;
    }

    public static float dp(Context context, float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    public static int dpi(Context context, float value) {
        return Math.round(dp(context, value));
    }

    public static int withAlpha(int color, float alpha) {
        int a = (int) (Math.max(0f, Math.min(1f, alpha)) * 255f + 0.5f);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static void styleWindow(Activity activity) {
        Window window = activity.getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        window.getDecorView().setSystemUiVisibility(0);
    }

    public static GradientDrawable glass(Context context, float radiusDp, int fillColor,
                                         int strokeColor, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setColor(fillColor);
        if (strokeDp > 0f) drawable.setStroke(Math.max(1, dpi(context, strokeDp)), strokeColor);
        return drawable;
    }

    public static GradientDrawable gradientGlass(Context context, float radiusDp, int topColor,
                                                 int bottomColor, int strokeColor, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{topColor, bottomColor});
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeDp > 0f) drawable.setStroke(Math.max(1, dpi(context, strokeDp)), strokeColor);
        return drawable;
    }

    public static GradientDrawable circle(Context context, int fillColor, int strokeColor, float strokeDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(fillColor);
        if (strokeDp > 0f) drawable.setStroke(Math.max(1, dpi(context, strokeDp)), strokeColor);
        return drawable;
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static Drawable cardBackground(Context context, float radiusDp) {
        int top = blend(withAlpha(0xFFFFFFFF, 0.10f), withAlpha(ACCENT, 0.14f), 0.18f);
        int bottom = blend(withAlpha(0xFFFFFFFF, 0.045f), withAlpha(ACCENT, 0.08f), 0.22f);
        return gradientGlass(context, radiusDp, top, bottom,
                withAlpha(0xFFFFFFFF, 0.22f), 1.2f);
    }

    public static GradientDrawable accentFill(Context context, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                blend(ACCENT, 0xFFFFFFFF, 0.22f), blend(ACCENT, 0xFF000000, 0.10f)});
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static Drawable pillBackground(Context context, boolean accent) {
        if (accent) {
            return ripple(accentFill(context, 24f), withAlpha(0xFFFFFFFF, 0.35f));
        }
        return ripple(glass(context, 24f, withAlpha(0xFFFFFFFF, 0.085f),
                withAlpha(0xFFFFFFFF, 0.22f), 1.2f), withAlpha(0xFFFFFFFF, 0.16f));
    }

    public static TextView text(Context context, String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    public static TextView button(Context context, String label, boolean accent) {
        TextView button = text(context, label, 14f, accent ? ACCENT_FG : TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dpi(context, 18f), dpi(context, 12f), dpi(context, 18f), dpi(context, 12f));
        button.setBackground(pillBackground(context, accent));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    public static TextView smallButton(Context context, String label, boolean accent) {
        TextView button = text(context, label, 12f, accent ? ACCENT_FG : TEXT, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dpi(context, 10f), dpi(context, 8f), dpi(context, 10f), dpi(context, 8f));
        button.setBackground(accent
                ? ripple(accentFill(context, 14f), withAlpha(0xFFFFFFFF, 0.35f))
                : ripple(glass(context, 14f, withAlpha(0xFFFFFFFF, 0.085f),
                        withAlpha(0xFFFFFFFF, 0.22f), 1.2f), withAlpha(0xFFFFFFFF, 0.16f)));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    public static TextView chip(Context context, String label) {
        TextView chip = text(context, label, 12f, 0xFFE8E8F2, false);
        chip.setPadding(dpi(context, 12f), dpi(context, 7f), dpi(context, 12f), dpi(context, 7f));
        chip.setBackground(ripple(glass(context, 14f, withAlpha(0xFFFFFFFF, 0.08f),
                withAlpha(0xFFFFFFFF, 0.20f), 1.2f), withAlpha(0xFFFFFFFF, 0.15f)));
        chip.setClickable(true);
        return chip;
    }

    public static EditText input(Context context, String hint, boolean singleLine) {
        EditText edit = new EditText(context);
        final Context appContext = context;
        final Drawable idle = glass(context, 14f, withAlpha(0xFFFFFFFF, 0.075f),
                withAlpha(0xFFFFFFFF, 0.22f), 1.2f);
        final Drawable focused = glass(context, 14f, withAlpha(0xFFFFFFFF, 0.09f),
                withAlpha(ACCENT, 0.85f), 1.8f);
        edit.setBackground(idle);
        edit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                v.setBackground(hasFocus ? focused : idle);
            }
        });
        edit.setPadding(dpi(context, 14f), dpi(context, 12f), dpi(context, 14f), dpi(context, 12f));
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        edit.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        edit.setTextColor(TEXT);
        edit.setHintTextColor(0xFF77778A);
        edit.setHint(hint);
        edit.setHighlightColor(withAlpha(ACCENT, 0.35f));
        if (singleLine) edit.setSingleLine(true);
        edit.setSelectAllOnFocus(false);
        return edit;
    }

    /** Slow drifting accent washes behind native tool screens, matching the canvas screens. */
    public static class AuroraBackgroundView extends View {
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader bgShader;
        private Shader accentShader;
        private Shader purpleShader;
        private Shader blueShader;
        private String shaderTheme = null;
        private boolean attached = false;
        private boolean visible = true;

        public AuroraBackgroundView(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        private float dp(float value) {
            return Glass.dp(getContext(), value);
        }

        private Shader glow(int color, float radius) {
            int c0 = Glass.withAlpha(color, 1f);
            int c1 = Glass.withAlpha(color, 0.55f);
            int c2 = Glass.withAlpha(color, 0.16f);
            int c3 = Glass.withAlpha(color, 0f);
            return new RadialGradient(radius, radius, radius, new int[]{c0, c1, c2, c3},
                    new float[]{0f, 0.42f, 0.75f, 1f}, Shader.TileMode.CLAMP);
        }

        private void ensureShaders() {
            if (!Glass.THEME_ID.equals(shaderTheme)) {
                shaderTheme = Glass.THEME_ID;
                bgShader = null;
                accentShader = null;
                purpleShader = null;
                blueShader = null;
            }
            if (bgShader == null) {
                bgShader = new LinearGradient(0, 0, 0, getHeight(),
                        new int[]{Glass.BG_TOP, Glass.BG_MID, Glass.BG_BOTTOM},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            }
            if (accentShader == null) accentShader = glow(Glass.GLOW1, dp(430));
            if (purpleShader == null) purpleShader = glow(Glass.GLOW2, dp(430));
            if (blueShader == null) blueShader = glow(Glass.GLOW3, dp(430));
        }

        private void drawGlow(Canvas canvas, Shader shader, float cx, float cy, float radius, float alpha) {
            if (shader == null) return;
            glowPaint.setShader(shader);
            glowPaint.setAlpha((int) (255 * alpha));
            canvas.save();
            canvas.translate(cx - radius, cy - radius);
            canvas.drawCircle(radius, radius, radius, glowPaint);
            canvas.restore();
            glowPaint.setShader(null);
            glowPaint.setAlpha(255);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (getWidth() <= 0 || getHeight() <= 0) return;
            ensureShaders();
            bgPaint.setShader(bgShader);
            canvas.drawRect(0, 0, getWidth(), getHeight(), bgPaint);
            bgPaint.setShader(null);
            float t = SystemClock.uptimeMillis() / 1000f;
            float r = dp(430);
            drawGlow(canvas, accentShader,
                    dp(70) + (float) Math.sin(t * 0.11f) * dp(30), dp(90) + (float) Math.cos(t * 0.09f) * dp(24),
                    r, 0.22f);
            drawGlow(canvas, purpleShader,
                    getWidth() - dp(50) + (float) Math.cos(t * 0.08f) * dp(26),
                    getHeight() - dp(70) + (float) Math.sin(t * 0.07f) * dp(22), r, 0.15f);
            drawGlow(canvas, blueShader,
                    getWidth() * 0.55f + (float) Math.sin(t * 0.06f) * dp(24), dp(40), r, 0.09f);
            if (attached && visible) postInvalidateDelayed(50);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            bgShader = null;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attached = true;
            invalidate();
        }

        @Override
        protected void onDetachedFromWindow() {
            attached = false;
            super.onDetachedFromWindow();
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            visible = visibility == VISIBLE;
            if (visible) invalidate();
        }
    }
}
