package com.seotda.godhand.betting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.model.Player;
import com.seotda.godhand.model.PlayerType;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class BettingManagerTest {

    private static Player player(int id, long chips) {
        return new Player(id, "p" + id, PlayerType.AI, chips);
    }

    private static BettingManager manager(Pot pot, int maxRaises) {
        return new BettingManager(pot, 10, maxRaises, 1);
    }

    @Test
    public void bingCallDieEndsRound() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 1000), c = player(2, 1000);
        BettingManager m = manager(pot, 3);
        m.startRound(Arrays.asList(a, b, c));

        assertEquals(a, m.getCurrentPlayer());
        assertTrue(m.legalActions(a).contains(BettingAction.BING));
        assertFalse(m.legalActions(a).contains(BettingAction.DIE));

        m.apply(a, BettingAction.BING);
        assertEquals(b, m.getCurrentPlayer());
        assertFalse(m.legalActions(b).contains(BettingAction.BING));
        m.apply(b, BettingAction.CALL);
        m.apply(c, BettingAction.DIE);

        assertTrue(m.isRoundOver());
        assertEquals(20, pot.total());
        assertTrue(c.isFolded());
    }

    @Test
    public void halfRaiseForcesOthersToRespond() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 1000), c = player(2, 1000);
        BettingManager m = manager(pot, 3);
        m.startRound(Arrays.asList(a, b, c));

        m.apply(a, BettingAction.BING);
        long raise = m.getHalfRaiseAmount(b);
        assertEquals(10, raise);
        m.apply(b, BettingAction.HALF);
        assertEquals(20, m.getCurrentBet());
        m.apply(c, BettingAction.CALL);
        assertFalse(m.isRoundOver());
        assertEquals(a, m.getCurrentPlayer());
        m.apply(a, BettingAction.CALL);
        assertTrue(m.isRoundOver());
        assertEquals(60, pot.total());
    }

    @Test
    public void maxRaisesLimitsHalf() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 1000);
        BettingManager m = manager(pot, 1);
        m.startRound(Arrays.asList(a, b));
        m.apply(a, BettingAction.BING);
        assertTrue(m.legalActions(b).contains(BettingAction.HALF));
        m.apply(b, BettingAction.HALF);
        assertFalse(m.legalActions(a).contains(BettingAction.HALF));
    }

    @Test
    public void shortStackCallsAllIn() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 5), c = player(2, 1000);
        BettingManager m = manager(pot, 3);
        m.startRound(Arrays.asList(a, b, c));
        m.apply(a, BettingAction.BING);
        long paid = m.apply(b, BettingAction.CALL);
        assertEquals(5, paid);
        assertEquals(0, b.getChips());
        m.apply(c, BettingAction.CALL);
        assertTrue(m.isRoundOver());
        assertEquals(25, pot.total());
    }

    @Test(expected = IllegalArgumentException.class)
    public void illegalActionThrows() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 1000);
        BettingManager m = manager(pot, 3);
        m.startRound(Arrays.asList(a, b));
        m.apply(a, BettingAction.DIE);
    }

    @Test
    public void checkAroundEndsRoundWithNoBet() {
        Pot pot = new Pot();
        Player a = player(0, 1000), b = player(1, 1000);
        BettingManager m = manager(pot, 3);
        m.startRound(Arrays.asList(a, b));
        m.apply(a, BettingAction.CALL);
        m.apply(b, BettingAction.CALL);
        assertTrue(m.isRoundOver());
        assertEquals(0, pot.total());
    }
}
