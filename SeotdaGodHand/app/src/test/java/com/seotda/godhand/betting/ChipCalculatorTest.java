package com.seotda.godhand.betting;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class ChipCalculatorTest {

    @Test
    public void breaksIntoDenominations() {
        List<long[]> b = ChipCalculator.breakdown(1580000);
        assertEquals(500000, b.get(0)[0]);
        assertEquals(3, b.get(0)[1]);
        assertEquals(50000, b.get(1)[0]);
        assertEquals(1, b.get(1)[1]);
        assertEquals(10000, b.get(2)[0]);
        assertEquals(3, b.get(2)[1]);
    }

    @Test
    public void zeroAndNegativeAreEmpty() {
        assertTrue(ChipCalculator.breakdown(0).isEmpty());
        assertTrue(ChipCalculator.breakdown(-5).isEmpty());
    }
}
