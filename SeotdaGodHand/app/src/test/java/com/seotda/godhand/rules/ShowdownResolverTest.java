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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ShowdownResolverTest {

    private final SpecialRuleEngine engine = SpecialRuleEngine.createDefault();

    private static Card c(int month, CardType type) {
        return new Card(month * 10 + type.ordinal(), month, type);
    }

    private Contestant p(int id, RuleConfig cfg, Card a, Card b) {
        return new Contestant(id, engine.evaluate(a, b, cfg));
    }

    private List<Contestant> list(Contestant... cs) {
        return new ArrayList<>(Arrays.asList(cs));
    }

    @Test
    public void gwangDdangBeatsDdang() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(10, YEOL), c(10, DDI)),
                p(1, cfg, c(1, GWANG), c(3, GWANG))), cfg);
        assertFalse(r.isReplay());
        assertEquals(Arrays.asList(1), r.getWinnerIds());
    }

    @Test
    public void catcherBeatsNineDdangAndJangDdang() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult nine = ShowdownResolver.resolve(list(
                p(0, cfg, c(3, GWANG), c(7, DDI)),
                p(1, cfg, c(9, YEOL), c(9, DDI))), cfg);
        assertEquals(Arrays.asList(0), nine.getWinnerIds());

        ShowdownResult jang = ShowdownResolver.resolve(list(
                p(0, cfg, c(3, GWANG), c(7, DDI)),
                p(1, cfg, c(10, YEOL), c(10, DDI))), cfg);
        assertEquals(Arrays.asList(0), jang.getWinnerIds());
    }

    @Test
    public void catcherMaxMonthLimitsWhatItCatches() {
        RuleConfig cfg = RuleConfig.defaults();
        cfg.setCatchMaxMonth(9);
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(3, GWANG), c(7, DDI)),
                p(1, cfg, c(10, YEOL), c(10, DDI))), cfg);
        assertEquals(Arrays.asList(1), r.getWinnerIds());
    }

    @Test
    public void catcherLosesToGwangDdangAndNormalHands() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult gwang = ShowdownResolver.resolve(list(
                p(0, cfg, c(3, GWANG), c(7, DDI)),
                p(1, cfg, c(1, GWANG), c(3, GWANG)),
                p(2, cfg, c(9, YEOL), c(9, DDI))), cfg);
        assertEquals(Arrays.asList(1), gwang.getWinnerIds());

        ShowdownResult normal = ShowdownResolver.resolve(list(
                p(0, cfg, c(3, GWANG), c(7, DDI)),
                p(1, cfg, c(1, GWANG), c(8, YEOL))), cfg);
        assertEquals(Arrays.asList(1), normal.getWinnerIds());
    }

    @Test
    public void gusaReplaysWhenOthersAreNineDdangOrLower() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(4, YEOL), c(9, DDI)),
                p(1, cfg, c(7, YEOL), c(7, DDI))), cfg);
        assertTrue(r.isReplay());
        assertTrue(r.getWinnerIds().isEmpty());
    }

    @Test
    public void gusaDoesNotReplayWhenJangDdangOrGwangDdangPresent() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult jang = ShowdownResolver.resolve(list(
                p(0, cfg, c(4, YEOL), c(9, DDI)),
                p(1, cfg, c(10, YEOL), c(10, DDI))), cfg);
        assertFalse(jang.isReplay());
        assertEquals(Arrays.asList(1), jang.getWinnerIds());

        ShowdownResult gwang = ShowdownResolver.resolve(list(
                p(0, cfg, c(4, YEOL), c(9, DDI)),
                p(1, cfg, c(1, GWANG), c(3, GWANG))), cfg);
        assertFalse(gwang.isReplay());
        assertEquals(Arrays.asList(1), gwang.getWinnerIds());
    }

    @Test
    public void gusaVsCatcherDependsOnConfig() {
        RuleConfig cfg = RuleConfig.defaults();
        List<Contestant> table = list(
                p(0, cfg, c(4, YEOL), c(9, DDI)),
                p(1, cfg, c(3, GWANG), c(7, DDI)),
                p(2, cfg, c(5, YEOL), c(5, DDI)));
        assertTrue(ShowdownResolver.resolve(table, cfg).isReplay());

        RuleConfig blocking = RuleConfig.defaults();
        blocking.setCatcherBlocksGusaReplay(true);
        ShowdownResult r = ShowdownResolver.resolve(table, blocking);
        assertFalse(r.isReplay());
        assertEquals(Arrays.asList(1), r.getWinnerIds());
    }

    @Test
    public void escapeRemovesPlayerFromContest() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(8, GWANG), c(2, YEOL)),
                p(1, cfg, c(5, DDI), c(10, YEOL))), cfg);
        assertEquals(Arrays.asList(0), r.getEscapedPlayerIds());
        assertEquals(Arrays.asList(1), r.getWinnerIds());
        assertTrue(r.isRefundEscapees());
    }

    @Test
    public void allEscapedHasNoWinner() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(8, GWANG), c(2, YEOL))), cfg);
        assertTrue(r.isAllEscaped());
        assertFalse(r.isReplay());
    }

    @Test
    public void escapeRefundFollowsConfig() {
        RuleConfig cfg = RuleConfig.defaults();
        cfg.setEscapeMode(RuleConfig.EscapeMode.FOLD_NO_REFUND);
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(8, GWANG), c(2, YEOL)),
                p(1, cfg, c(5, DDI), c(10, YEOL))), cfg);
        assertFalse(r.isRefundEscapees());
    }

    @Test
    public void seryukResetReplaysAndRankedTenWins() {
        RuleConfig reset = RuleConfig.defaults();
        reset.setSeryukMode(RuleConfig.SeryukMode.RESET);
        ShowdownResult r1 = ShowdownResolver.resolve(list(
                p(0, reset, c(4, YEOL), c(6, DDI)),
                p(1, reset, c(2, YEOL), c(3, DDI))), reset);
        assertTrue(r1.isReplay());

        RuleConfig ranked = RuleConfig.defaults();
        ShowdownResult r2 = ShowdownResolver.resolve(list(
                p(0, ranked, c(4, YEOL), c(6, DDI)),
                p(1, ranked, c(1, GWANG), c(8, YEOL))), ranked);
        assertEquals(Arrays.asList(0), r2.getWinnerIds());
    }

    @Test
    public void tieReturnsAllWinners() {
        RuleConfig cfg = RuleConfig.defaults();
        ShowdownResult r = ShowdownResolver.resolve(list(
                p(0, cfg, c(2, YEOL), c(3, DDI)),
                p(1, cfg, c(2, DDI), c(3, GWANG))), cfg);
        assertEquals(Arrays.asList(0, 1), r.getWinnerIds());
    }
}
