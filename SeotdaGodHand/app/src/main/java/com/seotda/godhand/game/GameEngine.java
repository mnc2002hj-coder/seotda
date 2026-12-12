package com.seotda.godhand.game;

import com.seotda.godhand.ai.AiBrain;
import com.seotda.godhand.ai.AiCharacter;
import com.seotda.godhand.ai.AiContext;
import com.seotda.godhand.ai.AiProfile;
import com.seotda.godhand.ai.OpponentTracker;
import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.betting.BettingManager;
import com.seotda.godhand.betting.Pot;
import com.seotda.godhand.betting.PotSettler;
import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.Deck;
import com.seotda.godhand.model.GameMode;
import com.seotda.godhand.model.Player;
import com.seotda.godhand.model.PlayerType;
import com.seotda.godhand.rules.Contestant;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RevealPlanner;
import com.seotda.godhand.rules.RevealStep;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.ShowdownResolver;
import com.seotda.godhand.rules.ShowdownResult;
import com.seotda.godhand.rules.SpecialRuleEngine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 게임 전체 진행을 맡는 상태머신. UI(Android)에 의존하지 않는다.
 *
 * 흐름: READY → BETTING_1 → (카드 추가) → BETTING_2 → [PAIR_SELECT] → SHOWDOWN → HAND_OVER → READY ...
 *  - 2장 섯다: 1장 받고 베팅1, 2장째 받고 베팅2
 *  - 3장 섯다: 2장 받고 베팅1, 3장째 받고 베팅2, 이후 2장을 골라 승부
 *  - 한 명만 남으면 공개 없이 바로 HAND_OVER
 *  - 재경기가 나오면 판돈이 다음 판으로 이월되고 딜러는 그대로다.
 *
 * 사람은 id 0 이다. 화면은 상태를 읽고(getXxx) 행동을 넣는(act, selectHumanPair, ...) 방식으로만 연결된다.
 */
public class GameEngine {

    public static final int HUMAN_ID = 0;

    private final GameSettings settings;
    private final RuleConfig ruleConfig;
    private final Random random;
    private final SpecialRuleEngine ruleEngine = SpecialRuleEngine.createDefault();
    private final OpponentTracker tracker = new OpponentTracker();
    private final AiBrain brain;

    private final List<Player> players = new ArrayList<>();
    private final Map<Integer, AiCharacter> characters = new HashMap<>();
    private final Set<Integer> sittingOut = new HashSet<>();
    private final Set<Integer> revealed = new HashSet<>();
    private final Map<Integer, HandResult> chosenResults = new LinkedHashMap<>();
    private final List<String> events = new ArrayList<>();
    private final Pot pot = new Pot();

    private BettingManager betting;
    private Deck deck;
    private Phase phase = Phase.READY;
    private int dealerIndex;
    private int round;
    private int handNumber;
    private long totalLoansGiven;
    private boolean lastWasReplay;
    private HandResult humanChoice;
    private List<RevealStep> revealSteps = new ArrayList<>();
    private HandOutcome outcome;

    public GameEngine(GameSettings settings, RuleConfig ruleConfig, Random random) {
        this.settings = settings;
        this.ruleConfig = ruleConfig;
        this.random = random;
        this.brain = new AiBrain(ruleEngine, ruleConfig, settings.getDifficulty(), random, tracker);
    }

    // ------------------------------------------------------------------ 시작

    public void startGame() {
        players.clear();
        characters.clear();
        sittingOut.clear();
        events.clear();
        pot.clearContributions();
        pot.setCarry(0);
        players.add(new Player(HUMAN_ID, "나", PlayerType.HUMAN, settings.getStartingChips()));
        int id = 1;
        for (AiCharacter c : settings.resolveOpponents(random)) {
            players.add(new Player(id, c.getLabel(), PlayerType.AI, settings.getStartingChips()));
            characters.put(id, c);
            id++;
        }
        dealerIndex = random.nextInt(players.size());
        handNumber = 0;
        totalLoansGiven = 0;
        lastWasReplay = false;
        phase = Phase.READY;
        addEvent("게임을 시작합니다. (" + settings.getMode().getLabel() + ", " + players.size() + "명)");
    }

