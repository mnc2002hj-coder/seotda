package com.seotda.godhand.rules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 승부 판정 결과. 정산(판돈 분배)은 베팅 시스템이 이 결과를 받아 처리한다. */
public final class ShowdownResult {

    private final boolean replay;
    private final String replayReason;
    private final List<Integer> escapedPlayerIds;
    private final boolean refundEscapees;
    private final List<Integer> winnerIds;
    private final Map<Integer, Integer> effectiveScores;

    public ShowdownResult(boolean replay, String replayReason, List<Integer> escapedPlayerIds,
                          boolean refundEscapees, List<Integer> winnerIds,
                          Map<Integer, Integer> effectiveScores) {
        this.replay = replay;
        this.replayReason = replayReason;
        this.escapedPlayerIds = Collections.unmodifiableList(new ArrayList<>(escapedPlayerIds));
        this.refundEscapees = refundEscapees;
        this.winnerIds = Collections.unmodifiableList(new ArrayList<>(winnerIds));
        this.effectiveScores = Collections.unmodifiableMap(new LinkedHashMap<>(effectiveScores));
    }

    /** true 면 승자 없이 판을 다시 한다. */
    public boolean isReplay() {
        return replay;
    }

    public String getReplayReason() {
        return replayReason;
    }

    public List<Integer> getEscapedPlayerIds() {
        return escapedPlayerIds;
    }

    /** true 면 탈출자에게 본인 베팅금을 돌려준다. */
    public boolean isRefundEscapees() {
        return refundEscapees;
    }

    /** 동점이면 여러 명. 재경기이거나 전원 탈출이면 비어 있다. */
    public List<Integer> getWinnerIds() {
        return winnerIds;
    }

    /** 승부에 남은 사람이 한 명도 없으면 true (전원 탈출). */
    public boolean isAllEscaped() {
        return !replay && winnerIds.isEmpty();
    }

    /** 승부 비교에 쓴 점수(원점수 x10, 땡잡이 보정 포함). 없으면 -1. */
    public int getEffectiveScore10(int playerId) {
        Integer v = effectiveScores.get(playerId);
        return v == null ? -1 : v;
    }
}
