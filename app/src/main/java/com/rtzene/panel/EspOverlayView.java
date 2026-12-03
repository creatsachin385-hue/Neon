package com.rtzene.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public class EspOverlayView extends View {

    public volatile int aimFovRadius = 120;
    public volatile boolean showFov = true;
    public volatile boolean showCrosshair = true;

    private final Paint fovPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public EspOverlayView(Context context) {
        super(context);
        fovPaint.setColor(Color.parseColor("#CC00F0FF"));
        fovPaint.setStyle(Paint.Style.STROKE);
        fovPaint.setStrokeWidth(2.5f);

        crossPaint.setColor(Color.parseColor("#FF1E2D"));
        crossPaint.setStyle(Paint.Style.STROKE);
        crossPaint.setStrokeWidth(4f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        if (showFov && aimFovRadius > 0) {
            canvas.drawCircle(cx, cy, aimFovRadius, fovPaint);
        }

        if (showCrosshair) {
            float size = 22f;
            canvas.drawLine(cx - size, cy, cx + size, cy, crossPaint);
            canvas.drawLine(cx, cy - size, cx, cy + size, crossPaint);
        }
    }
}
