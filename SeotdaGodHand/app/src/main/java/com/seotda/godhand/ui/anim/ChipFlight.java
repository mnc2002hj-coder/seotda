package com.seotda.godhand.ui.anim;

import android.view.View;
import android.widget.FrameLayout;

import com.seotda.godhand.ui.view.ChipStackView;

/** 칩이 한 뷰에서 다른 뷰로 날아가는 연출(베팅은 판돈으로, 승리는 판돈에서 승자로). */
public final class ChipFlight {

    private ChipFlight() {
    }

    public static void fly(final FrameLayout root, View from, View to, long amount,
                           long delayMs, final Runnable onEnd) {
        float d = root.getResources().getDisplayMetrics().density;
        int size = (int) (30 * d);

        final ChipStackView chip = new ChipStackView(root.getContext());
        chip.setAmount(Math.max(1000L, Math.min(amount, 50000L)));
        root.addView(chip, new FrameLayout.LayoutParams(size, size));

        int[] rootLoc = new int[2];
        int[] fromLoc = new int[2];
        int[] toLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        from.getLocationInWindow(fromLoc);
        to.getLocationInWindow(toLoc);

        float startX = fromLoc[0] - rootLoc[0] + from.getWidth() / 2f - size / 2f;
        float startY = fromLoc[1] - rootLoc[1] + from.getHeight() / 2f - size / 2f;
        float endX = toLoc[0] - rootLoc[0] + to.getWidth() / 2f - size / 2f;
        float endY = toLoc[1] - rootLoc[1] + to.getHeight() / 2f - size / 2f;

        chip.setX(startX);
        chip.setY(startY);
        chip.setAlpha(0f);
        chip.animate()
                .alpha(1f)
                .x(endX)
                .y(endY)
                .setStartDelay(delayMs)
                .setDuration(450)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        root.removeView(chip);
                        if (onEnd != null) onEnd.run();
                    }
                })
                .start();
    }
}
