package com.seotda.godhand.betting;

/** 베팅 행동. 삥(첫 베팅), 콜(맞춤, 낼 돈이 없으면 체크), 하프(판돈 절반 레이즈), 다이(포기). */
public enum BettingAction {
    BING("삥"),
    CALL("콜"),
    HALF("하프"),
    DIE("다이");

    private final String label;

    BettingAction(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
