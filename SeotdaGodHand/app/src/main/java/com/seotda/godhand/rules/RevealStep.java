package com.seotda.godhand.rules;

/** 카드 공개 한 단계. 공개 순서대로 하나씩 UI 에 전달된다. */
public final class RevealStep {

    private final int playerId;
    private final HandResult result;
    private final boolean resolvedAtEnd;
    private final String animationKey;

    public RevealStep(int playerId, HandResult result) {
        this.playerId = playerId;
        this.result = result;
        this.resolvedAtEnd = result.getEffect() == SpecialEffect.REPLAY
                || result.getEffect() == SpecialEffect.CATCH_DDANG;
        this.animationKey = computeAnimationKey(result);
    }

    private static String computeAnimationKey(HandResult r) {
        switch (r.getEffect()) {
            case ESCAPE:
                return "ESCAPE";
            case REPLAY:
                return "REPLAY";
            case CATCH_DDANG:
                return "CATCH_DDANG";
            default:
                break;
        }
        if (r.isGwangDdang()) return "GWANGDDANG";
        if (r.isDdang() && r.getDdangMonth() == 10) return "JANGDDANG";
        if (r.isDdang()) return "DDANG";
        return "NORMAL";
    }

    public int getPlayerId() {
        return playerId;
    }

    public HandResult getResult() {
        return result;
    }

    /** true 면 다른 사람의 패가 모두 공개된 뒤에야 효과가 확정된다(땡잡이, 재경기). */
    public boolean isResolvedAtEnd() {
        return resolvedAtEnd;
    }

    /** UI 가 어떤 애니메이션을 재생할지 고르는 키. */
    public String getAnimationKey() {
        return animationKey;
    }
}
