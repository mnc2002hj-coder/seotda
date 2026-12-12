package com.seotda.godhand.rules;

/**
 * 규칙이 불명확하거나 변형이 많은 부분을 모아 둔 설정값.
 * 규칙 판정 클래스는 하드코딩 대신 이 값을 읽는다.
 */
public class RuleConfig {

    /** 탈출 시 베팅금 처리 방식. */
    public enum EscapeMode {
        /** 탈출자는 자기가 낸 베팅금을 돌려받고 승부에서 빠진다. */
        REFUND_OWN_BET,
        /** 단순 다이와 같다. 낸 돈은 판돈에 남는다. */
        FOLD_NO_REFUND
    }

    /** 세륙(4+6) 처리 방식. */
    public enum SeryukMode {
        /** 9끗(갑오)보다 높은 특수 10끗으로 취급한다. */
        RANKED_TEN,
        /** 구사처럼 조건이 맞으면 재경기(리셋)한다. */
        RESET,
        /** 특수 규칙 없이 일반 망통으로 취급한다. */
        NORMAL
    }

    private boolean escapeEnabled = true;
    private EscapeMode escapeMode = EscapeMode.REFUND_OWN_BET;

    private boolean gusaEnabled = true;
    /** 이 점수 이하의 패만 남아 있으면 구사가 재경기를 발생시킨다. 기본 9땡(109). */
    private int replayThresholdScore = HandEvaluator.ddangScore(9);

    private SeryukMode seryukMode = SeryukMode.RANKED_TEN;

    private boolean catcherEnabled = true;
    /** 땡잡이가 잡을 수 있는 가장 높은 땡의 월. 10이면 장땡까지 잡는다. */
    private int catchMaxMonth = 10;
    /** true 면 땡잡이가 땡을 잡는 판에서는 구사 재경기가 발생하지 않는다. */
    private boolean catcherBlocksGusaReplay = false;

    /** 3장 섯다에서도 특수 족보를 인정할지 여부. */
    private boolean threeCardSpecialsAllowed = true;

    public static RuleConfig defaults() {
        return new RuleConfig();
    }

    public RuleConfig copy() {
        RuleConfig c = new RuleConfig();
        c.escapeEnabled = escapeEnabled;
        c.escapeMode = escapeMode;
        c.gusaEnabled = gusaEnabled;
        c.replayThresholdScore = replayThresholdScore;
        c.seryukMode = seryukMode;
        c.catcherEnabled = catcherEnabled;
        c.catchMaxMonth = catchMaxMonth;
        c.catcherBlocksGusaReplay = catcherBlocksGusaReplay;
        c.threeCardSpecialsAllowed = threeCardSpecialsAllowed;
        return c;
    }

    public boolean isEscapeEnabled() {
        return escapeEnabled;
    }

    public void setEscapeEnabled(boolean escapeEnabled) {
        this.escapeEnabled = escapeEnabled;
    }

    public EscapeMode getEscapeMode() {
        return escapeMode;
    }

    public void setEscapeMode(EscapeMode escapeMode) {
        this.escapeMode = escapeMode;
    }

    public boolean isGusaEnabled() {
        return gusaEnabled;
    }

    public void setGusaEnabled(boolean gusaEnabled) {
        this.gusaEnabled = gusaEnabled;
    }

    public int getReplayThresholdScore() {
        return replayThresholdScore;
    }

    public void setReplayThresholdScore(int replayThresholdScore) {
        this.replayThresholdScore = replayThresholdScore;
    }

    public SeryukMode getSeryukMode() {
        return seryukMode;
    }

    public void setSeryukMode(SeryukMode seryukMode) {
        this.seryukMode = seryukMode;
    }

    public boolean isCatcherEnabled() {
        return catcherEnabled;
    }

    public void setCatcherEnabled(boolean catcherEnabled) {
        this.catcherEnabled = catcherEnabled;
    }

    public int getCatchMaxMonth() {
        return catchMaxMonth;
    }

    public void setCatchMaxMonth(int catchMaxMonth) {
        this.catchMaxMonth = catchMaxMonth;
    }

    public boolean isCatcherBlocksGusaReplay() {
        return catcherBlocksGusaReplay;
    }

    public void setCatcherBlocksGusaReplay(boolean catcherBlocksGusaReplay) {
        this.catcherBlocksGusaReplay = catcherBlocksGusaReplay;
    }

    public boolean isThreeCardSpecialsAllowed() {
        return threeCardSpecialsAllowed;
    }

    public void setThreeCardSpecialsAllowed(boolean threeCardSpecialsAllowed) {
        this.threeCardSpecialsAllowed = threeCardSpecialsAllowed;
    }
}
