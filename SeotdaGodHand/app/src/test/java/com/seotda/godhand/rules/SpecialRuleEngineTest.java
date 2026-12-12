package com.seotda.godhand.rules;

import static com.seotda.godhand.model.CardType.DDI;
import static com.seotda.godhand.model.CardType.GWANG;
import static com.seotda.godhand.model.CardType.YEOL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.CardType;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class SpecialRuleEngineTest {

    private final SpecialRuleEngine engine = SpecialRuleEngine.createDefault();

    private static Card c(int month, CardType type) {
        return new Card(month * 10 + type.ordinal(), month, type);
    }

    @Test
    public void escapeRuleNeeds8GwangAnd2() {
        HandResult r = engine.evaluate(c(8, GWANG), c(2, YEOL), RuleConfig.defaults());
        assertEquals(SpecialEffect.ESCAPE, r.getEffect());
        assertEquals("ESCAPE_8GWANG_2", r.getSpecialRuleId());

        HandResult reversed = engine.evaluate(c(2, DDI), c(8, GWANG), RuleConfig.defaults());
        assertEquals(SpecialEffect.ESCAPE, reversed.getEffect());

        HandResult notGwang = engine.evaluate(c(8, YEOL), c(2, YEOL), RuleConfig.defaults());
        assertEquals(SpecialEffect.NONE, notGwang.getEffect());
        assertNull(notGwang.getSpecialRuleId());
    }

    @Test
    public void escapeCanBeDisabled() {
        RuleConfig cfg = RuleConfig.defaults();
        cfg.setEscapeEnabled(false);
        HandResult r = engine.evaluate(c(8, GWANG), c(2, YEOL), cfg);
        assertEquals(SpecialEffect.NONE, r.getEffect());
    }

    @Test
    public void gusaIsReplayWith3Kkeut() {
        HandResult r = engine.evaluate(c(4, YEOL), c(9, DDI), RuleConfig.defaults());
        assertEquals(SpecialEffect.REPLAY, r.getEffect());
        assertEquals(3, r.getScore());
    }

    @Test
    public void catcherNeeds3GwangAnd7() {
        HandResult r = engine.evaluate(c(3, GWANG), c(7, DDI), RuleConfig.defaults());
        assertEquals(SpecialEffect.CATCH_DDANG, r.getEffect());
        assertEquals(0, r.getScore());

        HandResult notGwang = engine.evaluate(c(3, DDI), c(7, DDI), RuleConfig.defaults());
        assertEquals(SpecialEffect.NONE, notGwang.getEffect());
    }

    @Test
    public void seryukModes() {
        RuleConfig cfg = RuleConfig.defaults();

        cfg.setSeryukMode(RuleConfig.SeryukMode.RANKED_TEN);
        HandResult ranked = engine.evaluate(c(4, YEOL), c(6, DDI), cfg);
        assertEquals(HandCategory.SERYUK, ranked.getCategory());
        assertTrue(ranked.getScore() > 9);

        cfg.setSeryukMode(RuleConfig.SeryukMode.RESET);
        HandResult reset = engine.evaluate(c(4, YEOL), c(6, DDI), cfg);
        assertEquals(SpecialEffect.REPLAY, reset.getEffect());

        cfg.setSeryukMode(RuleConfig.SeryukMode.NORMAL);
        HandResult normal = engine.evaluate(c(4, YEOL), c(6, DDI), cfg);
        assertEquals(SpecialEffect.NONE, normal.getEffect());
        assertEquals(0, normal.getScore());
    }

    @Test
    public void threeCardGivesThreePairs() {
        List<Card> cards = Arrays.asList(c(3, GWANG), c(7, DDI), c(1, DDI));
        assertEquals(3, engine.evaluateAllPairs(cards, RuleConfig.defaults()).size());
    }

    @Test
    public void threeCardBestPicksHighestScore() {
        List<Card> cards = Arrays.asList(c(3, GWANG), c(7, DDI), c(1, DDI));
        HandResult best = engine.evaluateBest(cards, RuleConfig.defaults());
        assertEquals(8, best.getScore());
    }

    @Test
    public void threeCardSpecialsCanBeDisabled() {
        RuleConfig cfg = RuleConfig.defaults();
        cfg.setThreeCardSpecialsAllowed(false);
        List<Card> cards = Arrays.asList(c(8, GWANG), c(2, YEOL), c(5, DDI));
        for (HandResult r : engine.evaluateAllPairs(cards, cfg)) {
            assertEquals(SpecialEffect.NONE, r.getEffect());
        }
        boolean anyEscape = false;
        for (HandResult r : engine.evaluateAllPairs(cards, RuleConfig.defaults())) {
            if (r.getEffect() == SpecialEffect.ESCAPE) anyEscape = true;
        }
        assertTrue(anyEscape);
    }

    @Test
    public void customRuleCanBeRegistered() {
        SpecialRuleEngine custom = SpecialRuleEngine.createDefault();
        custom.register(new SpecialRule() {
            @Override
            public String getId() {
                return "TEST_4_7";
            }

            @Override
            public int getPriority() {
                return 5;
            }

            @Override
            public boolean isEnabled(RuleConfig config) {
                return true;
            }

            @Override
            public boolean matches(Card a, Card b) {
                return a.getMonth() + b.getMonth() == 11 && Math.min(a.getMonth(), b.getMonth()) == 4;
            }

            @Override
            public HandResult apply(HandResult base, RuleConfig config) {
                return base.withSpecial(base.getCategory(), 99, "테스트규칙",
                        SpecialEffect.NONE, "TEST_4_7");
            }
        });
        HandResult r = custom.evaluate(c(4, YEOL), c(7, DDI), RuleConfig.defaults());
        assertEquals("TEST_4_7", r.getSpecialRuleId());
        assertTrue(r.hasSpecial());
        assertFalse(engine.evaluate(c(4, YEOL), c(7, DDI), RuleConfig.defaults()).hasSpecial());
    }
}
