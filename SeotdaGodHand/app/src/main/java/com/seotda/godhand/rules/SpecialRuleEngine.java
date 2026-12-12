package com.seotda.godhand.rules;

import com.seotda.godhand.model.Card;
import com.seotda.godhand.rules.rule.DdangCatcherRule;
import com.seotda.godhand.rules.rule.EscapeRule;
import com.seotda.godhand.rules.rule.GusaRule;
import com.seotda.godhand.rules.rule.SeryukRule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 일반 판정(HandEvaluator) 위에 특수 규칙을 우선 적용하는 독립 판정 엔진.
 * 규칙은 priority 순으로 검사하며, 처음 일치한 규칙 하나만 적용한다.
 */
public class SpecialRuleEngine {

    private final List<SpecialRule> rules = new ArrayList<>();

    /** 기본 4개 규칙(탈출, 구사, 땡잡이, 세륙)이 등록된 엔진. */
    public static SpecialRuleEngine createDefault() {
        SpecialRuleEngine engine = new SpecialRuleEngine();
        engine.register(new EscapeRule());
        engine.register(new GusaRule());
        engine.register(new DdangCatcherRule());
        engine.register(new SeryukRule());
        return engine;
    }

    public void register(SpecialRule rule) {
        rules.add(rule);
        Collections.sort(rules, new Comparator<SpecialRule>() {
            @Override
            public int compare(SpecialRule x, SpecialRule y) {
                return Integer.compare(x.getPriority(), y.getPriority());
            }
        });
    }

    public List<SpecialRule> getRules() {
        return Collections.unmodifiableList(rules);
    }

    /** 카드 2장 판정. 특수 규칙이 일치하면 그 결과를, 아니면 일반 결과를 돌려준다. */
    public HandResult evaluate(Card a, Card b, RuleConfig config) {
        HandResult base = HandEvaluator.evaluate(a, b);
        for (SpecialRule rule : rules) {
            if (rule.isEnabled(config) && rule.matches(a, b)) {
                return rule.apply(base, config);
            }
        }
        return base;
    }

    /**
     * 가능한 모든 2장 조합의 판정. 2장이면 1개, 3장이면 3개.
     * 3장 섯다에서 특수 족보를 인정하지 않는 설정이면 특수 규칙 없이 판정한다.
     * 어떤 조합을 낼지는 플레이어/AI가 이 목록에서 고른다.
     */
    public List<HandResult> evaluateAllPairs(List<Card> cards, RuleConfig config) {
        if (cards.size() < 2) {
            throw new IllegalArgumentException("카드가 2장 이상 필요합니다.");
        }
        boolean useSpecials = cards.size() == 2 || config.isThreeCardSpecialsAllowed();
        List<HandResult> out = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) {
            for (int j = i + 1; j < cards.size(); j++) {
                Card a = cards.get(i);
                Card b = cards.get(j);
                out.add(useSpecials ? evaluate(a, b, config) : HandEvaluator.evaluate(a, b));
            }
        }
        return out;
    }

    /**
     * 점수가 가장 높은 조합. 점수가 같으면 특수 효과가 있는 조합을 우선한다.
     * 땡잡이처럼 상대 패에 따라 가치가 달라지는 선택은 점수만으로 정할 수 없으므로,
     * 플레이어/AI는 evaluateAllPairs() 로 직접 고를 수 있다.
     */
    public HandResult evaluateBest(List<Card> cards, RuleConfig config) {
        HandResult best = null;
        for (HandResult r : evaluateAllPairs(cards, config)) {
            if (best == null
                    || r.getScore() > best.getScore()
                    || (r.getScore() == best.getScore()
                    && r.getEffect() != SpecialEffect.NONE
                    && best.getEffect() == SpecialEffect.NONE)) {
                best = r;
            }
        }
        return best;
    }
}