    public void startHand() {
        if (phase != Phase.READY && phase != Phase.HAND_OVER) {
            throw new IllegalStateException("지금은 새 판을 시작할 수 없습니다: " + phase);
        }
        for (Player p : players) {
            p.resetForNewHand();
        }
        revealed.clear();
        chosenResults.clear();
        revealSteps = new ArrayList<>();
        outcome = null;
        humanChoice = null;
        sittingOut.clear();

        long ante = settings.getAnte();
        Player human = players.get(0);
        for (Player p : players) {
            if (p.getChips() < ante && !p.isHuman() && !p.isLoanUsed()) {
                p.takeLoan(settings.getLoanAmount());
                totalLoansGiven += settings.getLoanAmount();
                addEvent(p.getName() + "이(가) 대출을 받았습니다. (+" + Money.format(settings.getLoanAmount()) + ")");
            }
        }
        if (human.getChips() < ante) {
            if (!human.isLoanUsed()) {
                phase = Phase.NEED_LOAN;
                addEvent("보유금이 부족합니다. 대출을 받을 수 있습니다.");
            } else {
                phase = Phase.GAME_OVER;
                addEvent("보유금이 부족하고 대출도 이미 사용했습니다. 게임이 종료됩니다.");
            }
            return;
        }

        List<Player> playing = new ArrayList<>();
        for (Player p : players) {
            if (p.getChips() >= ante) {
                playing.add(p);
            } else {
                sittingOut.add(p.getId());
                p.fold();
            }
        }
        if (playing.size() < 2) {
            phase = Phase.GAME_OVER;
            addEvent("남은 상대가 없어 게임이 종료됩니다.");
            return;
        }

        handNumber++;
        if (lastWasReplay) {
            if (players.get(dealerIndex).isFolded()) {
                dealerIndex = nextSeatIndex(dealerIndex);
            }
        } else {
            dealerIndex = nextSeatIndex(dealerIndex);
        }
        lastWasReplay = false;

        deck = new Deck(random);
        pot.clearContributions();
        for (Player p : playing) {
            pot.add(p.getId(), p.removeChips(ante));
            p.resetRoundBet();
        }

        int firstDeal = settings.getMode() == GameMode.TWO_CARD ? 1 : 2;
        for (int r = 0; r < firstDeal; r++) {
            for (Player p : orderFromDealer()) {
                p.getHand().add(deck.draw());
            }
        }
        round = 1;
        startBettingRound();
        phase = Phase.BETTING_1;
        addEvent(handNumber + "번째 판 — 딜러: " + players.get(dealerIndex).getName()
                + ", 판돈 " + Money.format(pot.total()));
        afterAction();
    }

