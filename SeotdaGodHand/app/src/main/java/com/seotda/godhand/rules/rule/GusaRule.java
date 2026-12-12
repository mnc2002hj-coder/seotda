package com.seotda.godhand.rules.rule;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.HandCategory;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.SpecialEffect;
import com.seotda.godhand.rules.SpecialRule;

/** 4 + 9: 구사. 패는 3끗이며, 조건이 맞으면 재경기를 발생시킨다. */
public class GusaRule implements SpecialRule {

    public static final String ID = "GUSA_4_9";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public int getPriority() {
        return 20;
    }

    @Override
    public boolean isEnabled(RuleConfig config) {
        return config.isGusaEnabled();
    }

    @Override
    public boolean matches(Card a, Card b) {
        int lo = Math.min(a.getMonth(), b.getMonth());
        int hi = Math.max(a.getMonth(), b.getMonth());
        return lo == 4 && hi == 9;
    }

    @Override
    public HandResult apply(HandResult base, RuleConfig config) {
        return base.withSpecial(HandCategory.KKEUT, base.getScore(), "구사(4+9)",
                SpecialEffect.REPLAY, ID);
    }
}
