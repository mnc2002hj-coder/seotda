package com.seotda.godhand.model;

/** 게임 모드. 게임 시작 전에만 선택 가능하다. */
public enum GameMode {
    TWO_CARD(2, "2장 섯다"),
    THREE_CARD(3, "3장 섯다");

    private final int cardCount;
    private final String label;

    GameMode(int cardCount, String label) {
        this.cardCount = cardCount;
        this.label = label;
    }

    public int getCardCount() {
        return cardCount;
    }

    public String getLabel() {
        return label;
    }
}
