package com.seotda.godhand.ai;

/** AI 캐릭터 6명. 이름과 성격(전략 수치)을 가진다. */
public enum AiCharacter {
    AGWI("아귀", "공격적인 압박형", new AiProfile(0.85, 0.25, 0.80, 0.40)),
    JJAKGWI("짝귀", "패턴을 읽는 분석형", new AiProfile(0.45, 0.10, 0.40, 0.90)),
    PYEONGGYEONGJANG("평경장", "확률 계산형", new AiProfile(0.40, 0.05, 0.30, 0.70)),
    GONI("고니", "역심리 블러핑형", new AiProfile(0.60, 0.45, 0.60, 0.85)),
    GWAKCHEOLYONG("곽철용", "호탕한 승부사", new AiProfile(0.70, 0.30, 0.90, 0.30)),
    JEONGMADAM("정마담", "약점을 파고드는 형", new AiProfile(0.55, 0.35, 0.50, 0.80));

    private final String label;
    private final String description;
    private final AiProfile profile;

    AiCharacter(String label, String description, AiProfile profile) {
        this.label = label;
        this.description = description;
        this.profile = profile;
    }

    public String getLabel() {
        return label;
    }

    public String getDescription() {
        return description;
    }

    public AiProfile getProfile() {
        return profile;
    }
}
