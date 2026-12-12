package com.seotda.godhand.rules.rule;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.SpecialEffect;
import com.seotda.godhand.rules.SpecialRule;

/** 8광 + 2: 탈출. 패 자체는 망통(10끗)이다. */
public class EscapeRule implements SpecialRule {

    public static final String ID = "ESCAPE_8GWANG_2";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public int getPriority() {
        return 10;
    }

    @Override
    public boolean isEnabled(RuleConfig config) {
        return config.isEscapeEnabled();
    }

    @Override
    public boolean matches(Card a, Card b) {
        return isGwang8And2(a, b) || isGwang8And2(b, a);
    }

    private static boolean isGwang8And2(Card x, Card y) {
        return x.isGwang() && x.getMonth() == 8 && y.getMonth() == 2;
    }

    @Override
    public HandResult apply(HandResult base, RuleConfig config) {
        return base.withSpecial(base.getCategory(), base.getScore(), "탈출(8광+2)",
                SpecialEffect.ESCAPE, ID);
    }
}
