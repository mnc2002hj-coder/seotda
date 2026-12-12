package com.seotda.godhand.rules;

import com.seotda.godhand.model.Card;

/** 카드 2장의 판정 결과. 불변 객체. */
public final class HandResult {

    private final Card first;
    private final Card second;
    private final HandCategory category;
    private final int score;
    private final String label;
    private final SpecialEffect effect;
    private final String specialRuleId;

    public HandResult(Card first, Card second, HandCategory category, int score,
                      String label, SpecialEffect effect, String specialRuleId) {
        this.first = first;
        this.second = second;
        this.category = category;
        this.score = score;
        this.label = label;
        this.effect = effect;
        this.specialRuleId = specialRuleId;
    }

    public Card getFirst() {
        return first;
    }

    public Card getSecond() {
        return second;
    }

    public HandCategory getCategory() {
        return category;
    }

    /** 클수록 강한 패. 일반 승부 비교에 쓴다. */
    public int getScore() {
        return score;
    }

    public String getLabel() {
        return label;
    }

    public SpecialEffect getEffect() {
        return effect;
    }

    /** 특수 규칙이 적용되지 않았으면 null. */
    public String getSpecialRuleId() {
        return specialRuleId;
    }

    public boolean hasSpecial() {
        return specialRuleId != null;
    }

    public boolean isGwangDdang() {
        return category == HandCategory.GWANGDDANG;
    }

    public boolean isDdang() {
        return category == HandCategory.DDANG;
    }

    /** 땡이면 그 월, 아니면 0. */
    public int getDdangMonth() {
        return isDdang() ? first.getMonth() : 0;
    }

    /** 특수 규칙이 결과를 덮어쓸 때 새 결과를 만든다. */
    public HandResult withSpecial(HandCategory newCategory, int newScore, String newLabel,
                                  SpecialEffect newEffect, String ruleId) {
        return new HandResult(first, second, newCategory, newScore, newLabel, newEffect, ruleId);
    }

    @Override
    public String toString() {
        return first + " + " + second + " = " + label + " (" + score + ")";
    }
}
