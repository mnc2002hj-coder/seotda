package com.seotda.godhand.rules.rule;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.SpecialEffect;
import com.seotda.godhand.rules.SpecialRule;

/** 3광 + 7: 땡잡이. 패는 망통이지만 땡을 잡는다(광땡은 못 잡음). */
public class DdangCatcherRule implements SpecialRule {

    public static final String ID = "CATCHER_3GWANG_7";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public int getPriority() {
        return 30;
    }

    @Override
    public boolean isEnabled(RuleConfig config) {
        return config.isCatcherEnabled();
    }

    @Override
    public boolean matches(Card a, Card b) {
        return isGwang3And7(a, b) || isGwang3And7(b, a);
    }

    private static boolean isGwang3And7(Card x, Card y) {
        return x.isGwang() && x.getMonth() == 3 && y.getMonth() == 7;
    }

    @Override
    public HandResult apply(HandResult base, RuleConfig config) {
        return base.withSpecial(base.getCategory(), base.getScore(), "땡잡이(3광+7)",
                SpecialEffect.CATCH_DDANG, ID);
    }
}
