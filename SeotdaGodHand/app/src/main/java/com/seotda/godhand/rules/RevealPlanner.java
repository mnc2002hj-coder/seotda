package com.seotda.godhand.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 딜러 다음 플레이어부터 시계 방향으로 공개 순서를 만든다. */
public final class RevealPlanner {

    private RevealPlanner() {
    }

    /**
     * @param seatOrderPlayerIds 자리 순서대로 나열한 전체 플레이어 id (다이한 사람 포함)
     * @param dealerPlayerId     딜러의 id
     * @param activeResults      다이하지 않은 플레이어의 판정 결과
     * @return 공개 순서대로 정렬된 단계 목록 (딜러는 가장 마지막)
     */
    public static List<RevealStep> plan(List<Integer> seatOrderPlayerIds, int dealerPlayerId,
                                        Map<Integer, HandResult> activeResults) {
        int n = seatOrderPlayerIds.size();
        int dealerIndex = seatOrderPlayerIds.indexOf(dealerPlayerId);
        if (dealerIndex < 0) {
            throw new IllegalArgumentException("딜러가 자리 목록에 없습니다: " + dealerPlayerId);
        }
        List<RevealStep> steps = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            int id = seatOrderPlayerIds.get((dealerIndex + i) % n);
            HandResult r = activeResults.get(id);
            if (r != null) {
                steps.add(new RevealStep(id, r));
            }
        }
        return steps;
    }
}
