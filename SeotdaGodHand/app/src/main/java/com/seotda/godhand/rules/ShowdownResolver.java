package com.seotda.godhand.rules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 모든 패가 공개된 뒤 승부를 판정한다. 일반 비교보다 특수 효과를 먼저 처리한다.
 *
 * 처리 순서
 *  1. 탈출(ESCAPE) 보유자를 승부에서 제외
 *  2. 점수 계산: 원점수 x10, 땡잡이는 잡을 수 있는 땡 중 최고점 x10 + 5
 *  3. 재경기(REPLAY) 조건 검사 (다른 참가자 최고점이 임계값 이하인가)
 *  4. 최고점 승자 결정 (동점이면 복수)
 *
 * 다이한 플레이어는 contestants 에 넣지 않는다. 한 명만 남은 판은 공개 없이 종료된다.
 */
public final class ShowdownResolver {

    private ShowdownResolver() {
    }

    public static ShowdownResult resolve(List<Contestant> contestants, RuleConfig config) {
        boolean refund = config.getEscapeMode() == RuleConfig.EscapeMode.REFUND_OWN_BET;

        List<Integer> escaped = new ArrayList<>();
        List<Contestant> remaining = new ArrayList<>();
        for (Contestant c : contestants) {
            if (c.getResult().getEffect() == SpecialEffect.ESCAPE) {
                escaped.add(c.getPlayerId());
            } else {
                remaining.add(c);
            }
        }

        Map<Integer, Integer> eff = new LinkedHashMap<>();
        if (remaining.isEmpty()) {
            return new ShowdownResult(false, "", escaped, refund, new ArrayList<Integer>(), eff);
        }

        for (Contestant c : remaining) {
            eff.put(c.getPlayerId(), c.getResult().getScore() * 10);
        }

        List<Integer> caughtCatchers = new ArrayList<>();
        for (Contestant c : remaining) {
            if (c.getResult().getEffect() != SpecialEffect.CATCH_DDANG) continue;
            int best = -1;
            for (Contestant o : remaining) {
                if (o == c) continue;
                HandResult r = o.getResult();
                if (r.isDdang() && r.getDdangMonth() <= config.getCatchMaxMonth()) {
                    best = Math.max(best, r.getScore());
                }
            }
            if (best >= 0) {
                eff.put(c.getPlayerId(), best * 10 + 5);
                caughtCatchers.add(c.getPlayerId());
            }
        }

        int limit = config.getReplayThresholdScore() * 10 + 9;
        for (Contestant c : remaining) {
            if (c.getResult().getEffect() != SpecialEffect.REPLAY) continue;
            if (config.isCatcherBlocksGusaReplay() && !caughtCatchers.isEmpty()) continue;
            boolean hasOther = false;
            int otherMax = -1;
            for (Contestant o : remaining) {
                if (o == c) continue;
                hasOther = true;
                otherMax = Math.max(otherMax, eff.get(o.getPlayerId()));
            }
            if (hasOther && otherMax <= limit) {
                return new ShowdownResult(true, c.getResult().getLabel() + " 재경기",
                        escaped, refund, new ArrayList<Integer>(), eff);
            }
        }

        int top = -1;
        for (Contestant c : remaining) {
            top = Math.max(top, eff.get(c.getPlayerId()));
        }
        List<Integer> winners = new ArrayList<>();
        for (Contestant c : remaining) {
            if (eff.get(c.getPlayerId()) == top) {
                winners.add(c.getPlayerId());
            }
        }
        return new ShowdownResult(false, "", escaped, refund, winners, eff);
    }
}
