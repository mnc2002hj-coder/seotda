package com.seotda.godhand.model;

import java.util.Objects;

/**
 * 화투 카드 한 장. 불변 객체.
 * id는 0~19로 덱 안에서 카드를 유일하게 식별한다.
 */
public final class Card {

    private final int id;
    private final int month;
    private final CardType type;

    public Card(int id, int month, CardType type) {
        if (month < 1 || month > 10) {
            throw new IllegalArgumentException("month must be 1..10: " + month);
        }
        this.id = id;
        this.month = month;
        this.type = Objects.requireNonNull(type);
    }

    public int getId() {
        return id;
    }

    public int getMonth() {
        return month;
    }

    public CardType getType() {
        return type;
    }

    public boolean isGwang() {
        return type == CardType.GWANG;
    }

    public String getDisplayName() {
        return month + "월 " + type.getLabel();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Card)) return false;
        return id == ((Card) o).id;
    }

    @Override
    public int hashCode() {
        return id;
    }

    @Override
    public String toString() {
        return getDisplayName();
    }
}
