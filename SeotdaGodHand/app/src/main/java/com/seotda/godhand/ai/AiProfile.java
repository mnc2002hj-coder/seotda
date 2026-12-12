package com.seotda.godhand.ai;

/** AI 성격 수치(모두 0~1). */
public final class AiProfile {

    private final double aggression;
    private final double bluff;
    private final double risk;
    private final double observation;

    /**
     * @param aggression  클수록 낮은 승률에서도 레이즈한다
     * @param bluff       블러핑 빈도
     * @param risk        클수록 불리한 판돈 배당에서도 콜한다
     * @param observation 클수록 상대 베팅 패턴을 판단에 많이 반영한다
     */
    public AiProfile(double aggression, double bluff, double risk, double observation) {
        this.aggression = aggression;
        this.bluff = bluff;
        this.risk = risk;
        this.observation = observation;
    }

    public static AiProfile balanced() {
        return new AiProfile(0.5, 0.2, 0.5, 0.6);
    }

    public double getAggression() {
        return aggression;
    }

    public double getBluff() {
        return bluff;
    }

    public double getRisk() {
        return risk;
    }

    public double getObservation() {
        return observation;
    }
}
