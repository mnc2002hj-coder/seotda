package com.seotda.godhand.game;

import com.seotda.godhand.rules.HandResult;

/** 한 번의 게임(세션) 동안 사람 플레이어의 전적. */
public class SessionStats {

    private int handsPlayed;
    private int wins;
    private int losses;
    private int replays;
    private long biggestWin;
    private long biggestLoss;
    private int bestScore = -1;
    private String bestHandLabel = "-";

    public void record(HandOutcome outcome, int humanId, HandResult humanResult) {
        if (outcome.getType() == HandOutcome.Type.REPLAY) {
            replays++;
            return;
        }
        handsPlayed++;
        long net = outcome.getNetChange(humanId);
        if (outcome.getWinnerIds().contains(humanId)) {
            wins++;
        } else if (net < 0) {
            losses++;
        }
        biggestWin = Math.max(biggestWin, net);
        biggestLoss = Math.min(biggestLoss, net);
        if (humanResult != null && humanResult.getScore() > bestScore) {
            bestScore = humanResult.getScore();
            bestHandLabel = humanResult.getLabel();
        }
    }

    public int getHandsPlayed() {
        return handsPlayed;
    }

    public int getWins() {
        return wins;
    }

    public int getLosses() {
        return losses;
    }

    public int getReplays() {
        return replays;
    }

    public long getBiggestWin() {
        return biggestWin;
    }

    public long getBiggestLoss() {
        return biggestLoss;
    }

    public String getBestHandLabel() {
        return bestHandLabel;
    }

    public double getWinRate() {
        return handsPlayed == 0 ? 0.0 : wins / (double) handsPlayed;
    }
}
