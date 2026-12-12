package com.seotda.godhand.ai;

/** AI 난이도. 시뮬레이션 횟수(정확도), 판단 노이즈(실수), 상대 읽기 정확도를 조절한다. */
public enum AiDifficulty {
    EASY("쉬움", 50, 0.15, 0.4),
    NORMAL("보통", 120, 0.07, 0.8),
    HARD("어려움", 250, 0.02, 1.0);

    private final String label;
    private final int samples;
    private final double noise;
    private final double readScale;

    AiDifficulty(String label, int samples, double noise, double readScale) {
        this.label = label;
        this.samples = samples;
        this.noise = noise;
        this.readScale = readScale;
    }

    public String getLabel() {
        return label;
    }

    public int getSamples() {
        return samples;
    }

    public double getNoise() {
        return noise;
    }

    public double getReadScale() {
        return readScale;
    }
}
