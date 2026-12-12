package com.seotda.godhand.rules;

import com.seotda.godhand.model.Card;

/**
 * 카드 2장의 일반 족보 판정. 순수 Java, Android 의존성 없음.
 * 특수 규칙(탈출, 구사, 땡잡이, 세륙)은 SpecialRuleEngine 이 이 결과 위에 덮어쓴다.
 *
 * 점수표: 38광땡 220 > 18광땡 210 > 13광땡 200 > 땡(101~110)
 *        > 알리 60 > 독사 50 > 구삥 40 > 장삥 30 > 장사 20 > 세륙 10(특수) > 9끗~망통(9~0)
 */
public final class HandEvaluator {

    public static final int SCORE_GWANGDDANG_38 = 220;
    public static final int SCORE_GWANGDDANG_18 = 210;
    public static final int SCORE_GWANGDDANG_13 = 200;
    public static final int SCORE_ALI = 60;
    public static final int SCORE_DOKSA = 50;
    public static final int SCORE_GUBBIN = 40;
    public static final int SCORE_JANGBBIN = 30;
    public static final int SCORE_JANGSA = 20;
    public static final int SCORE_SERYUK = 10;

    private HandEvaluator() {
    }

    public static int ddangScore(int month) {
        return 100 + month;
    }

    public static int kkeut(Card a, Card b) {
        return (a.getMonth() + b.getMonth()) % 10;
    }

    public static String kkeutLabel(int kkeut) {
        if (kkeut == 0) return "망통";
        if (kkeut == 9) return "9끗(갑오)";
        return kkeut + "끗";
    }

    public static HandResult evaluate(Card a, Card b) {
        int m1 = a.getMonth();
        int m2 = b.getMonth();
        int lo = Math.min(m1, m2);
        int hi = Math.max(m1, m2);

        if (a.isGwang() && b.isGwang()) {
            if (lo == 3 && hi == 8) {
                return result(a, b, HandCategory.GWANGDDANG, SCORE_GWANGDDANG_38, "38광땡");
            }
            if (lo == 1 && hi == 8) {
                return result(a, b, HandCategory.GWANGDDANG, SCORE_GWANGDDANG_18, "18광땡");
            }
            if (lo == 1 && hi == 3) {
                return result(a, b, HandCategory.GWANGDDANG, SCORE_GWANGDDANG_13, "13광땡(삼광땡)");
            }
        }

        if (m1 == m2) {
            String label = (m1 == 10) ? "장땡" : (m1 + "땡");
            return result(a, b, HandCategory.DDANG, ddangScore(m1), label);
        }

        if (lo == 1 && hi == 2) return result(a, b, HandCategory.NAMED, SCORE_ALI, "알리");
        if (lo == 1 && hi == 4) return result(a, b, HandCategory.NAMED, SCORE_DOKSA, "독사");
        if (lo == 1 && hi == 9) return result(a, b, HandCategory.NAMED, SCORE_GUBBIN, "구삥");
        if (lo == 1 && hi == 10) return result(a, b, HandCategory.NAMED, SCORE_JANGBBIN, "장삥");
        if (lo == 4 && hi == 10) return result(a, b, HandCategory.NAMED, SCORE_JANGSA, "장사");

        int k = kkeut(a, b);
        return result(a, b, HandCategory.KKEUT, k, kkeutLabel(k));
    }

    private static HandResult result(Card a, Card b, HandCategory cat, int score, String label) {
        return new HandResult(a, b, cat, score, label, SpecialEffect.NONE, null);
    }
}
