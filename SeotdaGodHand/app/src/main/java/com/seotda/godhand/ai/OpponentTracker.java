package com.seotda.godhand.ai;

import com.seotda.godhand.betting.BettingAction;

import java.util.HashMap;
import java.util.Map;

/** 플레이어별 베팅 행동을 기록해 레이즈 성향을 추정한다. */
public class OpponentTracker {

    private final Map<Integer, int[]> stats = new HashMap<>();

    // 인덱스: 0=레이즈(하프), 1=삥, 2=콜, 3=다이
    public void record(int playerId, BettingAction action) {
        int[] s = stats.get(playerId);
        if (s == null) {
            s = new int[4];
            stats.put(playerId, s);
        }
        switch (action) {
            case HALF:
                s[0]++;
                break;
            case BING:
                s[1]++;
                break;
            case CALL:
                s[2]++;
                break;
            case DIE:
                s[3]++;
                break;
            default:
                break;
        }
    }

    /** 0~1. 높을수록 자주 베팅/레이즈하는 플레이어. 기록이 적으면 0.5 근처. */
    public double raiseRate(int playerId) {
        int[] s = stats.get(playerId);
        if (s == null) return 0.5;
        int total = s[0] + s[1] + s[2] + s[3];
        return (s[0] + 0.5 * s[1] + 0.5) / (total + 2.0);
    }
}
