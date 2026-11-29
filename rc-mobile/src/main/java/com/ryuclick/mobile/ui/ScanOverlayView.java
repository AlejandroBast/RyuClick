package com.ryuclick.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import com.ryuclick.mobile.R;

/** Oscurece la cámara fuera del recuadro de lectura y dibuja las esquinas neón. */
public final class ScanOverlayView extends View {

    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corners = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF();
    private final Path hole = new Path();
    private final float dp;

    public ScanOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        shade.setColor(0xB30D0A12);
        corners.setStyle(Paint.Style.STROKE);
        corners.setStrokeWidth(4 * dp);
        corners.setStrokeCap(Paint.Cap.ROUND);
        corners.setColor(context.getColor(R.color.primary));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight()) * 0.68f;
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        frame.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2);

        hole.reset();
        hole.setFillType(Path.FillType.EVEN_ODD);
        hole.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        hole.addRoundRect(frame, 18 * dp, 18 * dp, Path.Direction.CW);
        canvas.drawPath(hole, shade);

        float arm = 34 * dp;
        float l = frame.left;
        float t = frame.top;
        float r = frame.right;
        float b = frame.bottom;
        canvas.drawLine(l, t, l + arm, t, corners);
        canvas.drawLine(l, t, l, t + arm, corners);
        canvas.drawLine(r, t, r - arm, t, corners);
        canvas.drawLine(r, t, r, t + arm, corners);
        canvas.drawLine(l, b, l + arm, b, corners);
        canvas.drawLine(l, b, l, b - arm, corners);
        canvas.drawLine(r, b, r - arm, b, corners);
        canvas.drawLine(r, b, r, b - arm, corners);
    }
}
