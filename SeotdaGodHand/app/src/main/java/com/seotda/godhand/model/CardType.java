package com.seotda.godhand.model;

/** 화투 카드의 종류. 섯다 족보 판정에는 광 여부가 핵심이다. */
public enum CardType {
    GWANG("광"),
    YEOL("열끗"),
    DDI("띠");

    private final String label;

    CardType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
