package com.seotda.godhand.betting;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** 판돈. 플레이어별 이번 판 기여금과, 재경기로 넘어온 이월금(carry)을 관리한다. */
public class Pot {

    private final Map<Integer, Long> contributions = new LinkedHashMap<>();
    private long carry;

    public void add(int playerId, long amount) {
        if (amount <= 0) return;
        Long old = contributions.get(playerId);
        contributions.put(playerId, (old == null ? 0L : old) + amount);
    }

    public long contribution(int playerId) {
        Long v = contributions.get(playerId);
        return v == null ? 0L : v;
    }

    public Map<Integer, Long> getContributions() {
        return Collections.unmodifiableMap(contributions);
    }

    public long getCarry() {
        return carry;
    }

    public void setCarry(long carry) {
        this.carry = carry;
    }

    public long total() {
        long sum = carry;
        for (long v : contributions.values()) {
            sum += v;
        }
        return sum;
    }

    public void clearContributions() {
        contributions.clear();
    }
}
