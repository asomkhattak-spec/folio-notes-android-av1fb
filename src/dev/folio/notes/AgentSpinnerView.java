package dev.folio.notes;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Smooth rotating accent arc used on running tool cards and busy states. */
public class AgentSpinnerView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float density;
    private boolean animating = false;

    public AgentSpinnerView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.1f * density);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(2.0f * density);
        track.setColor(Glass.withAlpha(Glass.ACCENT, 0.18f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float inset = 3f * density;
        rect.set(inset, inset, w - inset, h - inset);
        paint.setColor(Glass.ACCENT);
        canvas.drawOval(rect, track);
        float sweep = 100f + 35f * (float) Math.sin(SystemClock.uptimeMillis() / 420.0);
        float start = (SystemClock.uptimeMillis() / 7.0f) % 360f;
        canvas.drawArc(rect, start, sweep, false, paint);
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
