package com.seotda.godhand.ai;

import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.Deck;
import com.seotda.godhand.rules.Contestant;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.ShowdownResolver;
import com.seotda.godhand.rules.ShowdownResult;
import com.seotda.godhand.rules.SpecialEffect;
import com.seotda.godhand.rules.SpecialRuleEngine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * AI 판단 엔진.
 *
 * 1) 내 패 + 모르는 카드를 무작위로 채워 가며 승부를 시뮬레이션해 승률(equity)을 구한다.
 *    특수 족보(탈출, 구사, 땡잡이, 세륙)는 실제 판정 엔진을 그대로 써서 자동 반영된다.
 * 2) 상대의 레이즈 성향, 판돈 배당, 남은 자금, 성격 수치, 블러핑 확률을 반영해 행동을 정한다.
 */
public class AiBrain {

    private final SpecialRuleEngine ruleEngine;
    private final RuleConfig config;
    private final AiDifficulty difficulty;
    private final Random random;
    private final OpponentTracker tracker;
    private final List<Card> allCards = new ArrayList<>();

    public AiBrain(SpecialRuleEngine ruleEngine, RuleConfig config, AiDifficulty difficulty,
                   Random random, OpponentTracker tracker) {
        this.ruleEngine = ruleEngine;
        this.config = config;
        this.difficulty = difficulty;
        this.random = random;
        this.tracker = tracker;
        Deck deck = new Deck(new Random(0));
        while (deck.remaining() > 0) {
            allCards.add(deck.draw());
        }
    }

    /** 내 승률 추정(0~1). 동점은 나눠 가진 것으로 계산하고, 재경기는 공평한 몫으로 본다. */
    public double estimateEquity(List<Card> known, int cardsPerHand, int opponents, int samples) {
        List<Card> unseen = new ArrayList<>();
        for (Card c : allCards) {
            boolean seen = false;
            for (Card k : known) {
                // id 가 아니라 월+종류로 비교해, 다른 경로로 만든 카드 객체도 같은 카드로 취급한다.
                if (k.getMonth() == c.getMonth() && k.getType() == c.getType()) {
                    seen = true;
                    break;
                }
            }
            if (!seen) unseen.add(c);
        }
        int needOwn = Math.max(0, cardsPerHand - known.size());
        int opp = Math.max(1, opponents);
        while (opp > 1 && needOwn + opp * cardsPerHand > unseen.size()) {
            opp--;
        }

        double sum = 0;
        for (int s = 0; s < samples; s++) {
            Collections.shuffle(unseen, random);
            int idx = 0;
            List<Card> own = new ArrayList<>(known);
            for (int k = 0; k < needOwn; k++) {
                own.add(unseen.get(idx++));
            }
            List<Contestant> cs = new ArrayList<>();
            cs.add(new Contestant(0, ruleEngine.evaluateBest(own, config)));
            for (int o = 0; o < opp; o++) {
                List<Card> oc = new ArrayList<>();
                for (int k = 0; k < cardsPerHand; k++) {
                    oc.add(unseen.get(idx++));
                }
                cs.add(new Contestant(o + 1, ruleEngine.evaluateBest(oc, config)));
            }
            sum += share(ShowdownResolver.resolve(cs, config), opp + 1);
        }
        return sum / samples;
    }

    private static double share(ShowdownResult sr, int players) {
        if (sr.isReplay()) return 1.0 / players;
        if (sr.getEscapedPlayerIds().contains(0)) return 0;
        if (sr.getWinnerIds().contains(0)) return 1.0 / sr.getWinnerIds().size();
        return 0;
    }

    public BettingAction decide(AiContext c) {
        List<BettingAction> legal = c.legal;
        AiProfile prof = c.profile;

        // 패가 다 보이고 탈출 패(환급 방식)면 손해 볼 일이 없으니 끝까지 따라간다.
        if (c.knownCards.size() >= c.cardsPerHand
                && config.getEscapeMode() == RuleConfig.EscapeMode.REFUND_OWN_BET) {
            HandResult best = ruleEngine.evaluateBest(c.knownCards, config);
            if (best.getEffect() == SpecialEffect.ESCAPE) {
                return BettingAction.CALL;
            }
        }

        int n = Math.max(1, c.opponents);
        double fair = 1.0 / (n + 1);
        double eq = estimateEquity(c.knownCards, c.cardsPerHand, n, difficulty.getSamples());
        eq += random.nextGaussian() * difficulty.getNoise();

        // 상대 읽기: 평소 베팅이 적은 사람이 레이즈하면 더 위협적으로 본다.
        if (c.lastRaiserId >= 0 && c.toCall > 0) {
            double credibility = 1.0 - tracker.raiseRate(c.lastRaiserId);
            double roundWeight = c.round == 2 ? 1.0 : 0.5;
            eq -= prof.getObservation() * difficulty.getReadScale() * credibility * 0.12 * roundWeight;
        }
        eq = Math.max(0, Math.min(1, eq));

        double strongThreshold = Math.min(0.92, fair + 0.30 - 0.15 * prof.getAggression());
        boolean strong = eq >= strongThreshold;

        double bluffChance = prof.getBluff() * (c.toCall == 0 ? 0.8 : 0.35) * (c.round == 2 ? 0.7 : 1.0);
        boolean bluff = !strong && random.nextDouble() < bluffChance;

        boolean canBing = legal.contains(BettingAction.BING);
        boolean canHalf = legal.contains(BettingAction.HALF);

        if (c.toCall == 0) {
            if (strong || bluff) {
                if (canBing) return BettingAction.BING;
                if (canHalf) return BettingAction.HALF;
            }
            return BettingAction.CALL;
        }

        double potOdds = c.toCall / (double) (c.pot + c.toCall);
        boolean callOk = eq >= potOdds * (1.2 - 0.5 * prof.getRisk());
        if (c.toCall <= c.bingAmount && eq >= fair * 0.55) {
            callOk = true;
        }

        if (strong && canHalf && random.nextDouble() < 0.45 + 0.5 * prof.getAggression()) {
            return BettingAction.HALF;
        }
        if (callOk) {
            return BettingAction.CALL;
        }
        if (bluff && canHalf) {
            return BettingAction.HALF;
        }
        return legal.contains(BettingAction.DIE) ? BettingAction.DIE : BettingAction.CALL;
    }
}
