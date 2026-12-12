package com.seotda.godhand.rules;

import static com.seotda.godhand.model.CardType.DDI;
import static com.seotda.godhand.model.CardType.GWANG;
import static com.seotda.godhand.model.CardType.YEOL;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.CardType;
import com.seotda.godhand.model.Deck;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class HandEvaluatorTest {

    private static Card c(int month, CardType type) {
        return new Card(month * 10 + type.ordinal(), month, type);
    }

    private static HandResult eval(Card a, Card b) {
        return HandEvaluator.evaluate(a, b);
    }

    @Test
    public void gwangDdangOrder() {
        int s38 = eval(c(3, GWANG), c(8, GWANG)).getScore();
        int s18 = eval(c(1, GWANG), c(8, GWANG)).getScore();
        int s13 = eval(c(1, GWANG), c(3, GWANG)).getScore();
        int jang = eval(c(10, YEOL), c(10, DDI)).getScore();
        assertTrue(s38 > s18);
        assertTrue(s18 > s13);
        assertTrue(s13 > jang);
        assertEquals("13광땡(삼광땡)", eval(c(1, GWANG), c(3, GWANG)).getLabel());
    }

    @Test
    public void ddangOrder() {
        int jang = eval(c(10, YEOL), c(10, DDI)).getScore();
        int nine = eval(c(9, YEOL), c(9, DDI)).getScore();
        int one = eval(c(1, GWANG), c(1, DDI)).getScore();
        assertTrue(jang > nine);
        assertTrue(nine > one);
        assertEquals("장땡", eval(c(10, YEOL), c(10, DDI)).getLabel());
        assertEquals("5땡", eval(c(5, YEOL), c(5, DDI)).getLabel());
    }

    @Test
    public void namedHandsOrder() {
        int ddang1 = eval(c(1, GWANG), c(1, DDI)).getScore();
        int ali = eval(c(1, DDI), c(2, YEOL)).getScore();
        int doksa = eval(c(1, DDI), c(4, DDI)).getScore();
        int gubbin = eval(c(1, GWANG), c(9, DDI)).getScore();
        int jangbbin = eval(c(1, DDI), c(10, DDI)).getScore();
        int jangsa = eval(c(4, YEOL), c(10, YEOL)).getScore();
        int gabo = eval(c(1, GWANG), c(8, YEOL)).getScore();
        assertTrue(ddang1 > ali);
        assertTrue(ali > doksa);
        assertTrue(doksa > gubbin);
        assertTrue(gubbin > jangbbin);
        assertTrue(jangbbin > jangsa);
        assertTrue(jangsa > gabo);
    }

    @Test
    public void kkeutCalculation() {
        assertEquals(3, eval(c(5, DDI), c(8, YEOL)).getScore());
        assertEquals("3끗", eval(c(5, DDI), c(8, YEOL)).getLabel());
        assertEquals(0, eval(c(2, YEOL), c(8, YEOL)).getScore());
        assertEquals("망통", eval(c(2, YEOL), c(8, YEOL)).getLabel());
        assertEquals("9끗(갑오)", eval(c(1, GWANG), c(8, YEOL)).getLabel());
    }

    @Test
    public void gwangPairWithoutBothGwangIsNotGwangDdang() {
        HandResult r = eval(c(1, GWANG), c(3, DDI));
        assertEquals(HandCategory.KKEUT, r.getCategory());
        assertEquals(4, r.getScore());
    }

    @Test
    public void allPairsOfFullDeckAreEvaluated() {
        Deck deck = new Deck();
        List<Card> all = new ArrayList<>();
        while (deck.remaining() > 0) {
            all.add(deck.draw());
        }
        assertEquals(20, all.size());
        int count = 0;
        int gwangDdang = 0;
        int ddang = 0;
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                HandResult r = eval(all.get(i), all.get(j));
                assertNotNull(r);
                assertNotNull(r.getCategory());
                count++;
                if (r.isGwangDdang()) gwangDdang++;
                if (r.isDdang()) ddang++;
            }
        }
        assertEquals(190, count);
        assertEquals(3, gwangDdang);
        assertEquals(10, ddang);
    }
}
