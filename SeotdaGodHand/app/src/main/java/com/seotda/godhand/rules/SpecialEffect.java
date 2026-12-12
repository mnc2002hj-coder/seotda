package com.seotda.godhand.rules;

/** 특수 족보가 승부에 미치는 효과. */
public enum SpecialEffect {
    /** 효과 없음. */
    NONE,
    /** 8광+2: 승부에서 빠지고 탈출한다. */
    ESCAPE,
    /** 구사(4+9) 등: 조건이 맞으면 판을 다시 한다. */
    REPLAY,
    /** 땡잡이(3광+7): 땡을 잡는다. 다른 사람 패가 모두 공개되어야 확정된다. */
    CATCH_DDANG
}
