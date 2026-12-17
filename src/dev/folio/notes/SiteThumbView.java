package dev.folio.notes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Miniature stylized website thumbnail for agent website tool cards. */
public class SiteThumbView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float density;
    private final int accent;
    private final int accentFg;
    private final String title;

    public SiteThumbView(Context context, String title, int accent, int accentFg) {
        super(context);
        this.density = context.getResources().getDisplayMetrics().density;
        this.title = title == null ? "Website" : title;
        this.accent = accent;
        this.accentFg = accentFg;
    }

    private float dp(float v) { return v * density; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = dp(14);
        canvas.save();
        clip.reset();
        clip.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        canvas.clipPath(clip);

        // Page backdrop
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{Glass.BG_TOP, Glass.BG_MID, Glass.BG_BOTTOM}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // Mini browser chrome bar
        paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.07f));
        canvas.drawRect(0, 0, w, dp(22), paint);
        int[] dots = {0xFFFF5F57, 0xFFFFBD2E, 0xFF28C840};
        for (int i = 0; i < 3; i++) {
            paint.setColor(dots[i]);
            canvas.drawCircle(dp(12 + i * 9), dp(11), dp(2.4f), paint);
        }
        paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.08f));
        rect.set(dp(46), dp(5.5f), w - dp(14), dp(16.5f));
        canvas.drawRoundRect(rect, dp(5), dp(5), paint);
        paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.30f));
        paint.setTextSize(dp(7.5f));
        paint.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL));
        canvas.drawText("preview · " + title, dp(51), dp(13), paint);

        // Hero section with accent gradient
        paint.setShader(new LinearGradient(dp(18), dp(34), w * 0.72f, dp(76),
                new int[]{Glass.withAlpha(accent, 0.36f), Glass.withAlpha(accent, 0.04f)}, null, Shader.TileMode.CLAMP));
        rect.set(dp(18), dp(32), w - dp(18), dp(76));
        canvas.drawRoundRect(rect, dp(10), dp(10), paint);
        paint.setShader(null);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, dp(0.8f)));
        stroke.setColor(Glass.withAlpha(0xFFFFFFFF, 0.13f));
        canvas.drawRoundRect(rect, dp(10), dp(10), stroke);

        // Hero title bars + accent pill
        paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.88f));
        canvas.drawRoundRect(dp(28), dp(43), dp(28) + Math.min(w * 0.38f, dp(120)), dp(48.5f), dp(3), dp(3), paint);
        paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.36f));
        canvas.drawRoundRect(dp(28), dp(54), dp(28) + Math.min(w * 0.30f, dp(96)), dp(57.5f), dp(2), dp(2), paint);
        paint.setColor(accent);
        canvas.drawRoundRect(dp(28), dp(63), dp(28) + dp(34), dp(70), dp(4), dp(4), paint);
        paint.setColor(accentFg);
        canvas.drawRoundRect(dp(34), dp(65.4f), dp(34) + dp(22), dp(67.8f), dp(1.2f), dp(1.2f), paint);

        // Three little feature cards
        float cardTop = dp(85);
        float gap = dp(7);
        float cardW = (w - dp(36) - gap * 2) / 3f;
        float cardH = Math.max(dp(18), h - cardTop - dp(12));
        for (int i = 0; i < 3; i++) {
            float left = dp(18) + i * (cardW + gap);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.065f));
            rect.set(left, cardTop, left + cardW, cardTop + cardH);
            canvas.drawRoundRect(rect, dp(8), dp(8), paint);
            paint.setColor(withAlphaIf(accent, 0.7f));
            canvas.drawCircle(left + dp(9), cardTop + dp(11), dp(3.4f), paint);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.24f));
            canvas.drawRoundRect(left + dp(6), cardTop + dp(19), left + cardW - dp(8), cardTop + dp(21.6f), dp(1.5f), dp(1.5f), paint);
            paint.setColor(Glass.withAlpha(0xFFFFFFFF, 0.13f));
            canvas.drawRoundRect(left + dp(6), cardTop + dp(25), left + cardW * 0.62f, cardTop + dp(27.2f), dp(1.4f), dp(1.4f), paint);
        }
        canvas.restore();

        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, dp(1)));
        stroke.setColor(Glass.withAlpha(0xFFFFFFFF, 0.14f));
        rect.set(dp(0.5f), dp(0.5f), w - dp(0.5f), h - dp(0.5f));
        canvas.drawRoundRect(rect, r, r, stroke);
    }

    private int withAlphaIf(int color, float a) {
        return Glass.withAlpha(color, a);
    }
}
