package com.seotda.godhand.game;

import java.util.Locale;

/** 금액 표시 도우미. */
public final class Money {

    private Money() {
    }

    public static String format(long amount) {
        return String.format(Locale.US, "%,d", amount);
    }

    public static String won(long amount) {
        return format(amount) + "원";
    }
}
