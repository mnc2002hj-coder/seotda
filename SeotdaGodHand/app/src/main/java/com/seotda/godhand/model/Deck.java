package com.seotda.godhand.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 섯다용 화투 20장 덱 (1~10월, 월마다 2장). */
public class Deck {

    private final List<Card> cards = new ArrayList<>();
    private final Random random;

    public Deck() {
        this(new Random());
    }

    /** 테스트에서 시드 고정 Random을 주입할 수 있다. */
    public Deck(Random random) {
        this.random = random;
        reset();
    }

    /** 20장을 모두 되돌리고 섞는다. */
    public void reset() {
        cards.clear();
        int id = 0;
        for (int month = 1; month <= 10; month++) {
            CardType[] types = typesOfMonth(month);
            cards.add(new Card(id++, month, types[0]));
            cards.add(new Card(id++, month, types[1]));
        }
        shuffle();
    }

    public void shuffle() {
        Collections.shuffle(cards, random);
    }

    public Card draw() {
        if (cards.isEmpty()) {
            throw new IllegalStateException("덱에 카드가 없습니다.");
        }
        return cards.remove(cards.size() - 1);
    }

    public int remaining() {
        return cards.size();
    }

    /** 월별 카드 구성. 1·3·8월은 광이 있고 나머지는 열끗/띠. */
    private static CardType[] typesOfMonth(int month) {
        switch (month) {
            case 1:
            case 3:
                return new CardType[]{CardType.GWANG, CardType.DDI};
            case 8:
                return new CardType[]{CardType.GWANG, CardType.YEOL};
            default:
                return new CardType[]{CardType.YEOL, CardType.DDI};
        }
    }
}
