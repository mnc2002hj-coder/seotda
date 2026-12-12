package com.seotda.godhand.betting;

import com.seotda.godhand.model.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 베팅 라운드 1회를 진행한다. UI/AI 와 무관한 순수 규칙 클래스.
 *
 * - 삥: 아직 아무도 베팅하지 않았을 때만 가능. 고정 금액(bingAmount).
 * - 콜: 현재 베팅액에 맞춤. 낼 돈이 없으면 체크, 보유금이 모자라면 올인 콜.
 * - 하프: 콜 + 판돈의 절반(최소 bingAmount)을 올린다. 라운드당 maxRaises 회까지.
 * - 다이: 낼 돈이 있을 때만 가능.
 */
public class BettingManager {

    private final Pot pot;
    private final long bingAmount;
    private final int maxRaises;
    private final long rounding;

    private List<Player> order = new ArrayList<>();
    private final Map<Integer, Boolean> acted = new HashMap<>();
    private long currentBet;
    private int raises;
    private int lastRaiserId = -1;
    private int cursor = -1;
    private Player current;

    public BettingManager(Pot pot, long bingAmount, int maxRaises, long rounding) {
        this.pot = pot;
        this.bingAmount = bingAmount;
        this.maxRaises = maxRaises;
        this.rounding = Math.max(1, rounding);
    }

    /** orderedPlayers: 행동 순서대로 정렬된, 다이하지 않은 플레이어들. */
    public void startRound(List<Player> orderedPlayers) {
        order = new ArrayList<>(orderedPlayers);
        acted.clear();
        currentBet = 0;
        raises = 0;
        lastRaiserId = -1;
        for (Player p : order) {
            p.resetRoundBet();
            acted.put(p.getId(), false);
        }
        cursor = -1;
        current = null;
        advance();
    }

    private boolean needsAction(Player p) {
        if (p.isFolded() || p.getChips() == 0) return false;
        return !acted.get(p.getId()) || p.getBetThisRound() < currentBet;
    }

    private void advance() {
        int n = order.size();
        for (int i = 1; i <= n; i++) {
            int idx = (cursor + i) % n;
            Player p = order.get(idx);
            if (needsAction(p)) {
                cursor = idx;
                current = p;
                return;
            }
        }
        current = null;
    }

    public boolean isRoundOver() {
        return current == null;
    }

    public Player getCurrentPlayer() {
        return current;
    }

    public long getCurrentBet() {
        return currentBet;
    }

    public int getLastRaiserId() {
        return lastRaiserId;
    }

    public long getBingAmount() {
        return bingAmount;
    }

    public long getAmountToCall(Player p) {
        return Math.max(0, currentBet - p.getBetThisRound());
    }

    /** 하프로 올리는 금액(콜 금액 제외). */
    public long getHalfRaiseAmount(Player p) {
        long potAfterCall = pot.total() + getAmountToCall(p);
        long half = ((potAfterCall / 2 + rounding - 1) / rounding) * rounding;
        return Math.max(bingAmount, half);
    }

    public List<BettingAction> legalActions(Player p) {
        List<BettingAction> out = new ArrayList<>();
        if (p != current) return out;
        long toCall = getAmountToCall(p);
        if (currentBet == 0 && p.getChips() > 0) out.add(BettingAction.BING);
        out.add(BettingAction.CALL);
        if (raises < maxRaises && p.getChips() > toCall) out.add(BettingAction.HALF);
        if (toCall > 0) out.add(BettingAction.DIE);
        return out;
    }

    /** 행동을 적용하고 이번에 낸 금액을 돌려준다. */
    public long apply(Player p, BettingAction action) {
        if (p != current) {
            throw new IllegalStateException("지금은 " + p.getName() + "의 차례가 아닙니다.");
        }
        if (!legalActions(p).contains(action)) {
            throw new IllegalArgumentException("불가능한 행동: " + action);
        }
        long toCall = getAmountToCall(p);
        long paid = 0;
        switch (action) {
            case DIE:
                p.fold();
                break;
            case CALL:
                paid = p.removeChips(toCall);
                break;
            case BING:
                paid = p.removeChips(bingAmount);
                if (p.getBetThisRound() > currentBet) {
                    currentBet = p.getBetThisRound();
                    lastRaiserId = p.getId();
                    markOthersUnacted(p);
                }
                break;
            case HALF:
                paid = p.removeChips(toCall + getHalfRaiseAmount(p));
                if (p.getBetThisRound() > currentBet) {
                    currentBet = p.getBetThisRound();
                    raises++;
                    lastRaiserId = p.getId();
                    markOthersUnacted(p);
                }
                break;
            default:
                break;
        }
        pot.add(p.getId(), paid);
        acted.put(p.getId(), true);
        advance();
        return paid;
    }

    private void markOthersUnacted(Player raiser) {
        for (Player o : order) {
            if (o != raiser && !o.isFolded() && o.getChips() > 0) {
                acted.put(o.getId(), false);
            }
        }
    }
}
