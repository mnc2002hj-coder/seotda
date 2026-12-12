package com.seotda.godhand.game;

import com.seotda.godhand.ai.AiCharacter;
import com.seotda.godhand.ai.AiDifficulty;
import com.seotda.godhand.model.GameMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 게임 시작 전에 정하는 설정. 시작 후에는 바꾸지 않는다. */
public class GameSettings {

    private GameMode mode = GameMode.TWO_CARD;
    private int playerCount = 4;
    private AiDifficulty difficulty = AiDifficulty.NORMAL;
    private List<AiCharacter> opponents = new ArrayList<>();

    private long startingChips = 1000000L;
    private long ante = 10000L;
    private long bingAmount = 10000L;
    private long loanAmount = 500000L;
    private int maxRaisesPerRound = 3;
    private long chipRounding = 1000L;

    public GameMode getMode() {
        return mode;
    }

    public void setMode(GameMode mode) {
        this.mode = mode;
    }

    public int getPlayerCount() {
        return playerCount;
    }

    public void setPlayerCount(int playerCount) {
        this.playerCount = Math.max(3, Math.min(5, playerCount));
    }

    public AiDifficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(AiDifficulty difficulty) {
        this.difficulty = difficulty;
    }

    public void setOpponents(List<AiCharacter> opponents) {
        this.opponents = new ArrayList<>(opponents);
    }

    public long getStartingChips() {
        return startingChips;
    }

    public void setStartingChips(long startingChips) {
        this.startingChips = startingChips;
    }

    public long getAnte() {
        return ante;
    }

    public void setAnte(long ante) {
        this.ante = ante;
    }

    public long getBingAmount() {
        return bingAmount;
    }

    public void setBingAmount(long bingAmount) {
        this.bingAmount = bingAmount;
    }

    public long getLoanAmount() {
        return loanAmount;
    }

    public void setLoanAmount(long loanAmount) {
        this.loanAmount = loanAmount;
    }

    public int getMaxRaisesPerRound() {
        return maxRaisesPerRound;
    }

    public void setMaxRaisesPerRound(int maxRaisesPerRound) {
        this.maxRaisesPerRound = maxRaisesPerRound;
    }

    public long getChipRounding() {
        return chipRounding;
    }

    /** 선택한 상대를 (참가자 수 - 1)명에 맞춘다. 모자라면 남은 캐릭터로 무작위 보충한다. */
    public List<AiCharacter> resolveOpponents(Random random) {
        int need = playerCount - 1;
        List<AiCharacter> out = new ArrayList<>();
        for (AiCharacter c : opponents) {
            if (out.size() < need && !out.contains(c)) out.add(c);
        }
        List<AiCharacter> rest = new ArrayList<>();
        Collections.addAll(rest, AiCharacter.values());
        rest.removeAll(out);
        Collections.shuffle(rest, random);
        for (AiCharacter c : rest) {
            if (out.size() >= need) break;
            out.add(c);
        }
        return out;
    }
}
