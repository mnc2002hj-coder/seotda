package com.seotda.godhand.ai;

import static com.seotda.godhand.model.CardType.DDI;
import static com.seotda.godhand.model.CardType.GWANG;
import static com.seotda.godhand.model.CardType.YEOL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.CardType;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.SpecialRuleEngine;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

public class AiBrainTest {

    private static Card c(int month, CardType t) {
        return new Card(month * 10 + t.ordinal(), month, t);
    }

    private AiBrain brain(long seed, RuleConfig cfg) {
        return new AiBrain(SpecialRuleEngine.createDefault(), cfg, AiDifficulty.HARD,
                new Random(seed), new OpponentTracker());
    }

    @Test
    public void unbeatableHandHasFullEquity() {
        AiBrain b = brain(1, RuleConfig.defaults());
        double eq = b.estimateEquity(Arrays.asList(c(3, GWANG), c(8, GWANG)), 2, 3, 100);
        assertEquals(1.0, eq, 0.0001);
    }

    @Test
    public void weakHandHasLowEquity() {
        AiBrain b = brain(2, RuleConfig.defaults());
        double eq = b.estimateEquity(Arrays.asList(c(2, YEOL), c(3, DDI)), 2, 3, 300);
        assertTrue("eq=" + eq, eq < 0.25);
    }

    @Test
    public void strongHandBetsWhenNobodyHasBet() {
        AiBrain b = brain(3, RuleConfig.defaults());
        List<BettingAction> legal = Arrays.asList(BettingAction.BING, BettingAction.CALL, BettingAction.HALF);
        AiContext ctx = new AiContext(Arrays.asList(c(3, GWANG), c(8, GWANG)), 2, 2, 0, 40000,
                900000, legal, 2, -1, 10000, AiProfile.balanced());
        BettingAction a = b.decide(ctx);
        assertTrue(a == BettingAction.BING || a == BettingAction.HALF);
    }

    @Test
    public void weakHandFoldsToBigBet() {
        AiProfile tight = new AiProfile(0.3, 0.0, 0.2, 0.5);
        AiBrain b = brain(4, RuleConfig.defaults());
        List<BettingAction> legal = Arrays.asList(BettingAction.CALL, BettingAction.HALF, BettingAction.DIE);
        int folds = 0;
        for (int i = 0; i < 20; i++) {
            AiContext ctx = new AiContext(Arrays.asList(c(2, YEOL), c(3, DDI)), 2, 3, 200000, 100000,
                    900000, legal, 2, 1, 10000, tight);
            if (b.decide(ctx) == BettingAction.DIE) folds++;
        }
        assertTrue("folds=" + folds, folds >= 18);
    }

    @Test
    public void escapeHandAlwaysCalls() {
        AiBrain b = brain(5, RuleConfig.defaults());
        List<BettingAction> legal = Arrays.asList(BettingAction.CALL, BettingAction.HALF, BettingAction.DIE);
        AiContext ctx = new AiContext(Arrays.asList(c(8, GWANG), c(2, YEOL)), 2, 3, 200000, 100000,
                900000, legal, 2, 1, 10000, AiProfile.balanced());
        assertEquals(BettingAction.CALL, b.decide(ctx));
    }
}
