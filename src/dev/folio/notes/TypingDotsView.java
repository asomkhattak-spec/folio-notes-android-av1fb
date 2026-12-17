package dev.folio.notes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Three bouncing accent dots shown while the agent is thinking. */
public class TypingDotsView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private boolean animating = false;

    public TypingDotsView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        paint.setColor(Glass.ACCENT);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float radius = 2.6f * density;
        float gap = 5.2f * density;
        long now = SystemClock.uptimeMillis();
        float t = now / 1000f;
        paint.setColor(Glass.ACCENT);
        for (int i = 0; i < 3; i++) {
            float phase = (float) ((t * 2.6f + i * 0.22f) % 1.0);
            float bounce = (float) Math.sin(phase * Math.PI);
            float cx = w / 2f + (i - 1) * gap;
            float cy = h / 2f + 3.2f * density - bounce * 5.5f * density;
            paint.setAlpha((int) (110 + 145 * bounce));
            canvas.drawCircle(cx, cy, radius, paint);
        }
        if (animating) postInvalidateOnAnimation();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        animating = true;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        animating = visibility == VISIBLE;
        if (animating) invalidate();
    }
}
