package com.seotda.godhand.ui.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.CardType;

/** 화투 카드 한 장을 직접 그리는 뷰. 뒷면/앞면/빈 자리/흐림/강조 상태를 가진다. */
public class CardView extends View {

    private static final String[] MONTH_NAMES = {
            "", "송학", "매조", "벚꽃", "흑싸리", "난초", "모란", "홍싸리", "공산", "국진", "단풍"};
    private static final int[] MONTH_COLORS = {
            0, 0xFF2E7D32, 0xFFC2185B, 0xFFE91E63, 0xFF37474F, 0xFF6A1B9A,
            0xFFAD1457, 0xFFB71C1C, 0xFF1A237E, 0xFFF9A825, 0xFFE65100};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clip = new Path();
    private final float density;

    private Card card;
    private boolean faceUp;
    private boolean dimmed;
    private boolean highlighted;

    public CardView(Context context) {
        this(context, null);
    }

    public CardView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public CardView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        density = context.getResources().getDisplayMetrics().density;
    }

    public void setCard(Card card, boolean faceUp) {
        this.card = card;
        this.faceUp = faceUp;
        invalidate();
    }

    public void clearCard() {
        this.card = null;
        this.faceUp = false;
        this.dimmed = false;
        this.highlighted = false;
        setScaleX(1f);
        setScaleY(1f);
        setAlpha(1f);
        invalidate();
    }

    public void setDimmed(boolean dimmed) {
        this.dimmed = dimmed;
        invalidate();
    }

    public void setHighlighted(boolean highlighted) {
        this.highlighted = highlighted;
        invalidate();
    }

    /** 카드를 뒤집어 앞면으로 보여 준다. */
    public void flipTo(final Card newCard) {
        animate().cancel();
        animate().scaleX(0f).setDuration(120).withEndAction(new Runnable() {
            @Override
            public void run() {
                setCard(newCard, true);
                animate().scaleX(1f).setDuration(120).start();
            }
        }).start();
    }

    /** 카드를 받는 연출. */
    public void popIn() {
        animate().cancel();
        setAlpha(0f);
        setScaleX(0.6f);
        setScaleY(0.6f);
        animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = resolveSize((int) (40 * density), widthMeasureSpec);
        int h = resolveSize((int) (60 * density), heightMeasureSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float radius = w * 0.12f;
        float inset = Math.max(1f, w * 0.02f);
        rect.set(inset, inset, w - inset, h - inset);

        if (card == null) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density);
            paint.setColor(0x33D4AF37);
            canvas.drawRoundRect(rect, radius, radius, paint);
            return;
        }

        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        if (faceUp) {
            drawFace(canvas, w, h);
        } else {
            drawBack(canvas, w, h);
        }
        if (dimmed) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xAA000000);
            canvas.drawRect(0, 0, w, h, paint);
        }
        canvas.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(highlighted ? 3 * density : 1.5f * density);
        paint.setColor(highlighted ? 0xFFFFE27A : 0xFFD4AF37);
        canvas.drawRoundRect(rect, radius, radius, paint);
    }

    private void drawBack(Canvas canvas, float w, float h) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF5B0E13);
        canvas.drawRect(0, 0, w, h, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, density * 0.8f));
        paint.setColor(0x55D4AF37);
        float step = Math.max(6f * density, w / 4f);
        for (float x = -h; x < w + h; x += step) {
            canvas.drawLine(x, 0, x + h, h, paint);
            canvas.drawLine(x + h, 0, x, h, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF8B1A20);
        float cx = w / 2f;
        float cy = h / 2f;
        float r = w * 0.28f;
        Path diamond = new Path();
        diamond.moveTo(cx, cy - r * 1.3f);
        diamond.lineTo(cx + r, cy);
        diamond.lineTo(cx, cy + r * 1.3f);
        diamond.lineTo(cx - r, cy);
        diamond.close();
        canvas.drawPath(diamond, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFD4AF37);
        canvas.drawPath(diamond, paint);
    }

    private void drawFace(Canvas canvas, float w, float h) {
        CardType type = card.getType();
        int month = card.getMonth();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFF5EEDC);
        canvas.drawRect(0, 0, w, h, paint);

        int bandColor;
        String typeLabel;
        int bandTextColor;
        switch (type) {
            case GWANG:
                bandColor = 0xFFD4AF37;
                typeLabel = "光";
                bandTextColor = 0xFF1A1200;
                break;
            case YEOL:
                bandColor = 0xFF1565C0;
                typeLabel = "열끗";
                bandTextColor = 0xFFFFFFFF;
                break;
            default:
                bandColor = 0xFFB71C1C;
                typeLabel = "띠";
                bandTextColor = 0xFFFFFFFF;
                break;
        }
        float bandH = h * 0.26f;
        paint.setColor(bandColor);
        canvas.drawRect(0, 0, w, bandH, paint);

        boolean big = w > 40 * density;
        boolean medium = w > 28 * density;
        if (medium) {
            drawCentered(canvas, typeLabel, w / 2f, bandH / 2f, w * (big ? 0.2f : 0.26f),
                    bandTextColor, true);
        }

        float digitCenterY = big ? h * 0.52f : h * 0.62f;
        drawCentered(canvas, String.valueOf(month), w / 2f, digitCenterY, w * 0.5f,
                0xFF1B1B1B, true);

        if (big) {
            drawCentered(canvas, MONTH_NAMES[month], w / 2f, h * 0.84f, w * 0.17f,
                    MONTH_COLORS[month], true);
        }
    }

    private void drawCentered(Canvas canvas, String text, float cx, float cy, float size,
                              int color, boolean bold) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        paint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float baseline = cy - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(text, cx, baseline, paint);
        paint.setFakeBoldText(false);
    }
}
