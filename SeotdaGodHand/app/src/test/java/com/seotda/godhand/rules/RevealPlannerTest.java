package com.seotda.godhand.rules;

import static com.seotda.godhand.model.CardType.DDI;
import static com.seotda.godhand.model.CardType.GWANG;
import static com.seotda.godhand.model.CardType.YEOL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.CardType;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class RevealPlannerTest {

    private final SpecialRuleEngine engine = SpecialRuleEngine.createDefault();
    private final RuleConfig cfg = RuleConfig.defaults();

    private static Card c(int month, CardType type) {
        return new Card(month * 10 + type.ordinal(), month, type);
    }

    private HandResult hand(Card a, Card b) {
        return engine.evaluate(a, b, cfg);
    }

    private Map<Integer, HandResult> results(int... ids) {
        Map<Integer, HandResult> m = new LinkedHashMap<>();
        for (int id : ids) {
            m.put(id, hand(c(2, YEOL), c(3, DDI)));
        }
        return m;
    }

    private static int[] order(List<RevealStep> steps) {
        int[] out = new int[steps.size()];
        for (int i = 0; i < out.length; i++) out[i] = steps.get(i).getPlayerId();
        return out;
    }

    @Test
    public void startsFromPlayerAfterDealerAndSkipsFolded() {
        List<Integer> seats = Arrays.asList(0, 1, 2, 3);
        List<RevealStep> steps = RevealPlanner.plan(seats, 1, results(0, 2, 3));
        assertEquals(Arrays.toString(new int[]{2, 3, 0}), Arrays.toString(order(steps)));
    }

    @Test
    public void dealerRevealsLastWhenActive() {
        List<Integer> seats = Arrays.asList(0, 1, 2, 3);
        List<RevealStep> steps = RevealPlanner.plan(seats, 1, results(0, 1, 2, 3));
        assertEquals(Arrays.toString(new int[]{2, 3, 0, 1}), Arrays.toString(order(steps)));
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownDealerThrows() {
        RevealPlanner.plan(Arrays.asList(0, 1, 2), 9, results(0, 1, 2));
    }

    @Test
    public void animationKeysAndPendingFlags() {
        RevealStep gwang = new RevealStep(0, hand(c(1, GWANG), c(3, GWANG)));
        assertEquals("GWANGDDANG", gwang.getAnimationKey());
        assertFalse(gwang.isResolvedAtEnd());

        RevealStep jang = new RevealStep(0, hand(c(10, YEOL), c(10, DDI)));
        assertEquals("JANGDDANG", jang.getAnimationKey());

        RevealStep catcher = new RevealStep(0, hand(c(3, GWANG), c(7, DDI)));
        assertEquals("CATCH_DDANG", catcher.getAnimationKey());
        assertTrue(catcher.isResolvedAtEnd());

        RevealStep gusa = new RevealStep(0, hand(c(4, YEOL), c(9, DDI)));
        assertEquals("REPLAY", gusa.getAnimationKey());
        assertTrue(gusa.isResolvedAtEnd());

        RevealStep escape = new RevealStep(0, hand(c(8, GWANG), c(2, YEOL)));
        assertEquals("ESCAPE", escape.getAnimationKey());
        assertFalse(escape.isResolvedAtEnd());
    }
}