    private int nextSeatIndex(int from) {
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            int idx = (from + i) % n;
            if (!players.get(idx).isFolded()) return idx;
        }
        return from;
    }

    private List<Player> orderFromDealer() {
        List<Player> out = new ArrayList<>();
        int n = players.size();
        for (int i = 1; i <= n; i++) {
            Player p = players.get((dealerIndex + i) % n);
            if (!p.isFolded()) out.add(p);
        }
        return out;
    }

    private void startBettingRound() {
        betting = new BettingManager(pot, settings.getBingAmount(),
                settings.getMaxRaisesPerRound(), settings.getChipRounding());
        betting.startRound(orderFromDealer());
    }

    // ------------------------------------------------------------------ 베팅

    public Player getCurrentActor() {
        if (phase != Phase.BETTING_1 && phase != Phase.BETTING_2) return null;
        return betting.getCurrentPlayer();
    }

    public List<BettingAction> getLegalActions(Player p) {
        if (getCurrentActor() != p) return Collections.emptyList();
        return betting.legalActions(p);
    }

    /** p 가 지금 내야 하는 금액(보유금 한도). 0 이면 체크. */
    public long getAmountToCall(Player p) {
        return Math.min(betting.getAmountToCall(p), p.getChips());
    }

    public long getHalfRaiseAmount(Player p) {
        return betting.getHalfRaiseAmount(p);
    }

    public long getBingAmount() {
        return settings.getBingAmount();
    }

    public long getCurrentBet() {
        return betting == null ? 0 : betting.getCurrentBet();
    }

    public void act(Player p, BettingAction action) {
        if (getCurrentActor() != p) {
            throw new IllegalStateException("지금은 " + p.getName() + "의 차례가 아닙니다.");
        }
        long toCall = getAmountToCall(p);
        long paid = betting.apply(p, action);
        tracker.record(p.getId(), action);
        addEvent(p.getName() + ": " + describe(action, paid, toCall));
        afterAction();
    }

    private static String describe(BettingAction a, long paid, long toCall) {
        switch (a) {
            case BING:
                return "삥 (" + Money.format(paid) + ")";
            case CALL:
                return toCall == 0 ? "체크" : "콜 (" + Money.format(paid) + ")";
            case HALF:
                return "하프 (" + Money.format(paid) + ")";
            default:
                return "다이";
        }
    }

    public BettingAction decideAi(Player p) {
        if (getCurrentActor() != p) {
            throw new IllegalStateException("지금은 " + p.getName() + "의 차례가 아닙니다.");
        }
        AiCharacter ch = characters.get(p.getId());
        AiProfile profile = ch == null ? AiProfile.balanced() : ch.getProfile();
        AiContext ctx = new AiContext(
                p.getHand().getCards(),
                settings.getMode().getCardCount(),
                alivePlayers().size() - 1,
                getAmountToCall(p),
                pot.total(),
                p.getChips(),
                betting.legalActions(p),
                round,
                betting.getLastRaiserId(),
                settings.getBingAmount(),
                profile);
        return brain.decide(ctx);
    }

    private List<Player> alivePlayers() {
        List<Player> out = new ArrayList<>();
        for (Player p : players) {
            if (!p.isFolded()) out.add(p);
        }
        return out;
    }

    private void afterAction() {
        while (true) {
            List<Player> alive = alivePlayers();
            if (alive.size() == 1) {
                resolveUncontested(alive.get(0));
                return;
            }
            if (!betting.isRoundOver()) return;
            if (round == 1) {
                for (Player p : orderFromDealer()) {
                    p.getHand().add(deck.draw());
                }
                round = 2;
                startBettingRound();
                phase = Phase.BETTING_2;
                addEvent("카드를 한 장씩 더 받았습니다. 2차 베팅");
                continue;
            }
            proceedToShowdown();
            return;
        }
    }

    // ------------------------------------------------------------------ 승부

    private void proceedToShowdown() {
        Player human = players.get(0);
        if (settings.getMode() == GameMode.THREE_CARD && !human.isFolded()) {
            phase = Phase.PAIR_SELECT;
            addEvent("낼 카드 2장을 고르세요.");
            return;
        }
        beginShowdown();
    }

    /** 3장 섯다에서 사람이 고를 수 있는 2장 조합(3개)과 각 판정. */
    public List<HandResult> getHumanPairOptions() {
        return ruleEngine.evaluateAllPairs(players.get(0).getHand().getCards(), ruleConfig);
    }

    public void selectHumanPair(int optionIndex) {
        if (phase != Phase.PAIR_SELECT) {
            throw new IllegalStateException("카드를 고르는 단계가 아닙니다: " + phase);
        }
        humanChoice = getHumanPairOptions().get(optionIndex);
        beginShowdown();
    }

    private void beginShowdown() {
        chosenResults.clear();
        for (Player p : alivePlayers()) {
            List<Card> cards = p.getHand().getCards();
            HandResult r;
            if (cards.size() == 2) {
                r = ruleEngine.evaluate(cards.get(0), cards.get(1), ruleConfig);
            } else if (p.isHuman() && humanChoice != null) {
                r = humanChoice;
            } else {
                r = ruleEngine.evaluateBest(cards, ruleConfig);
            }
            chosenResults.put(p.getId(), r);
        }
        List<Integer> seatIds = new ArrayList<>();
        for (Player p : players) {
            seatIds.add(p.getId());
        }
        revealSteps = RevealPlanner.plan(seatIds, players.get(dealerIndex).getId(), chosenResults);
        phase = Phase.SHOWDOWN;
        addEvent("승부! 딜러 다음 사람부터 한 명씩 카드를 공개합니다.");
    }

    public List<RevealStep> getRevealSteps() {
        return Collections.unmodifiableList(revealSteps);
    }

    public void markRevealed(int playerId) {
        revealed.add(playerId);
    }

    public boolean isRevealed(int playerId) {
        return revealed.contains(playerId);
    }

    /** 공개가 모두 끝난 뒤 호출. 승부를 판정하고 판돈을 정산한다. */
    public HandOutcome finishShowdown() {
        if (phase != Phase.SHOWDOWN) {
            throw new IllegalStateException("승부 단계가 아닙니다: " + phase);
        }
        List<Contestant> cs = new ArrayList<>();
        for (Map.Entry<Integer, HandResult> e : chosenResults.entrySet()) {
            cs.add(new Contestant(e.getKey(), e.getValue()));
        }
        ShowdownResult sr = ShowdownResolver.resolve(cs, ruleConfig);

        Map<Integer, Long> contrib = new HashMap<>(pot.getContributions());
        Map<Integer, Long> net = new LinkedHashMap<>();

        if (sr.isReplay()) {
            long all = pot.total();
            pot.clearContributions();
            pot.setCarry(all);
            lastWasReplay = true;
            outcome = new HandOutcome(HandOutcome.Type.REPLAY, new ArrayList<Integer>(), net, all,
                    sr.getReplayReason() + " — 판돈 " + Money.format(all) + "이 다음 판으로 이월됩니다.");
        } else {
            Set<Integer> eligible = new HashSet<>(chosenResults.keySet());
            eligible.removeAll(sr.getEscapedPlayerIds());
            Map<Integer, Integer> scores = new HashMap<>();
            for (int id : eligible) {
                scores.put(id, sr.getEffectiveScore10(id));
            }
            PotSettler.SettleResult settle = PotSettler.settle(pot, eligible, scores,
                    sr.isRefundEscapees(), sr.getEscapedPlayerIds());
            for (Player p : players) {
                long got = settle.getPayout(p.getId());
                if (got > 0) p.addChips(got);
                Long paid = contrib.get(p.getId());
                long diff = got - (paid == null ? 0L : paid);
                if (diff != 0) net.put(p.getId(), diff);
            }
            pot.clearContributions();
            pot.setCarry(settle.getCarryOver());

            HandOutcome.Type type = sr.isAllEscaped() ? HandOutcome.Type.ALL_ESCAPED
                    : HandOutcome.Type.SHOWDOWN;
            StringBuilder sb = new StringBuilder();
            if (sr.isAllEscaped()) {
                sb.append("전원 탈출했습니다.");
            } else {
                sb.append("승자: ").append(names(sr.getWinnerIds()));
                long won = 0;
                for (int id : sr.getWinnerIds()) {
                    won += settle.getPayout(id);
                }
                sb.append(" (+").append(Money.format(won)).append(")");
            }
            if (!sr.getEscapedPlayerIds().isEmpty()) {
                sb.append("\n탈출: ").append(names(sr.getEscapedPlayerIds()));
            }
            outcome = new HandOutcome(type, new ArrayList<>(sr.getWinnerIds()), net,
                    settle.getCarryOver(), sb.toString());
        }
        phase = Phase.HAND_OVER;
        addEvent(outcome.getSummary());
        return outcome;
    }

    private void resolveUncontested(Player winner) {
        long total = pot.total();
        Long paid = pot.getContributions().get(winner.getId());
        winner.addChips(total);
        Map<Integer, Long> net = new LinkedHashMap<>();
        for (Map.Entry<Integer, Long> e : pot.getContributions().entrySet()) {
            if (e.getKey() != winner.getId()) net.put(e.getKey(), -e.getValue());
        }
        net.put(winner.getId(), total - (paid == null ? 0L : paid));
        pot.clearContributions();
        pot.setCarry(0);
        List<Integer> winners = new ArrayList<>();
        winners.add(winner.getId());
        outcome = new HandOutcome(HandOutcome.Type.UNCONTESTED, winners, net, 0,
                winner.getName() + " 승리 (+" + Money.format(total) + ") — 모두 다이했습니다.");
        phase = Phase.HAND_OVER;
        addEvent(outcome.getSummary());
    }

    private String names(List<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(players.get(ids.get(i)).getName());
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ 대출 / 종료

    public boolean canTakeLoan() {
        return phase != Phase.GAME_OVER && !players.get(0).isLoanUsed();
    }

    public boolean takeLoan(Player p) {
        if (phase == Phase.GAME_OVER) return false;
        if (!p.takeLoan(settings.getLoanAmount())) return false;
        totalLoansGiven += settings.getLoanAmount();
        addEvent(p.getName() + ": 대출 +" + Money.format(settings.getLoanAmount()));
        if (phase == Phase.NEED_LOAN) phase = Phase.READY;
        return true;
    }

    public void declineLoan() {
        if (phase == Phase.NEED_LOAN) {
            phase = Phase.GAME_OVER;
            addEvent("대출을 받지 않아 게임이 종료됩니다.");
        }
    }

    public void endGame() {
        phase = Phase.GAME_OVER;
    }

    /** 최종 손익 = 보유금 - 대출 부채 - 시작 금액. */
    public long getNetResult(Player p) {
        return p.getChips() - p.getLoanDebt() - settings.getStartingChips();
    }

    // ------------------------------------------------------------------ 조회

    public Phase getPhase() {
        return phase;
    }

    public List<Player> getPlayers() {
        return Collections.unmodifiableList(players);
    }

    public Player getHuman() {
        return players.get(0);
    }

    public GameSettings getSettings() {
        return settings;
    }

    public Pot getPot() {
        return pot;
    }

    public long getPotTotal() {
        return pot.total();
    }

    public long getTotalLoansGiven() {
        return totalLoansGiven;
    }

    public int getRound() {
        return round;
    }

    public int getHandNumber() {
        return handNumber;
    }

    public Player getDealer() {
        return players.get(dealerIndex);
    }

    public HandOutcome getOutcome() {
        return outcome;
    }

    public boolean isSittingOut(int playerId) {
        return sittingOut.contains(playerId);
    }

    public AiCharacter getCharacter(int playerId) {
        return characters.get(playerId);
    }

    public HandResult getChosenResult(int playerId) {
        return chosenResults.get(playerId);
    }

    public List<String> drainEvents() {
        List<String> out = new ArrayList<>(events);
        events.clear();
        return out;
    }

    private void addEvent(String text) {
        events.add(text);
    }
}
