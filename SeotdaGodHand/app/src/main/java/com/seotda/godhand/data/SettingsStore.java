package com.seotda.godhand.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.seotda.godhand.rules.RuleConfig;

/** 오프라인 저장소(SharedPreferences). 규칙 설정, 사운드, 마지막 게임 설정을 기억한다. */
public final class SettingsStore {

    private static final String PREF = "seotda_prefs";

    private SettingsStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static RuleConfig loadRuleConfig(Context c) {
        SharedPreferences p = prefs(c);
        RuleConfig r = RuleConfig.defaults();
        r.setEscapeEnabled(p.getBoolean("escapeEnabled", r.isEscapeEnabled()));
        r.setEscapeMode(parseEscape(p.getString("escapeMode", null), r.getEscapeMode()));
        r.setGusaEnabled(p.getBoolean("gusaEnabled", r.isGusaEnabled()));
        r.setReplayThresholdScore(p.getInt("replayThreshold", r.getReplayThresholdScore()));
        r.setSeryukMode(parseSeryuk(p.getString("seryukMode", null), r.getSeryukMode()));
        r.setCatcherEnabled(p.getBoolean("catcherEnabled", r.isCatcherEnabled()));
        r.setCatchMaxMonth(p.getInt("catchMaxMonth", r.getCatchMaxMonth()));
        r.setCatcherBlocksGusaReplay(p.getBoolean("catcherBlocks", r.isCatcherBlocksGusaReplay()));
        r.setThreeCardSpecialsAllowed(p.getBoolean("threeCardSpecials", r.isThreeCardSpecialsAllowed()));
        return r;
    }

    public static void saveRuleConfig(Context c, RuleConfig r) {
        prefs(c).edit()
                .putBoolean("escapeEnabled", r.isEscapeEnabled())
                .putString("escapeMode", r.getEscapeMode().name())
                .putBoolean("gusaEnabled", r.isGusaEnabled())
                .putInt("replayThreshold", r.getReplayThresholdScore())
                .putString("seryukMode", r.getSeryukMode().name())
                .putBoolean("catcherEnabled", r.isCatcherEnabled())
                .putInt("catchMaxMonth", r.getCatchMaxMonth())
                .putBoolean("catcherBlocks", r.isCatcherBlocksGusaReplay())
                .putBoolean("threeCardSpecials", r.isThreeCardSpecialsAllowed())
                .apply();
    }

    public static boolean isSoundOn(Context c) {
        return prefs(c).getBoolean("sound", true);
    }

    public static void setSoundOn(Context c, boolean on) {
        prefs(c).edit().putBoolean("sound", on).apply();
    }

    public static int getPlayers(Context c) {
        return prefs(c).getInt("players", 4);
    }

    public static int getCards(Context c) {
        return prefs(c).getInt("cards", 2);
    }

    public static int getDifficulty(Context c) {
        return prefs(c).getInt("difficulty", 1);
    }

    public static int getOpponentMask(Context c) {
        return prefs(c).getInt("oppMask", 0);
    }

    public static void saveSetup(Context c, int players, int cards, int difficulty, int mask) {
        prefs(c).edit()
                .putInt("players", players)
                .putInt("cards", cards)
                .putInt("difficulty", difficulty)
                .putInt("oppMask", mask)
                .apply();
    }

    private static RuleConfig.EscapeMode parseEscape(String s, RuleConfig.EscapeMode def) {
        try {
            return s == null ? def : RuleConfig.EscapeMode.valueOf(s);
        } catch (IllegalArgumentException e) {
            return def;
        }
    }

    private static RuleConfig.SeryukMode parseSeryuk(String s, RuleConfig.SeryukMode def) {
        try {
            return s == null ? def : RuleConfig.SeryukMode.valueOf(s);
        } catch (IllegalArgumentException e) {
            return def;
        }
    }
}
