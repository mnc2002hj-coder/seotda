package com.seotda.godhand.model;

/** 게임 참가자(사람 또는 AI). UI/AI 로직은 포함하지 않는다. */
public class Player {

    private final int id;
    private final String name;
    private final PlayerType type;
    private final Hand hand = new Hand();

    private long chips;
    private boolean folded;
    private boolean loanUsed;
    private long loanDebt;
    private long betThisRound;
    private long totalBetThisGame;

    public Player(int id, String name, PlayerType type, long startingChips) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.chips = startingChips;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public PlayerType getType() {
        return type;
    }

    public boolean isHuman() {
        return type == PlayerType.HUMAN;
    }

    public Hand getHand() {
        return hand;
    }

    public long getChips() {
        return chips;
    }

    public void addChips(long amount) {
        if (amount < 0) throw new IllegalArgumentException("amount < 0");
        chips += amount;
    }

    /**
     * 칩을 차감한다. 보유금보다 크면 보유금 전부만 차감(올인)하고 실제 차감액을 돌려준다.
     */
    public long removeChips(long amount) {
        if (amount < 0) throw new IllegalArgumentException("amount < 0");
        long taken = Math.min(amount, chips);
        chips -= taken;
        betThisRound += taken;
        totalBetThisGame += taken;
        return taken;
    }

    public boolean isFolded() {
        return folded;
    }

    public void fold() {
        folded = true;
    }

    public boolean isLoanUsed() {
        return loanUsed;
    }

    public void markLoanUsed() {
        loanUsed = true;
    }

    /** 대출을 받는다. 이미 받았으면 false. 갚아야 할 금액은 loanDebt 에 기록된다. */
    public boolean takeLoan(long amount) {
        if (loanUsed) return false;
        loanUsed = true;
        loanDebt = amount;
        chips += amount;
        return true;
    }

    public long getLoanDebt() {
        return loanDebt;
    }

    public long getBetThisRound() {
        return betThisRound;
    }

    public long getTotalBetThisGame() {
        return totalBetThisGame;
    }

    /** 베팅 라운드가 바뀔 때 호출. */
    public void resetRoundBet() {
        betThisRound = 0;
    }

    /** 새 판(핸드) 시작 시 호출. 대출 사용 여부와 부채는 유지한다. */
    public void resetForNewHand() {
        hand.clear();
        folded = false;
        betThisRound = 0;
        totalBetThisGame = 0;
    }
}
