package com.seotda.godhand.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.seotda.godhand.ai.AiCharacter;
import com.seotda.godhand.ai.AiDifficulty;
import com.seotda.godhand.betting.BettingAction;
import com.seotda.godhand.model.GameMode;
import com.seotda.godhand.model.Player;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RevealStep;
import com.seotda.godhand.rules.RuleConfig;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

public class GameEngineSimulationTest {

    /** 사람 자리도 AI 로직으로 대신 플레이시켜 게임 전체를 돌린다. */
    private int playGame(GameSettings s, RuleConfig cfg, long seed, int maxHands) {
        GameEngine e = new GameEngine(s, cfg, new Random(seed));
        e.startGame();
        long startTotal = 0;
        for (Player p : e.getPlayers()) startTotal += p.getChips();
        int handsPlayed = 0;

        for (int h = 0; h < maxHands; h++) {
            if (e.getPhase() == Phase.GAME_OVER) break;
            e.startHand();
            int guard = 0;
            boolean done = false;
            while (!done) {
                Phase ph = e.getPhase();
                switch (ph) {
                    case GAME_OVER:
                        done = true;
                        break;
                    case NEED_LOAN:
                        e.takeLoan(e.getHuman());
                        done = true;
                        break;
                    case BETTING_1:
                    case BETTING_2: {
                        Player a = e.getCurrentActor();
                        assertTrue("행동 가능한 플레이어가 있어야 함", a != null);
                        assertFalse(e.getLegalActions(a).isEmpty());
                        e.act(a, e.decideAi(a));
                        break;
                    }
                    case PAIR_SELECT: {
                        List<HandResult> opts = e.getHumanPairOptions();
                        int best = 0;
                        for (int i = 1; i < opts.size(); i++) {
                            if (opts.get(i).getScore() > opts.get(best).getScore()) best = i;
                        }
                        e.selectHumanPair(best);
                        break;
                    }
                    case SHOWDOWN:
                        for (RevealStep st : e.getRevealSteps()) e.markRevealed(st.getPlayerId());
                        e.finishShowdown();
                        break;
                    default:
                        done = true;
                        break;
                }
                assertTrue("무한 루프 방지", ++guard < 600);
            }
            if (e.getPhase() == Phase.HAND_OVER) handsPlayed++;

            long now = e.getPotTotal();
            for (Player p : e.getPlayers()) now += p.getChips();
            assertEquals("칩 총량 보존 (seed=" + seed + ", hand=" + h + ")",
                    startTotal + e.getTotalLoansGiven(), now);
        }
        return handsPlayed;
    }

    private GameSettings settings(GameMode mode, int players, AiDifficulty d) {
        GameSettings s = new GameSettings();
        s.setMode(mode);
        s.setPlayerCount(players);
        s.setDifficulty(d);
        s.setOpponents(Arrays.asList(AiCharacter.AGWI, AiCharacter.GONI));
        return s;
    }

    @Test
    public void twoCardGamesKeepChipsConsistent() {
        int hands = 0;
        for (int players = 3; players <= 5; players++) {
            for (long seed = 1; seed <= 3; seed++) {
                hands += playGame(settings(GameMode.TWO_CARD, players, AiDifficulty.EASY),
                        RuleConfig.defaults(), seed * 31 + players, 40);
            }
        }
        assertTrue(hands > 50);
    }

    @Test
    public void threeCardGamesKeepChipsConsistent() {
        int hands = 0;
        for (int players = 3; players <= 5; players++) {
            for (long seed = 1; seed <= 3; seed++) {
                hands += playGame(settings(GameMode.THREE_CARD, players, AiDifficulty.EASY),
                        RuleConfig.defaults(), seed * 17 + players, 40);
            }
        }
        assertTrue(hands > 50);
    }

    @Test
    public void alternateRuleConfigsStayConsistent() {
        RuleConfig a = RuleConfig.defaults();
        a.setSeryukMode(RuleConfig.SeryukMode.RESET);
        a.setEscapeMode(RuleConfig.EscapeMode.FOLD_NO_REFUND);
        a.setCatcherBlocksGusaReplay(true);
        RuleConfig b = RuleConfig.defaults();
        b.setSeryukMode(RuleConfig.SeryukMode.NORMAL);
        b.setGusaEnabled(false);
        b.setThreeCardSpecialsAllowed(false);
        int hands = 0;
        for (long seed = 1; seed <= 4; seed++) {
            hands += playGame(settings(GameMode.TWO_CARD, 4, AiDifficulty.NORMAL), a, seed, 30);
            hands += playGame(settings(GameMode.THREE_CARD, 4, AiDifficulty.NORMAL), b, seed, 30);
        }
        assertTrue(hands > 40);
    }

    @Test
    public void loanCanBeTakenOnlyOnce() {
        GameSettings s = settings(GameMode.TWO_CARD, 3, AiDifficulty.EASY);
        GameEngine e = new GameEngine(s, RuleConfig.defaults(), new Random(7));
        e.startGame();
        Player human = e.getHuman();
        long before = human.getChips();
        assertTrue(e.canTakeLoan());
        assertTrue(e.takeLoan(human));
        assertEquals(before + 500000, human.getChips());
        assertEquals(500000, human.getLoanDebt());
        assertFalse(e.takeLoan(human));
        assertFalse(e.canTakeLoan());
    }

    @Test
    public void opponentsAreFilledToPlayerCount() {
        GameSettings s = new GameSettings();
        s.setPlayerCount(5);
        s.setOpponents(Arrays.asList(AiCharacter.AGWI));
        assertEquals(4, s.resolveOpponents(new Random(1)).size());
        s.setPlayerCount(3);
        assertEquals(2, s.resolveOpponents(new Random(1)).size());
    }

    @Test
    public void humanCannotActOutOfTurn() {
        GameSettings s = settings(GameMode.TWO_CARD, 4, AiDifficulty.EASY);
        GameEngine e = new GameEngine(s, RuleConfig.defaults(), new Random(11));
        e.startGame();
        e.startHand();
        Player actor = e.getCurrentActor();
        Player other = null;
        for (Player p : e.getPlayers()) if (p != actor) other = p;
        try {
            e.act(other, BettingAction.CALL);
            assertTrue("예외가 나야 함", false);
        } catch (IllegalStateException expected) {
            // ok
        }
    }
}
