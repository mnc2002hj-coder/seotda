package com.seotda.godhand.game;

/** 게임 진행 단계(상태머신). */
public enum Phase {
    /** 새 판 시작 대기. */
    READY,
    /** 사람 플레이어가 돈이 부족해 대출 여부를 정해야 한다. */
    NEED_LOAN,
    BETTING_1,
    BETTING_2,
    /** 3장 섯다에서 사람이 낼 2장을 고른다. */
    PAIR_SELECT,
    /** 카드 순차 공개 중. */
    SHOWDOWN,
    HAND_OVER,
    GAME_OVER
}
