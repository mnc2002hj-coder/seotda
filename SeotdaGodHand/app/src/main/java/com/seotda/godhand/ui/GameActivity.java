package com.seotda.godhand.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.seotda.godhand.R;
import com.seotda.godhand.ai.AiCharacter;
import com.seotda.godhand.ai.AiDifficulty;
import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.data.SettingsStore;
import com.seotda.godhand.game.GameEngine;
import com.seotda.godhand.game.GameSettings;
import com.seotda.godhand.game.HandOutcome;
import com.seotda.godhand.game.Money;
import com.seotda.godhand.game.Phase;
import com.seotda.godhand.game.SessionStats;
import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.GameMode;
import com.seotda.godhand.model.Player;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RevealStep;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.ui.anim.ChipFlight;
import com.seotda.godhand.ui.anim.SpecialEffectAnimator;
import com.seotda.godhand.ui.view.CardView;
import com.seotda.godhand.ui.view.ChipStackView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 게임 화면. 규칙/진행은 GameEngine 이 맡고, 이 클래스는 상태를 그리고
 * 사람의 입력을 엔진에 전달하며 연출(칩, 카드 공개, 특수 효과)만 담당한다.
 */
public class GameActivity extends AppCompatActivity {

    private static final int COLOR_NORMAL = 0xFFF2E8C9;
    private static final int COLOR_GOLD = 0xFFD4AF37;
    private static final int COLOR_WIN = 0xFF7CFC9A;
    private static final int COLOR_LOSE = 0xFFFF7A7A;
    private static final int COLOR_DIM = 0xFF9E9E9E;

    private static class SeatHolder {
        View root;
        TextView name;
        TextView chips;
        TextView status;
        TextView dealer;
        ChipStackView bet;
        final CardView[] cards = new CardView[3];
        final boolean[] shown = new boolean[3];
        final boolean[] faceUp = new boolean[3];
    }

    private GameEngine engine;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random uiRandom = new Random();
    private final List<String> history = new ArrayList<>();
    private final Map<Integer, String> statusOverride = new HashMap<>();
    private final SessionStats stats = new SessionStats();

    private SoundFx sound;
    private SpecialEffectAnimator effects;
    private SeatHolder[] seats;
    private List<RevealStep> revealSteps = new ArrayList<>();
    private boolean busy;
    private boolean outcomeHandled;
    private int activeSeatId = -1;

    private FrameLayout rootFrame;
    private TextView textRound;
    private TextView textPot;
    private TextView textBet;
    private TextView textTurn;
    private TextView textMessage;
    private ChipStackView chipPot;
    private Button buttonBing;
    private Button buttonCall;
    private Button buttonHalf;
    private Button buttonDie;
    private Button buttonNext;
    private Button buttonLoan;

