package com.seotda.godhand.betting;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PotSettlerTest {

    private static Map<Integer, Integer> scores(int... pairs) {
        Map<Integer, Integer> m = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put(pairs[i], pairs[i + 1]);
        return m;
    }

    private static List<Integer> ids(Integer... v) {
        return Arrays.asList(v);
    }

    @Test
    public void winnerTakesAll() {
        Pot pot = new Pot();
        pot.add(0, 100);
        pot.add(1, 100);
        pot.add(2, 100);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(0, 1, 2), scores(0, 50, 1, 30, 2, 10),
                true, ids());
        assertEquals(300, r.getPayout(0));
        assertEquals(0, r.getPayout(1));
        assertEquals(0, r.getCarryOver());
    }

    @Test
    public void sidePotForShortAllIn() {
        Pot pot = new Pot();
        pot.add(0, 50);
        pot.add(1, 100);
        pot.add(2, 100);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(0, 1, 2), scores(0, 90, 1, 50, 2, 10),
                true, ids());
        assertEquals(150, r.getPayout(0));
        assertEquals(100, r.getPayout(1));
        assertEquals(0, r.getPayout(2));
    }

    @Test
    public void foldedMoneyStaysInPot() {
        Pot pot = new Pot();
        pot.add(0, 100);
        pot.add(1, 100);
        pot.add(2, 40);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(0, 1), scores(0, 70, 1, 30),
                true, ids());
        assertEquals(240, r.getPayout(0));
    }

    @Test
    public void tieSplitsAndGivesRemainderToFirst() {
        Pot pot = new Pot();
        pot.add(0, 1);
        pot.add(1, 1);
        pot.add(2, 1);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(0, 1, 2), scores(0, 5, 1, 5, 2, 1),
                true, ids());
        assertEquals(2, r.getPayout(0));
        assertEquals(1, r.getPayout(1));
    }

    @Test
    public void escapeRefundsOwnBet() {
        Pot pot = new Pot();
        pot.add(0, 100);
        pot.add(1, 100);
        pot.add(2, 100);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(1, 2), scores(1, 60, 2, 20),
                true, ids(0));
        assertEquals(100, r.getPayout(0));
        assertEquals(200, r.getPayout(1));
    }

    @Test
    public void escapeWithoutRefundLeavesMoney() {
        Pot pot = new Pot();
        pot.add(0, 100);
        pot.add(1, 100);
        pot.add(2, 100);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(1, 2), scores(1, 60, 2, 20),
                false, ids(0));
        assertEquals(0, r.getPayout(0));
        assertEquals(300, r.getPayout(1));
    }

    @Test
    public void carryGoesToMainPot() {
        Pot pot = new Pot();
        pot.setCarry(50);
        pot.add(0, 10);
        pot.add(1, 10);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(0, 1), scores(0, 9, 1, 1),
                true, ids());
        assertEquals(70, r.getPayout(0));
    }

    @Test
    public void nobodyEligibleCarriesEverything() {
        Pot pot = new Pot();
        pot.add(0, 30);
        pot.add(1, 30);
        PotSettler.SettleResult r = PotSettler.settle(pot, ids(), scores(), true, ids());
        assertEquals(60, r.getCarryOver());
    }
}
