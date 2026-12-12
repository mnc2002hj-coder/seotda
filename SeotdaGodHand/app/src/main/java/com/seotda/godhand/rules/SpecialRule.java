package com.seotda.godhand.rules;

import com.seotda.godhand.model.Card;

/**
 * 특수 규칙 하나. 새 규칙은 이 인터페이스를 구현해
 * SpecialRuleEngine.register() 로 등록하면 된다.
 */
public interface SpecialRule {

    String getId();

    /** 작을수록 먼저 검사한다. 먼저 일치한 규칙 하나만 적용된다. */
    int getPriority();

    boolean isEnabled(RuleConfig config);

    boolean matches(Card a, Card b);

    /** 일반 판정 결과(base)를 특수 규칙 결과로 바꾼 새 HandResult 를 돌려준다. */
    HandResult apply(HandResult base, RuleConfig config);
}
