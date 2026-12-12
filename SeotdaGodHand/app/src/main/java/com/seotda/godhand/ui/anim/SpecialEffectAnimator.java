package com.seotda.godhand.ui.anim;

import android.animation.ObjectAnimator;
import android.graphics.Color;
import android.view.View;
import android.widget.TextView;

/** 특수 족보/승리 연출: 화면 가운데 큰 글자가 튀어나오고, 광땡은 화면이 흔들린다. */
public class SpecialEffectAnimator {

    private final View shakeTarget;
    private final TextView banner;

    public SpecialEffectAnimator(View shakeTarget, TextView banner) {
        this.shakeTarget = shakeTarget;
        this.banner = banner;
    }

    /** 공개 단계의 animationKey 에 맞는 연출. 연출이 없는 키면 false. */
    public boolean playForKey(String key, String label) {
        switch (key) {
            case "GWANGDDANG":
                show(label + "!", 0xFFFFD54F, 1100);
                shake();
                return true;
            case "JANGDDANG":
                show("장땡!", 0xFFFFB300, 1000);
                return true;
            case "CATCH_DDANG":
                show("땡잡이!", 0xFF7CFC9A, 1100);
                return true;
            case "REPLAY":
                show("재경기?", 0xFFFF7A7A, 1100);
                return true;
            case "ESCAPE":
                show("탈출!", 0xFF80D8FF, 1100);
                return true;
            default:
                return false;
        }
    }

    public void playWin(String text) {
        show(text, 0xFFFFE27A, 1300);
    }

    public void playText(String text, int color) {
        show(text, color, 1000);
    }

    private void show(String text, int color, final long holdMs) {
        banner.animate().cancel();
        banner.setText(text);
        banner.setTextColor(color);
        banner.setShadowLayer(18f, 0f, 0f, Color.BLACK);
        banner.setVisibility(View.VISIBLE);
        banner.setAlpha(0f);
        banner.setScaleX(0.3f);
        banner.setScaleY(0.3f);
        banner.animate()
                .alpha(1f)
                .scaleX(1.15f)
                .scaleY(1.15f)
                .setStartDelay(0)
                .setDuration(280)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        banner.animate()
                                .scaleX(1f)
                                .scaleY(1f)
                                .setStartDelay(0)
                                .setDuration(120)
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        banner.animate()
                                                .alpha(0f)
                                                .setStartDelay(holdMs)
                                                .setDuration(350)
                                                .withEndAction(new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        banner.setVisibility(View.GONE);
                                                    }
                                                })
                                                .start();
                                    }
                                })
                                .start();
                    }
                })
                .start();
    }

    private void shake() {
        ObjectAnimator a = ObjectAnimator.ofFloat(shakeTarget, "translationX",
                0f, -18f, 18f, -12f, 12f, -6f, 6f, 0f);
        a.setDuration(450);
        a.start();
    }
}
