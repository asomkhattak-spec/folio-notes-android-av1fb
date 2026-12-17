package dev.folio.notes;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Glass palette picker: 30 tinted backdrops, glows, and accent colors applied live. */
public class ThemesActivity extends Activity {
    private ScrollView scroll;
    private LinearLayout content;
    private String selectedId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Glass.applyTheme(this);
        Glass.styleWindow(this);
        selectedId = FolioTheme.currentId(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new Glass.AuroraBackgroundView(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 18f);
        content.setPadding(pad, Glass.dpi(this, 14f), pad, Glass.dpi(this, 26f));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        render();
    }

    private void render() {
        final int previousScroll = scroll.getScrollY();
        content.removeAllViews();
        content.addView(buildTopBar());

        LinearLayout hintCard = new LinearLayout(this);
        hintCard.setOrientation(LinearLayout.VERTICAL);
        hintCard.setBackground(Glass.cardBackground(this, 18f));
        int hp = Glass.dpi(this, 12f);
        hintCard.setPadding(hp, hp, hp, hp);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.bottomMargin = Glass.dpi(this, 14f);
        hintCard.setLayoutParams(hintParams);
        TextView hint = Glass.text(this,
                "30 glass palettes. Tap any card to recolor the notes canvas, dock, agent, vault, browser, and OTA screen instantly. Your notes keep their tints.",
                12.5f, Glass.MUTED, false);
        hint.setLineSpacing(0f, 1.2f);
        hintCard.addView(hint);
        content.addView(hintCard);

        LinearLayout row = null;
        for (int i = 0; i < FolioTheme.THEMES.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.bottomMargin = Glass.dpi(this, 12f);
                row.setLayoutParams(rowParams);
                content.addView(row);
            }
            final FolioTheme theme = FolioTheme.THEMES[i];
            View card = buildThemeCard(theme);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 0) cardParams.rightMargin = Glass.dpi(this, 6f);
            else cardParams.leftMargin = Glass.dpi(this, 6f);
            row.addView(card, cardParams);
            if (i % 2 == 1) row = null;
        }
        scroll.post(new Runnable() {
            @Override public void run() { scroll.scrollTo(0, previousScroll); }
        });
    }

    private View buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barParams.bottomMargin = Glass.dpi(this, 18f);
        bar.setLayoutParams(barParams);

        TextView back = Glass.text(this, "‹", 28f, Glass.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Glass.ripple(Glass.circle(this, Glass.withAlpha(0xFFFFFFFF, 0.06f),
                Glass.withAlpha(0xFFFFFFFF, 0.12f), 1f), Glass.withAlpha(0xFFFFFFFF, 0.16f)));
        int size = Glass.dpi(this, 40f);
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(size, size);
        backParams.rightMargin = Glass.dpi(this, 12f);
        bar.addView(back, backParams);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = Glass.text(this, "Themes", 25f, Glass.TEXT, true);
        title.setLetterSpacing(-0.01f);
        titles.addView(title);
        TextView sub = Glass.text(this,
                FolioTheme.THEMES.length + " glass palettes · " + Glass.THEME_NAME, 12f, Glass.MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = Glass.dpi(this, 4f);
        titles.addView(sub, subParams);
        bar.addView(titles, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return bar;
    }

    private View buildThemeCard(final FolioTheme theme) {
        final boolean selected = theme.id.equals(selectedId);
        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = Glass.dpi(this, 8f);
        card.setPadding(pad, pad, pad, Glass.dpi(this, 10f));
        card.setBackground(Glass.ripple(
                Glass.glass(this, 22f, Glass.withAlpha(0xFFFFFFFF, selected ? 0.085f : 0.045f),
                        selected ? theme.accent : Glass.withAlpha(0xFFFFFFFF, 0.11f),
                        selected ? 2f : 1f),
                Glass.withAlpha(theme.accent, 0.25f)));
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { selectTheme(theme); }
        });

        ThemePreviewView preview = new ThemePreviewView(this, theme);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Glass.dpi(this, 112f));
        card.addView(preview, previewParams);

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin = Glass.dpi(this, 9f);
        footerParams.leftMargin = Glass.dpi(this, 3f);
        footerParams.rightMargin = Glass.dpi(this, 3f);
        card.addView(footer, footerParams);

        TextView name = Glass.text(this, theme.name, 13f, Glass.TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        footer.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView check = Glass.text(this, selected ? "✓" : "Aa", selected ? 14f : 12f,
                selected ? theme.accent : Glass.DIM, true);
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        checkParams.leftMargin = Glass.dpi(this, 6f);
        footer.addView(check, checkParams);

        // Tiny swatch row showing the backdrop glow colors.
        LinearLayout swatches = new LinearLayout(this);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams swParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swParams.topMargin = Glass.dpi(this, 8f);
        swParams.leftMargin = Glass.dpi(this, 3f);
        card.addView(swatches, swParams);
        int[] colors = {theme.accent, theme.glow2, theme.glow3};
        for (int i = 0; i < colors.length; i++) {
            TextView dot = new TextView(this);
            dot.setBackground(Glass.circle(this, colors[i], Glass.withAlpha(0xFFFFFFFF, 0.25f), 0.5f));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                    Glass.dpi(this, 10f), Glass.dpi(this, 10f));
            if (i > 0) dotParams.leftMargin = Glass.dpi(this, 5f);
            swatches.addView(dot, dotParams);
        }
        return card;
    }

    private void selectTheme(FolioTheme theme) {
        if (theme.id.equals(selectedId)) return;
        selectedId = theme.id;
        FolioTheme.setCurrent(this, selectedId);
        Glass.applyTheme(this);
        Glass.styleWindow(this);
        render();
        Toast.makeText(this, "Theme · " + theme.name, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String current = FolioTheme.currentId(this);
        if (!current.equals(selectedId)) {
            selectedId = current;
            Glass.applyTheme(this);
            Glass.styleWindow(this);
            render();
        }
    }

    /** Miniature glass preview of one palette, drawn directly on a canvas. */
    private static class ThemePreviewView extends View {
        private final FolioTheme theme;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF rect = new RectF();
        private float density;

        ThemePreviewView(Context context, FolioTheme theme) {
            super(context);
            this.theme = theme;
            density = context.getResources().getDisplayMetrics().density;
        }

        private float dp(float value) {
            return value * density;
        }

        private void drawGlow(Canvas canvas, int color, float cx, float cy, float radius, float alpha) {
            int c0 = Glass.withAlpha(color, alpha);
            int c1 = Glass.withAlpha(color, alpha * 0.45f);
            int c2 = Glass.withAlpha(color, 0f);
            glow.setShader(new RadialGradient(cx, cy, radius, new int[]{c0, c1, c2},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, glow);
            glow.setShader(null);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float radius = dp(16);
            canvas.save();
            clip.reset();
            clip.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
            canvas.clipPath(clip);

            // Backdrop gradient.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{theme.bgTop, theme.bgMid, theme.bgBottom},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            // Three theme glows.
            drawGlow(canvas, theme.glow1, w * 0.16f, h * 0.18f, w * 0.62f, 0.62f);
            drawGlow(canvas, theme.glow2, w * 0.94f, h * 0.92f, w * 0.60f, 0.52f);
            drawGlow(canvas, theme.glow3, w * 0.68f, h * 0.02f, w * 0.46f, 0.42f);

            // Frosted note card.
            rect.set(w * 0.10f, h * 0.18f, w * 0.68f, h * 0.58f);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.11f));
            canvas.drawRoundRect(rect, dp(10), dp(10), paint);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, dp(0.8f)));
            stroke.setColor(Glass.withAlpha(0xFFFFFFFF, 0.20f));
            canvas.drawRoundRect(rect, dp(10), dp(10), stroke);

            // Accent title bar and text lines inside the glass.
            paint.setColor(theme.accent);
            canvas.drawRoundRect(w * 0.16f, h * 0.27f, w * 0.42f, h * 0.31f, dp(2), dp(2), paint);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.28f));
            canvas.drawRoundRect(w * 0.16f, h * 0.38f, w * 0.60f, h * 0.415f, dp(1.5f), dp(1.5f), paint);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.16f));
            canvas.drawRoundRect(w * 0.16f, h * 0.455f, w * 0.50f, h * 0.49f, dp(1.5f), dp(1.5f), paint);

            // Floating accent circle with glow.
            float cx = w * 0.79f;
            float cy = h * 0.68f;
            drawGlow(canvas, theme.accent, cx, cy, w * 0.26f, 0.5f);
            paint.setColor(theme.accent);
            canvas.drawCircle(cx, cy, dp(11), paint);
            paint.setColor(Glass.withAlpha(theme.accentFg, 0.85f));
            canvas.drawCircle(cx, cy, dp(3.5f), paint);

            // Mini "Aa" glyph to hint at accent typography.
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.accent);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(dp(13));
            canvas.drawText("Aa", w * 0.10f, h * 0.86f, paint);

            // Bottom specular hairline.
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.14f));
            canvas.drawRect(0, 0, w, Math.max(1f, dp(0.8f)), paint);
            canvas.restore();

            // Glass edge stroke is drawn outside the clip so it stays crisp.
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(Math.max(1f, dp(1f)));
            stroke.setColor(Glass.withAlpha(0xFFFFFFFF, 0.13f));
            rect.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f));
            canvas.drawRoundRect(rect, radius, radius, stroke);
        }
    }
}
