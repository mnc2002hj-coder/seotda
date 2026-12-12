package com.seotda.godhand.ai;

import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.model.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** AI 가 한 번 판단하는 데 필요한 상황 정보. */
public final class AiContext {

    public final List<Card> knownCards;
    public final int cardsPerHand;
    public final int opponents;
    public final long toCall;
    public final long pot;
    public final long chips;
    public final List<BettingAction> legal;
    public final int round;
    public final int lastRaiserId;
    public final long bingAmount;
    public final AiProfile profile;

    public AiContext(List<Card> knownCards, int cardsPerHand, int opponents, long toCall,
                     long pot, long chips, List<BettingAction> legal, int round,
                     int lastRaiserId, long bingAmount, AiProfile profile) {
        this.knownCards = Collections.unmodifiableList(new ArrayList<>(knownCards));
        this.cardsPerHand = cardsPerHand;
        this.opponents = opponents;
        this.toCall = toCall;
        this.pot = pot;
        this.chips = chips;
        this.legal = Collections.unmodifiableList(new ArrayList<>(legal));
        this.round = round;
        this.lastRaiserId = lastRaiserId;
        this.bingAmount = bingAmount;
        this.profile = profile;
    }
}
