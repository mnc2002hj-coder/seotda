package com.seotda.godhand.game;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 한 판의 결과. */
public final class HandOutcome {

    public enum Type {
        /** 한 명만 남아 공개 없이 종료. */
        UNCONTESTED,
        /** 카드 공개 후 승부. */
        SHOWDOWN,
        /** 재경기. 판돈은 다음 판으로 이월. */
        REPLAY,
        /** 남은 사람이 전원 탈출. */
        ALL_ESCAPED
    }

    private final Type type;
    private final List<Integer> winnerIds;
    private final Map<Integer, Long> netChanges;
    private final long carryOver;
    private final String summary;

    public HandOutcome(Type type, List<Integer> winnerIds, Map<Integer, Long> netChanges,
                       long carryOver, String summary) {
        this.type = type;
        this.winnerIds = Collections.unmodifiableList(winnerIds);
        this.netChanges = Collections.unmodifiableMap(netChanges);
        this.carryOver = carryOver;
        this.summary = summary;
    }

    public Type getType() {
        return type;
    }

    public List<Integer> getWinnerIds() {
        return winnerIds;
    }

    /** 이번 판에서 플레이어별로 늘거나 줄어든 금액(받은 돈 - 낸 돈). */
    public Map<Integer, Long> getNetChanges() {
        return netChanges;
    }

    public long getNetChange(int playerId) {
        Long v = netChanges.get(playerId);
        return v == null ? 0L : v;
    }

    public long getCarryOver() {
        return carryOver;
    }

    public String getSummary() {
        return summary;
    }
}
