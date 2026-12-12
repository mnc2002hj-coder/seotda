package com.seotda.godhand.rules.rule;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.HandCategory;
import com.seotda.godhand.rules.HandEvaluator;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.SpecialEffect;
import com.seotda.godhand.rules.SpecialRule;

/** 4 + 6: 세륙. 설정에 따라 특수 10끗 또는 리셋(재경기)으로 처리한다. */
public class SeryukRule implements SpecialRule {

    public static final String ID = "SERYUK_4_6";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public int getPriority() {
        return 40;
    }

    @Override
    public boolean isEnabled(RuleConfig config) {
        return config.getSeryukMode() != RuleConfig.SeryukMode.NORMAL;
    }

    @Override
    public boolean matches(Card a, Card b) {
        int lo = Math.min(a.getMonth(), b.getMonth());
        int hi = Math.max(a.getMonth(), b.getMonth());
        return lo == 4 && hi == 6;
    }

    @Override
    public HandResult apply(HandResult base, RuleConfig config) {
        if (config.getSeryukMode() == RuleConfig.SeryukMode.RESET) {
            return base.withSpecial(HandCategory.KKEUT, base.getScore(), "세륙(4+6) 리셋",
                    SpecialEffect.REPLAY, ID);
        }
        return base.withSpecial(HandCategory.SERYUK, HandEvaluator.SCORE_SERYUK, "세륙(4+6)",
                SpecialEffect.NONE, ID);
    }
}
