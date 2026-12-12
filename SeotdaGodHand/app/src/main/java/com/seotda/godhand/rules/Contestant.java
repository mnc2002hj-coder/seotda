package com.seotda.godhand.rules;

/** 승부에 남은(다이하지 않은) 참가자와 그 패의 판정 결과. */
public final class Contestant {

    private final int playerId;
    private final HandResult result;

    public Contestant(int playerId, HandResult result) {
        this.playerId = playerId;
        this.result = result;
    }

    public int getPlayerId() {
        return playerId;
    }

    public HandResult getResult() {
        return result;
    }
}
