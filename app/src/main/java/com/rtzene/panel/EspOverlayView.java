package com.rtzene.panel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

public class EspOverlayView extends View {

    public volatile int aimFovRadius = 120;
    public volatile boolean showFov = true;
    private final Paint fovPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public EspOverlayView(Context context) {
        super(context);
        fovPaint.setColor(Color.parseColor("#CC00F0FF"));
        fovPaint.setStyle(Paint.Style.STROKE);
        fovPaint.setStrokeWidth(2.5f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (showFov && aimFovRadius > 0) {
            canvas.drawCircle(getWidth() / 2f, getHeight() / 2f, aimFovRadius, fovPaint);
        }
    }
}
