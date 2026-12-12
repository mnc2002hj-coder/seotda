package com.seotda.godhand.game;

import static com.seotda.godhand.model.CardType.DDI;
import static com.seotda.godhand.model.CardType.GWANG;
import static com.seotda.godhand.model.CardType.YEOL;
import static org.junit.Assert.assertEquals;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.HandEvaluator;
import com.seotda.godhand.rules.HandResult;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

public class SessionStatsTest {

    private static HandOutcome outcome(HandOutcome.Type t, java.util.List<Integer> winners, long humanNet) {
        Map<Integer, Long> net = new LinkedHashMap<>();
        net.put(0, humanNet);
        return new HandOutcome(t, new ArrayList<>(winners), net, 0, "");
    }

    @Test
    public void recordsWinsLossesAndBest() {
        SessionStats s = new SessionStats();
        HandResult good = HandEvaluator.evaluate(new Card(1, 3, GWANG), new Card(2, 8, GWANG));
        HandResult bad = HandEvaluator.evaluate(new Card(3, 2, YEOL), new Card(4, 3, DDI));

        s.record(outcome(HandOutcome.Type.SHOWDOWN, Arrays.asList(0), 90000), 0, good);
        s.record(outcome(HandOutcome.Type.SHOWDOWN, Arrays.asList(1), -30000), 0, bad);
        s.record(outcome(HandOutcome.Type.REPLAY, Arrays.<Integer>asList(), 0), 0, bad);

        assertEquals(2, s.getHandsPlayed());
        assertEquals(1, s.getWins());
        assertEquals(1, s.getLosses());
        assertEquals(1, s.getReplays());
        assertEquals(90000, s.getBiggestWin());
        assertEquals(-30000, s.getBiggestLoss());
        assertEquals("38광땡", s.getBestHandLabel());
        assertEquals(0.5, s.getWinRate(), 0.0001);
    }
}
