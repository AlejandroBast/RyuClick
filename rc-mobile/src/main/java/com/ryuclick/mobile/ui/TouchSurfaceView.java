package com.ryuclick.mobile.ui;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Bitmap;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import com.ryuclick.mobile.R;
import com.ryuclick.mobile.gestures.GestureRecognizer;

/**
 * Superficie táctil del diseño: borde neón con brillo, esquinas, rejilla de puntos y dragón de
 * marca de agua. Entrega los toques al {@link GestureRecognizer}.
 */
public final class TouchSurfaceView extends View {

    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint corners = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint watermark = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Rect dragonSrc = new Rect();
    private final RectF dragonDst = new RectF();
    private final Bitmap dragon;
    private final float dp;

    private GestureRecognizer recognizer;
    private boolean connected;

    public TouchSurfaceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        dp = getResources().getDisplayMetrics().density;
        int primary = context.getColor(R.color.primary);

        // El brillo con BlurMaskFilter necesita dibujo por software en esta vista.
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeWidth(6 * dp);
        glow.setColor(primary);
        glow.setMaskFilter(new BlurMaskFilter(10 * dp, BlurMaskFilter.Blur.NORMAL));
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(2 * dp);
        border.setColor(primary);
        fill.setColor(context.getColor(R.color.surface_dark));
        dots.setColor(0x1FFFFFFF);
        corners.setStyle(Paint.Style.STROKE);
        corners.setStrokeWidth(3 * dp);
        corners.setStrokeCap(Paint.Cap.ROUND);
        corners.setColor(context.getColor(R.color.primary_hover));
        watermark.setAlpha(46);
        text.setColor(context.getColor(R.color.text));
        text.setTextSize(20 * dp);
        text.setFakeBoldText(true);
        text.setTextAlign(Paint.Align.CENTER);
        subText.setColor(context.getColor(R.color.text_muted));
        subText.setTextSize(14 * dp);
        subText.setTextAlign(Paint.Align.CENTER);
        dragon = BitmapFactory.decodeResource(getResources(), R.drawable.dragon_watermark);
        dragonSrc.set(0, 0, dragon.getWidth(), dragon.getHeight());
        setFocusable(false);
    }

    public void setRecognizer(GestureRecognizer recognizer) {
        this.recognizer = recognizer;
    }

    /** Sin sesión se muestra un aviso y no se emiten gestos (CU-04). */
    public void setConnected(boolean connected) {
        this.connected = connected;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float inset = 8 * dp;
        float radius = 22 * dp;
        box.set(inset, inset, getWidth() - inset, getHeight() - inset);

        canvas.drawRoundRect(box, radius, radius, fill);
        canvas.drawRoundRect(box, radius, radius, glow);
        canvas.drawRoundRect(box, radius, radius, border);

        float step = 22 * dp;
        float r = 1.1f * dp;
        for (float y = box.top + step; y < box.bottom - step / 2; y += step) {
            for (float x = box.left + step; x < box.right - step / 2; x += step) {
                canvas.drawCircle(x, y, r, dots);
            }
        }

        float w = box.width() * 0.62f;
        float h = w * dragon.getHeight() / dragon.getWidth();
        float cx = box.centerX();
        float cy = box.centerY();
        dragonDst.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
        canvas.drawBitmap(dragon, dragonSrc, dragonDst, watermark);

        float c = 18 * dp;
        float arm = 22 * dp;
        float l = box.left + c;
        float t = box.top + c;
        float rr = box.right - c;
        float b = box.bottom - c;
        canvas.drawLine(l, t, l + arm, t, corners);
        canvas.drawLine(l, t, l, t + arm, corners);
        canvas.drawLine(rr, t, rr - arm, t, corners);
        canvas.drawLine(rr, t, rr, t + arm, corners);
        canvas.drawLine(l, b, l + arm, b, corners);
        canvas.drawLine(l, b, l, b - arm, corners);
        canvas.drawLine(rr, b, rr - arm, b, corners);
        canvas.drawLine(rr, b, rr, b - arm, corners);

        if (!connected) {
            canvas.drawText(getContext().getString(R.string.not_connected), cx, cy - 4 * dp, text);
            canvas.drawText(getContext().getString(R.string.not_connected_hint), cx, cy + 22 * dp, subText);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (recognizer == null || !connected) {
            return true;
        }
        long t = e.getEventTime();
        int action = e.getActionMasked();
        int index = e.getActionIndex();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                // Sin esto Android agrupa los toques por fotograma (60 Hz); así llegan al ritmo del
                // sensor táctil (120-240 Hz) y el cursor se mueve con pasos más finos.
                requestUnbufferedDispatch(e);
                recognizer.pointerDown(e.getPointerId(index), e.getX(index), e.getY(index), t);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                recognizer.pointerDown(e.getPointerId(index), e.getX(index), e.getY(index), t);
                break;
            case MotionEvent.ACTION_MOVE:
                // Primero el historial para no perder movimiento entre fotogramas.
                for (int h = 0; h < e.getHistorySize(); h++) {
                    for (int p = 0; p < e.getPointerCount(); p++) {
                        recognizer.pointerMove(e.getPointerId(p), e.getHistoricalX(p, h), e.getHistoricalY(p, h),
                                e.getHistoricalEventTime(h));
                    }
                }
                for (int p = 0; p < e.getPointerCount(); p++) {
                    recognizer.pointerMove(e.getPointerId(p), e.getX(p), e.getY(p), t);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                recognizer.pointerUp(e.getPointerId(index), t);
                break;
            case MotionEvent.ACTION_CANCEL:
                recognizer.cancel();
                break;
            default:
                break;
        }
        return true;
    }
}
