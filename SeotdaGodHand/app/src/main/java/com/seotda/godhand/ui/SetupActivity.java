package com.seotda.godhand.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.seotda.godhand.R;
import com.seotda.godhand.ai.AiCharacter;
import com.seotda.godhand.data.SettingsStore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** 게임 시작 전 설정 화면: 참가자 수, 모드, 난이도, 상대 선택. 시작하면 바꿀 수 없다. */
public class SetupActivity extends AppCompatActivity {

    private static final int[] CHECK_IDS = {
            R.id.checkOpp0, R.id.checkOpp1, R.id.checkOpp2,
            R.id.checkOpp3, R.id.checkOpp4, R.id.checkOpp5};

    private RadioGroup groupPlayers;
    private RadioGroup groupMode;
    private RadioGroup groupDifficulty;
    private final CheckBox[] checks = new CheckBox[6];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setup);

        groupPlayers = findViewById(R.id.groupPlayers);
        groupMode = findViewById(R.id.groupMode);
        groupDifficulty = findViewById(R.id.groupDifficulty);

        AiCharacter[] chars = AiCharacter.values();
        for (int i = 0; i < checks.length; i++) {
            checks[i] = findViewById(CHECK_IDS[i]);
            checks[i].setText(chars[i].getLabel() + " — " + chars[i].getDescription());
        }

        restoreSaved();

        Button random = findViewById(R.id.buttonRandom);
        random.setOnClickListener(v -> pickRandom());

        Button start = findViewById(R.id.buttonStartGame);
        start.setOnClickListener(v -> startGame());
    }

    private void restoreSaved() {
        int players = SettingsStore.getPlayers(this);
        groupPlayers.check(players == 3 ? R.id.radioPlayers3
                : players == 5 ? R.id.radioPlayers5 : R.id.radioPlayers4);
        groupMode.check(SettingsStore.getCards(this) == 3 ? R.id.radioMode3 : R.id.radioMode2);
        int diff = SettingsStore.getDifficulty(this);
        groupDifficulty.check(diff == 0 ? R.id.radioEasy
                : diff == 2 ? R.id.radioHard : R.id.radioNormal);
        int mask = SettingsStore.getOpponentMask(this);
        for (int i = 0; i < checks.length; i++) {
            checks[i].setChecked((mask & (1 << i)) != 0);
        }
    }

    private int selectedPlayers() {
        int id = groupPlayers.getCheckedRadioButtonId();
        if (id == R.id.radioPlayers3) return 3;
        if (id == R.id.radioPlayers5) return 5;
        return 4;
    }

    private void pickRandom() {
        int need = selectedPlayers() - 1;
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < checks.length; i++) idx.add(i);
        Collections.shuffle(idx, new Random());
        for (CheckBox c : checks) c.setChecked(false);
        for (int i = 0; i < need; i++) checks[idx.get(i)].setChecked(true);
    }

    private void startGame() {
        int players = selectedPlayers();
        int need = players - 1;
        int mask = 0;
        int count = 0;
        for (int i = 0; i < checks.length; i++) {
            if (checks[i].isChecked()) {
                mask |= (1 << i);
                count++;
            }
        }
        if (count != need) {
            Toast.makeText(this, "상대를 정확히 " + need + "명 선택해 주세요. (현재 " + count + "명)",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        int cards = groupMode.getCheckedRadioButtonId() == R.id.radioMode3 ? 3 : 2;
        int did = groupDifficulty.getCheckedRadioButtonId();
        int difficulty = did == R.id.radioEasy ? 0 : did == R.id.radioHard ? 2 : 1;

        SettingsStore.saveSetup(this, players, cards, difficulty, mask);

        Intent i = new Intent(this, GameActivity.class);
        i.putExtra("players", players);
        i.putExtra("cards", cards);
        i.putExtra("difficulty", difficulty);
        i.putExtra("mask", mask);
        startActivity(i);
        finish();
    }
}
