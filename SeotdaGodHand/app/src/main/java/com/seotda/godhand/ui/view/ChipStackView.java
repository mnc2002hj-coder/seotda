package com.seotda.godhand.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.seotda.godhand.betting.ChipCalculator;

import java.util.List;

/** 금액을 카지노 칩 더미로 그려 주는 뷰. */
public class ChipStackView extends View {

    private static final int MAX_CHIPS_PER_STACK = 6;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float density;
    private long amount;

    public ChipStackView(Context context) {
        this(context, null);
    }

    public ChipStackView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ChipStackView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = context.getResources().getDisplayMetrics().density;
    }

    public void setAmount(long amount) {
        if (this.amount == amount) return;
        this.amount = amount;
        invalidate();
    }

    public long getAmount() {
        return amount;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = resolveSize((int) (60 * density), widthMeasureSpec);
        int h = resolveSize((int) (30 * density), heightMeasureSpec);
        setMeasuredDimension(w, h);
    }

    private static int colorOf(long denom) {
        if (denom >= 500000L) return 0xFF6A1B9A;
        if (denom >= 100000L) return 0xFF212121;
        if (denom >= 50000L) return 0xFF2E7D32;
        if (denom >= 10000L) return 0xFF1565C0;
        if (denom >= 5000L) return 0xFFC62828;
        return 0xFFE8E8E8;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (amount < 1000) return;
        List<long[]> stacks = ChipCalculator.breakdown(amount);
        int n = stacks.size();
        if (n == 0) return;

        float w = getWidth();
        float h = getHeight();
        float cw = Math.min(w / n - 2 * density, h * 0.8f);
        if (cw < 6 * density) cw = Math.min(6 * density, w / n);
        float ellH = cw * 0.45f;
        float thickness = Math.max(1.5f * density, (h - ellH - 2 * density) / MAX_CHIPS_PER_STACK);
        float totalW = n * cw + (n - 1) * 2 * density;
        float startX = (w - totalW) / 2f;
        float bottom = h - 1 * density;

        for (int s = 0; s < n; s++) {
            long denom = stacks.get(s)[0];
            int count = (int) Math.min(stacks.get(s)[1], MAX_CHIPS_PER_STACK);
            float left = startX + s * (cw + 2 * density);
            int color = colorOf(denom);
            for (int i = 0; i < count; i++) {
                float top = bottom - ellH - i * thickness;
                oval.set(left, top, left + cw, top + ellH);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(color);
                canvas.drawOval(oval, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, density * 0.8f));
                paint.setColor(denom >= 100000L ? 0xFFD4AF37 : 0xFFFFFFFF);
                canvas.drawOval(oval, paint);
                if (i == count - 1) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(0x88FFFFFF);
                    float pad = cw * 0.2f;
                    oval.set(left + pad, top + ellH * 0.2f, left + cw - pad, top + ellH * 0.8f);
                    canvas.drawOval(oval, paint);
                }
            }
        }
    }
}
