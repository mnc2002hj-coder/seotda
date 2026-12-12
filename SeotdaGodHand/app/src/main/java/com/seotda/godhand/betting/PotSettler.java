package com.seotda.godhand.betting;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 판돈 정산. 올인으로 생기는 사이드 팟을 계산해 승자에게 나눠 준다.
 * 다이한 사람이 낸 돈은 판돈에 남고, 탈출(환급)한 사람은 본인 베팅금을 돌려받는다.
 */
public final class PotSettler {

    public static final class SettleResult {
        private final Map<Integer, Long> payouts;
        private final long carryOver;

        SettleResult(Map<Integer, Long> payouts, long carryOver) {
            this.payouts = Collections.unmodifiableMap(payouts);
            this.carryOver = carryOver;
        }

        public Map<Integer, Long> getPayouts() {
            return payouts;
        }

        public long getPayout(int playerId) {
            Long v = payouts.get(playerId);
            return v == null ? 0L : v;
        }

        /** 받을 사람이 없어 다음 판으로 넘어가는 금액. */
        public long getCarryOver() {
            return carryOver;
        }
    }

    private PotSettler() {
    }

    /**
     * @param eligibleIds 승부에 남은(다이·탈출하지 않은) 플레이어 id
     * @param scores      id별 비교 점수(클수록 강함)
     * @param refund      true 면 escapedIds 에게 본인 기여금을 돌려준다
     */
    public static SettleResult settle(Pot pot, Collection<Integer> eligibleIds,
                                      Map<Integer, Integer> scores, boolean refund,
                                      Collection<Integer> escapedIds) {
        Map<Integer, Long> contrib = new LinkedHashMap<>(pot.getContributions());
        Map<Integer, Long> payouts = new LinkedHashMap<>();

        if (refund) {
            for (int id : escapedIds) {
                Long c = contrib.get(id);
                if (c != null && c > 0) {
                    addTo(payouts, id, c);
                    contrib.put(id, 0L);
                }
            }
        }

        List<Long> levels = new ArrayList<>();
        for (long c : contrib.values()) {
            if (c > 0 && !levels.contains(c)) levels.add(c);
        }
        Collections.sort(levels);

        long carryOut = 0;
        long carryIn = pot.getCarry();
        if (levels.isEmpty()) {
            return new SettleResult(payouts, carryIn);
        }

        long prev = 0;
        boolean first = true;
        for (long level : levels) {
            long amount = 0;
            for (long c : contrib.values()) {
                amount += Math.min(c, level) - Math.min(c, prev);
            }
            if (first) {
                amount += carryIn;
                first = false;
            }
            List<Integer> elig = new ArrayList<>();
            for (int id : eligibleIds) {
                Long c = contrib.get(id);
                if (c != null && c >= level) elig.add(id);
            }
            if (elig.isEmpty()) {
                carryOut += amount;
                prev = level;
                continue;
            }
            int top = Integer.MIN_VALUE;
            for (int id : elig) {
                Integer s = scores.get(id);
                top = Math.max(top, s == null ? 0 : s);
            }
            List<Integer> winners = new ArrayList<>();
            for (int id : elig) {
                Integer s = scores.get(id);
                if ((s == null ? 0 : s) == top) winners.add(id);
            }
            long share = amount / winners.size();
            long rem = amount - share * winners.size();
            for (int i = 0; i < winners.size(); i++) {
                addTo(payouts, winners.get(i), share + (i == 0 ? rem : 0));
            }
            prev = level;
        }
        return new SettleResult(payouts, carryOut);
    }

    private static void addTo(Map<Integer, Long> map, int id, long amount) {
        Long old = map.get(id);
        map.put(id, (old == null ? 0L : old) + amount);
    }
}
