package com.seotda.godhand.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.seotda.godhand.R;
import com.seotda.godhand.data.SettingsStore;
import com.seotda.godhand.rules.HandEvaluator;
import com.seotda.godhand.rules.RuleConfig;

/** 불명확한 규칙을 설정값으로 바꿀 수 있는 화면. 저장하면 다음 게임부터 적용된다. */
public class SettingsActivity extends AppCompatActivity {

    private CheckBox checkSound;
    private CheckBox checkThreeCard;
    private CheckBox checkEscape;
    private RadioGroup groupEscape;
    private CheckBox checkGusa;
    private RadioGroup groupThreshold;
    private CheckBox checkCatcher;
    private CheckBox checkCatchJang;
    private CheckBox checkCatcherBlocks;
    private RadioGroup groupSeryuk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        checkSound = findViewById(R.id.checkSound);
        checkThreeCard = findViewById(R.id.checkThreeCard);
        checkEscape = findViewById(R.id.checkEscape);
        groupEscape = findViewById(R.id.groupEscape);
        checkGusa = findViewById(R.id.checkGusa);
        groupThreshold = findViewById(R.id.groupThreshold);
        checkCatcher = findViewById(R.id.checkCatcher);
        checkCatchJang = findViewById(R.id.checkCatchJang);
        checkCatcherBlocks = findViewById(R.id.checkCatcherBlocks);
        groupSeryuk = findViewById(R.id.groupSeryuk);

        load(SettingsStore.loadRuleConfig(this), SettingsStore.isSoundOn(this));

        Button save = findViewById(R.id.buttonSave);
        save.setOnClickListener(v -> {
            SettingsStore.saveRuleConfig(this, collect());
            SettingsStore.setSoundOn(this, checkSound.isChecked());
            Toast.makeText(this, "저장했습니다. 다음 게임부터 적용됩니다.", Toast.LENGTH_SHORT).show();
            finish();
        });

        Button reset = findViewById(R.id.buttonDefault);
        reset.setOnClickListener(v -> load(RuleConfig.defaults(), true));
    }

    private void load(RuleConfig r, boolean sound) {
        checkSound.setChecked(sound);
        checkThreeCard.setChecked(r.isThreeCardSpecialsAllowed());
        checkEscape.setChecked(r.isEscapeEnabled());
        groupEscape.check(r.getEscapeMode() == RuleConfig.EscapeMode.REFUND_OWN_BET
                ? R.id.radioEscapeRefund : R.id.radioEscapeFold);
        checkGusa.setChecked(r.isGusaEnabled());
        groupThreshold.check(r.getReplayThresholdScore() >= HandEvaluator.ddangScore(10)
                ? R.id.radioThreshold10 : R.id.radioThreshold9);
        checkCatcher.setChecked(r.isCatcherEnabled());
        checkCatchJang.setChecked(r.getCatchMaxMonth() >= 10);
        checkCatcherBlocks.setChecked(r.isCatcherBlocksGusaReplay());
        switch (r.getSeryukMode()) {
            case RESET:
                groupSeryuk.check(R.id.radioSeryukReset);
                break;
            case NORMAL:
                groupSeryuk.check(R.id.radioSeryukNormal);
                break;
            default:
                groupSeryuk.check(R.id.radioSeryukRanked);
                break;
        }
    }

    private RuleConfig collect() {
        RuleConfig r = RuleConfig.defaults();
        r.setThreeCardSpecialsAllowed(checkThreeCard.isChecked());
        r.setEscapeEnabled(checkEscape.isChecked());
        r.setEscapeMode(groupEscape.getCheckedRadioButtonId() == R.id.radioEscapeFold
                ? RuleConfig.EscapeMode.FOLD_NO_REFUND : RuleConfig.EscapeMode.REFUND_OWN_BET);
        r.setGusaEnabled(checkGusa.isChecked());
        r.setReplayThresholdScore(HandEvaluator.ddangScore(
                groupThreshold.getCheckedRadioButtonId() == R.id.radioThreshold10 ? 10 : 9));
        r.setCatcherEnabled(checkCatcher.isChecked());
        r.setCatchMaxMonth(checkCatchJang.isChecked() ? 10 : 9);
        r.setCatcherBlocksGusaReplay(checkCatcherBlocks.isChecked());
        int sid = groupSeryuk.getCheckedRadioButtonId();
        r.setSeryukMode(sid == R.id.radioSeryukReset ? RuleConfig.SeryukMode.RESET
                : sid == R.id.radioSeryukNormal ? RuleConfig.SeryukMode.NORMAL
                : RuleConfig.SeryukMode.RANKED_TEN);
        return r;
    }
}