    // ------------------------------------------------------------------ 생명주기

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_game);

        rootFrame = findViewById(R.id.rootFrame);
        textRound = findViewById(R.id.textRound);
        textPot = findViewById(R.id.textPot);
        textBet = findViewById(R.id.textBet);
        textTurn = findViewById(R.id.textTurn);
        textMessage = findViewById(R.id.textMessage);
        chipPot = findViewById(R.id.chipPot);
        buttonBing = findViewById(R.id.buttonBing);
        buttonCall = findViewById(R.id.buttonCall);
        buttonHalf = findViewById(R.id.buttonHalf);
        buttonDie = findViewById(R.id.buttonDie);
        buttonNext = findViewById(R.id.buttonNext);
        buttonLoan = findViewById(R.id.buttonLoan);
        TextView banner = findViewById(R.id.textBanner);

        sound = new SoundFx(SettingsStore.isSoundOn(this));
        effects = new SpecialEffectAnimator(rootFrame, banner);

        GameSettings settings = buildSettings(getIntent());
        RuleConfig ruleConfig = SettingsStore.loadRuleConfig(this);
        engine = new GameEngine(settings, ruleConfig, new Random());
        engine.startGame();

        buildSeats();
        bindButtons();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                confirmQuit();
            }
        });

        flushEvents();
        refresh();
        busy = true;
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                startHand();
            }
        }, 500);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (sound != null) sound.release();
        super.onDestroy();
    }

    private GameSettings buildSettings(Intent in) {
        GameSettings s = new GameSettings();
        s.setPlayerCount(in.getIntExtra("players", 4));
        s.setMode(in.getIntExtra("cards", 2) == 3 ? GameMode.THREE_CARD : GameMode.TWO_CARD);
        AiDifficulty[] diffs = AiDifficulty.values();
        int d = Math.max(0, Math.min(diffs.length - 1, in.getIntExtra("difficulty", 1)));
        s.setDifficulty(diffs[d]);
        int mask = in.getIntExtra("mask", 0);
        AiCharacter[] all = AiCharacter.values();
        List<AiCharacter> opp = new ArrayList<>();
        for (int i = 0; i < all.length; i++) {
            if ((mask & (1 << i)) != 0) opp.add(all[i]);
        }
        s.setOpponents(opp);
        return s;
    }

    // ------------------------------------------------------------------ 화면 구성

    private void buildSeats() {
        LinearLayout row = findViewById(R.id.opponentRow);
        seats = new SeatHolder[engine.getPlayers().size()];
        LayoutInflater inflater = LayoutInflater.from(this);
        int margin = (int) (2 * getResources().getDisplayMetrics().density);
        boolean twoCard = engine.getSettings().getMode() == GameMode.TWO_CARD;

        for (Player p : engine.getPlayers()) {
            SeatHolder h = new SeatHolder();
            if (p.isHuman()) {
                h.root = findViewById(R.id.myArea);
                h.name = findViewById(R.id.myName);
                h.chips = findViewById(R.id.myChips);
                h.status = findViewById(R.id.myStatus);
                h.dealer = findViewById(R.id.myDealer);
                h.bet = findViewById(R.id.myBet);
                h.cards[0] = findViewById(R.id.myCard0);
                h.cards[1] = findViewById(R.id.myCard1);
                h.cards[2] = findViewById(R.id.myCard2);
            } else {
                View v = inflater.inflate(R.layout.view_seat, row, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(margin, 0, margin, 0);
                row.addView(v, lp);
                h.root = v;
                h.name = v.findViewById(R.id.seatName);
                h.chips = v.findViewById(R.id.seatChips);
                h.status = v.findViewById(R.id.seatStatus);
                h.dealer = v.findViewById(R.id.seatDealer);
                h.bet = v.findViewById(R.id.seatBet);
                h.cards[0] = v.findViewById(R.id.seatCard0);
                h.cards[1] = v.findViewById(R.id.seatCard1);
                h.cards[2] = v.findViewById(R.id.seatCard2);
            }
            if (twoCard) {
                h.cards[2].setVisibility(View.GONE);
            }
            seats[p.getId()] = h;
        }
    }

    private void bindButtons() {
        buttonBing.setOnClickListener(v -> humanAct(v, BettingAction.BING));
        buttonCall.setOnClickListener(v -> humanAct(v, BettingAction.CALL));
        buttonHalf.setOnClickListener(v -> humanAct(v, BettingAction.HALF));
        buttonDie.setOnClickListener(v -> humanAct(v, BettingAction.DIE));
        buttonNext.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            startHand();
        });
        buttonLoan.setOnClickListener(v -> onLoanClicked());
        findViewById(R.id.buttonHistory).setOnClickListener(v -> showHistory());
        findViewById(R.id.buttonQuit).setOnClickListener(v -> confirmQuit());
    }

    // ------------------------------------------------------------------ 진행

    private void startHand() {
        if (isFinishing()) return;
        statusOverride.clear();
        outcomeHandled = false;
        activeSeatId = -1;
        buttonNext.setVisibility(View.GONE);
        busy = true;

        long[] before = snapshot();
        engine.startHand();
        flushEvents();
        refresh();
        animateChips(before);
        sound.deal();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                proceed();
            }
        }, 750);
    }

    /** 엔진의 현재 단계를 보고 다음에 할 일을 정한다. */
    private void proceed() {
        if (isFinishing()) return;
        busy = false;
        flushEvents();
        switch (engine.getPhase()) {
            case BETTING_1:
            case BETTING_2:
                handleBetting();
                break;
            case PAIR_SELECT:
                refresh();
                showPairDialog();
                break;
            case SHOWDOWN:
                startReveal();
                break;
            case HAND_OVER:
                onHandOver();
                break;
            case NEED_LOAN:
                refresh();
                showLoanDialog();
                break;
            case GAME_OVER:
                refresh();
                showGameOver();
                break;
            case READY:
            default:
                startHand();
                break;
        }
    }

    private void handleBetting() {
        Player actor = engine.getCurrentActor();
        activeSeatId = actor == null ? -1 : actor.getId();
        if (actor == null) {
            refresh();
            return;
        }
        if (actor.isHuman()) {
            refresh();
            return;
        }
        busy = true;
        refresh();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                aiAct();
            }
        }, 700 + uiRandom.nextInt(500));
    }

    private void aiAct() {
        if (isFinishing()) return;
        Player a = engine.getCurrentActor();
        if (a == null || a.isHuman()) {
            proceed();
            return;
        }
        long[] before = snapshot();
        BettingAction act = engine.decideAi(a);
        engine.act(a, act);
        if (act != BettingAction.DIE) sound.chip();
        afterAct(before);
    }

    private void humanAct(View v, BettingAction action) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Player me = engine.getHuman();
        if (busy || engine.getCurrentActor() != me) return;
        if (!engine.getLegalActions(me).contains(action)) return;
        long[] before = snapshot();
        engine.act(me, action);
        if (action != BettingAction.DIE) sound.chip();
        afterAct(before);
    }

    private void afterAct(long[] before) {
        busy = true;
        flushEvents();
        refresh();
        animateChips(before);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                proceed();
            }
        }, 650);
    }

    // ------------------------------------------------------------------ 카드 공개

    private void startReveal() {
        revealSteps = new ArrayList<>(engine.getRevealSteps());
        statusOverride.clear();
        for (int i = 0; i < revealSteps.size(); i++) {
            statusOverride.put(revealSteps.get(i).getPlayerId(), "공개 순서 " + (i + 1));
        }
        busy = true;
        activeSeatId = -1;
        flushEvents();
        refresh();
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                revealStep(0);
            }
        }, 1000);
    }

    private void revealStep(final int index) {
        if (isFinishing()) return;
        if (index >= revealSteps.size()) {
            finishReveal();
            return;
        }
        final RevealStep step = revealSteps.get(index);
        final int pid = step.getPlayerId();
        activeSeatId = pid;
        statusOverride.put(pid, "공개!");
        engine.markRevealed(pid);
        refresh();

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                HandResult r = step.getResult();
                String label = r.getLabel();
                if (step.isResolvedAtEnd()) {
                    label = label + "\n(모두 공개 후 확정)";
                }
                statusOverride.put(pid, label);
                refresh();
                boolean special = effects.playForKey(step.getAnimationKey(), r.getLabel());
                if (special) sound.special();
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        revealStep(index + 1);
                    }
                }, special ? 1900 : 1100);
            }
        }, 550);
    }

    private void finishReveal() {
        activeSeatId = -1;
        long[] before = snapshot();
        engine.finishShowdown();
        flushEvents();
        refresh();
        animateChips(before);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                proceed();
            }
        }, 900);
    }

    private void onHandOver() {
        activeSeatId = -1;
        if (!outcomeHandled) {
            outcomeHandled = true;
            HandOutcome o = engine.getOutcome();
            if (o != null) {
                stats.record(o, GameEngine.HUMAN_ID, engine.getChosenResult(GameEngine.HUMAN_ID));
                long net = o.getNetChange(GameEngine.HUMAN_ID);
                if (o.getType() == HandOutcome.Type.REPLAY) {
                    effects.playText("재경기", COLOR_LOSE);
                    sound.special();
                } else if (o.getWinnerIds().contains(GameEngine.HUMAN_ID)) {
                    effects.playWin("WIN  +" + Money.format(net));
                    sound.win();
                }
            }
        }
        buttonNext.setVisibility(View.VISIBLE);
        refresh();
    }

    // ------------------------------------------------------------------ 그리기

    private long[] snapshot() {
        long[] arr = new long[engine.getPlayers().size()];
        for (Player p : engine.getPlayers()) {
            arr[p.getId()] = p.getChips();
        }
        return arr;
    }

    private void animateChips(long[] before) {
        long delay = 0;
        for (Player p : engine.getPlayers()) {
            long d = p.getChips() - before[p.getId()];
            if (d == 0) continue;
            View seatView = seats[p.getId()].root;
            if (d < 0) {
                ChipFlight.fly(rootFrame, seatView, chipPot, -d, delay, null);
            } else {
                ChipFlight.fly(rootFrame, chipPot, seatView, d, delay, null);
            }
            delay += 90;
        }
    }

    private void flushEvents() {
        List<String> ev = engine.drainEvents();
        if (ev.isEmpty()) return;
        history.addAll(ev);
        while (history.size() > 300) {
            history.remove(0);
        }
        int from = Math.max(0, history.size() - 2);
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < history.size(); i++) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(history.get(i));
        }
        textMessage.setText(sb.toString());
    }

    private void refresh() {
        for (Player p : engine.getPlayers()) {
            refreshSeat(p);
        }
        chipPot.setAmount(engine.getPotTotal());
        textPot.setText("판돈 " + Money.format(engine.getPotTotal()));

        GameSettings s = engine.getSettings();
        Phase ph = engine.getPhase();
        Player actor = engine.getCurrentActor();

        String round;
        switch (ph) {
            case BETTING_1:
            case BETTING_2:
                round = engine.getRound() + "차 베팅 · " + s.getMode().getLabel();
                break;
            case PAIR_SELECT:
                round = "카드 선택 · " + s.getMode().getLabel();
                break;
            case SHOWDOWN:
                round = "승부 · 카드 공개";
                break;
            case HAND_OVER:
                round = "판 종료 · " + s.getMode().getLabel();
                break;
            default:
                round = s.getMode().getLabel();
                break;
        }
        if (engine.getHandNumber() > 0) {
            round = engine.getHandNumber() + "판 · " + round;
        }
        textRound.setText(round);

        if (ph == Phase.BETTING_1 || ph == Phase.BETTING_2) {
            textBet.setText("현재 베팅 " + Money.format(engine.getCurrentBet())
                    + " · 딜러 " + engine.getDealer().getName());
        } else {
            textBet.setText("앤티 " + Money.format(s.getAnte()) + " · 삥 " + Money.format(s.getBingAmount()));
        }
        if (actor != null) {
            textTurn.setText("차례: " + actor.getName());
        } else if (ph == Phase.SHOWDOWN) {
            textTurn.setText("공개 진행 중");
        } else {
            textTurn.setText("");
        }
        updateActionButtons();
    }

    private void refreshSeat(Player p) {
        SeatHolder s = seats[p.getId()];
        int id = p.getId();
        boolean sitOut = engine.isSittingOut(id);
        Phase ph = engine.getPhase();

        s.name.setText(p.getName());
        String chipText = Money.format(p.getChips());
        if (p.isHuman() && p.getLoanDebt() > 0) {
            chipText = chipText + "  (대출 -" + Money.format(p.getLoanDebt()) + ")";
        }
        s.chips.setText(chipText);
        s.dealer.setVisibility(engine.getDealer() == p && !sitOut ? View.VISIBLE : View.GONE);
        s.root.setBackgroundResource(id == activeSeatId ? R.drawable.bg_seat_active : R.drawable.bg_seat);

        boolean bettingPhase = ph == Phase.BETTING_1 || ph == Phase.BETTING_2;
        s.bet.setAmount(bettingPhase && !p.isFolded() ? p.getBetThisRound() : 0);

        List<Card> cards = p.getHand().getCards();
        boolean faceUpNow = p.isHuman() || engine.isRevealed(id);
        HandResult chosen = engine.getChosenResult(id);
        for (int i = 0; i < 3; i++) {
            CardView cv = s.cards[i];
            if (cv.getVisibility() == View.GONE) continue;
            if (i < cards.size()) {
                Card c = cards.get(i);
                if (faceUpNow) {
                    if (!s.faceUp[i] && !p.isHuman()) {
                        cv.flipTo(c);
                        sound.flip();
                    } else {
                        cv.setCard(c, true);
                    }
                } else {
                    cv.setCard(c, false);
                }
                s.faceUp[i] = faceUpNow;
                if (!s.shown[i]) {
                    cv.popIn();
                    s.shown[i] = true;
                }
                boolean dim = p.isFolded();
                boolean highlight = false;
                if (!dim && faceUpNow && chosen != null && cards.size() > 2) {
                    boolean inPair = c.equals(chosen.getFirst()) || c.equals(chosen.getSecond());
                    dim = !inPair;
                    highlight = inPair;
                }
                cv.setDimmed(dim);
                cv.setHighlighted(highlight);
            } else {
                if (s.shown[i]) {
                    cv.clearCard();
                }
                s.shown[i] = false;
                s.faceUp[i] = false;
            }
        }
        applyStatus(p, s, bettingPhase);
    }

    private void applyStatus(Player p, SeatHolder s, boolean bettingPhase) {
        int id = p.getId();
        Phase ph = engine.getPhase();
        String text;
        int color = COLOR_NORMAL;

        if (engine.isSittingOut(id)) {
            text = "탈락";
            color = COLOR_LOSE;
        } else if (ph == Phase.HAND_OVER && engine.getOutcome() != null) {
            HandOutcome o = engine.getOutcome();
            String label = statusOverride.containsKey(id) ? statusOverride.get(id)
                    : (p.isFolded() ? "다이" : "");
            long net = o.getNetChange(id);
            String netText;
            if (net > 0) {
                netText = "+" + Money.format(net);
                color = COLOR_WIN;
            } else if (net < 0) {
                netText = "-" + Money.format(-net);
                color = COLOR_LOSE;
            } else {
                netText = o.getType() == HandOutcome.Type.REPLAY ? "재경기" : "±0";
            }
            text = label.isEmpty() ? netText : label + "\n" + netText;
        } else if (statusOverride.containsKey(id)) {
            text = statusOverride.get(id);
            color = COLOR_GOLD;
        } else if (p.isFolded()) {
            text = "다이";
            color = COLOR_DIM;
        } else if (bettingPhase) {
            if (engine.getCurrentActor() == p) {
                text = "▶ 차례";
                color = COLOR_GOLD;
            } else if (p.getBetThisRound() > 0) {
                text = "베팅 " + Money.format(p.getBetThisRound());
            } else {
                text = "대기";
            }
        } else {
            text = "";
        }
        s.status.setTextColor(color);
        s.status.setText(p.isHuman() ? text.replace("\n", " · ") : text);
    }

    private void updateActionButtons() {
        Player me = engine.getHuman();
        Player actor = engine.getCurrentActor();
        boolean myTurn = !busy && actor == me;
        List<BettingAction> legal = myTurn ? engine.getLegalActions(me)
                : Collections.<BettingAction>emptyList();

        buttonBing.setEnabled(legal.contains(BettingAction.BING));
        buttonBing.setText("삥\n" + Money.format(engine.getBingAmount()));

        long toCall = myTurn ? engine.getAmountToCall(me) : 0;
        buttonCall.setEnabled(legal.contains(BettingAction.CALL));
        buttonCall.setText(!myTurn || toCall == 0 ? "체크" : "콜\n" + Money.format(toCall));

        buttonHalf.setEnabled(legal.contains(BettingAction.HALF));
        buttonHalf.setText(myTurn ? "하프\n+" + Money.format(engine.getHalfRaiseAmount(me)) : "하프");

        buttonDie.setEnabled(legal.contains(BettingAction.DIE));

        Phase ph = engine.getPhase();
        boolean loanTiming = ph == Phase.HAND_OVER || ph == Phase.READY || myTurn;
        buttonLoan.setEnabled(engine.canTakeLoan() && !busy && loanTiming);
        buttonLoan.setText(me.isLoanUsed() ? "대출 사용함"
                : "대출 +" + Money.format(engine.getSettings().getLoanAmount()));
    }

    // ------------------------------------------------------------------ 대화상자

    private void onLoanClicked() {
        if (!engine.canTakeLoan() || busy) {
            Toast.makeText(this, "대출은 게임당 1회만 가능합니다.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("대출")
                .setMessage(Money.won(engine.getSettings().getLoanAmount())
                        + "을 대출받습니다.\n게임당 1회만 가능하며, 종료 시 손익에서 차감됩니다.")
                .setPositiveButton("대출 받기", (d, w) -> {
                    engine.takeLoan(engine.getHuman());
                    sound.chip();
                    flushEvents();
                    refresh();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    private void showLoanDialog() {
        new AlertDialog.Builder(this)
                .setTitle("보유금 부족")
                .setMessage("앤티를 낼 돈이 없습니다.\n"
                        + Money.won(engine.getSettings().getLoanAmount())
                        + "을 대출받고 계속하시겠습니까? (게임당 1회)")
                .setCancelable(false)
                .setPositiveButton("대출 받기", (d, w) -> {
                    engine.takeLoan(engine.getHuman());
                    sound.chip();
                    proceed();
                })
                .setNegativeButton("그만하기", (d, w) -> {
                    engine.declineLoan();
                    proceed();
                })
                .show();
    }

    private void showPairDialog() {
        List<HandResult> opts = engine.getHumanPairOptions();
        String[] items = new String[opts.size()];
        for (int i = 0; i < opts.size(); i++) {
            HandResult r = opts.get(i);
            items[i] = r.getFirst().getDisplayName() + " + " + r.getSecond().getDisplayName()
                    + "  →  " + r.getLabel();
        }
        new AlertDialog.Builder(this)
                .setTitle("낼 카드 2장을 고르세요")
                .setItems(items, (d, which) -> {
                    engine.selectHumanPair(which);
                    flushEvents();
                    proceed();
                })
                .setCancelable(false)
                .show();
    }

    private void showHistory() {
        StringBuilder sb = new StringBuilder();
        for (String line : history) {
            sb.append(line).append("\n");
        }
        if (sb.length() == 0) sb.append("아직 기록이 없습니다.");
        new AlertDialog.Builder(this)
                .setTitle("게임 기록")
                .setMessage(sb.toString())
                .setPositiveButton("닫기", null)
                .show();
    }

    private void confirmQuit() {
        if (engine.getPhase() == Phase.GAME_OVER) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("게임 종료")
                .setMessage("지금 종료하고 결과를 확인할까요?\n진행 중인 판의 베팅금은 돌려받지 못합니다.")
                .setPositiveButton("종료", (d, w) -> {
                    handler.removeCallbacksAndMessages(null);
                    engine.endGame();
                    busy = true;
                    showGameOver();
                })
                .setNegativeButton("계속하기", null)
                .show();
    }

    private void showGameOver() {
        Player me = engine.getHuman();
        long net = engine.getNetResult(me);
        StringBuilder sb = new StringBuilder();
        sb.append("최종 보유금: ").append(Money.won(me.getChips())).append("\n");
        if (me.getLoanDebt() > 0) {
            sb.append("대출 부채: ").append(Money.won(me.getLoanDebt())).append("\n");
        }
        sb.append("최종 손익: ").append(net >= 0 ? "+" : "-").append(Money.won(Math.abs(net))).append("\n\n");
        sb.append("플레이한 판: ").append(stats.getHandsPlayed()).append("판\n");
        sb.append("승 ").append(stats.getWins()).append(" / 패 ").append(stats.getLosses())
                .append(" / 재경기 ").append(stats.getReplays()).append("\n");
        sb.append("승률: ").append(Math.round(stats.getWinRate() * 100)).append("%\n");
        sb.append("최고 족보: ").append(stats.getBestHandLabel()).append("\n");
        sb.append("최대 승리: +").append(Money.format(stats.getBiggestWin())).append("\n");
        sb.append("최대 손실: ").append(Money.format(stats.getBiggestLoss()));

        new AlertDialog.Builder(this)
                .setTitle("게임 결과")
                .setMessage(sb.toString())
                .setCancelable(false)
                .setPositiveButton("다시 하기", (d, w) -> {
                    Intent i = new Intent(this, GameActivity.class);
                    i.putExtras(getIntent());
                    finish();
                    startActivity(i);
                })
                .setNegativeButton("메인으로", (d, w) -> finish())
                .show();
    }
}
