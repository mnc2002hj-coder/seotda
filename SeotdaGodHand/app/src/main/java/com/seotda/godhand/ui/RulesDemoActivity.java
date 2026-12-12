package com.seotda.godhand.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.seotda.godhand.R;
import com.seotda.godhand.model.Card;
import com.seotda.godhand.model.Deck;
import com.seotda.godhand.rules.Contestant;
import com.seotda.godhand.rules.HandResult;
import com.seotda.godhand.rules.RevealPlanner;
import com.seotda.godhand.rules.RevealStep;
import com.seotda.godhand.rules.RuleConfig;
import com.seotda.godhand.rules.ShowdownResolver;
import com.seotda.godhand.rules.ShowdownResult;
import com.seotda.godhand.rules.SpecialRuleEngine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 개발용 화면: 4명에게 패를 나눠 족보 판정과 공개 순서, 승부 결과를 보여준다. */
public class RulesDemoActivity extends AppCompatActivity {

    private static final String[] NAMES = {"나", "아귀", "고니", "정마담"};
    private static final int DEALER_ID = 0;

    private final SpecialRuleEngine engine = SpecialRuleEngine.createDefault();
    private final RuleConfig config = RuleConfig.defaults();
    private TextView textResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_rules_demo);

        textResult = findViewById(R.id.textResult);
        Button deal = findViewById(R.id.buttonDeal);
        deal.setOnClickListener(v -> deal());
        deal();
    }

    private void deal() {
        Deck deck = new Deck();
        List<Integer> seats = new ArrayList<>();
        Map<Integer, HandResult> results = new LinkedHashMap<>();
        List<Contestant> contestants = new ArrayList<>();

        for (int i = 0; i < NAMES.length; i++) {
            Card a = deck.draw();
            Card b = deck.draw();
            HandResult r = engine.evaluate(a, b, config);
            seats.add(i);
            results.put(i, r);
            contestants.add(new Contestant(i, r));
        }

        StringBuilder sb = new StringBuilder();
        sb.append("딜러: ").append(NAMES[DEALER_ID]).append("\n");
        sb.append("공개 순서 (딜러 다음부터)\n\n");

        List<RevealStep> steps = RevealPlanner.plan(seats, DEALER_ID, results);
        int order = 1;
        for (RevealStep step : steps) {
            HandResult r = step.getResult();
            sb.append(order++).append(". ").append(NAMES[step.getPlayerId()]).append("\n");
            sb.append("   ").append(r.getFirst().getDisplayName())
                    .append(" + ").append(r.getSecond().getDisplayName()).append("\n");
            sb.append("   → ").append(r.getLabel());
            if (step.isResolvedAtEnd()) {
                sb.append("  (모두 공개 후 확정)");
            }
            sb.append("\n\n");
        }

        ShowdownResult sr = ShowdownResolver.resolve(contestants, config);
        sb.append("── 승부 결과 ──\n");
        if (sr.isReplay()) {
            sb.append("재경기: ").append(sr.getReplayReason()).append("\n");
        } else if (sr.isAllEscaped()) {
            sb.append("전원 탈출\n");
        } else {
            sb.append("승자: ");
            for (int i = 0; i < sr.getWinnerIds().size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(NAMES[sr.getWinnerIds().get(i)]);
            }
            sb.append("\n");
        }
        if (!sr.getEscapedPlayerIds().isEmpty()) {
            sb.append("탈출: ");
            for (int i = 0; i < sr.getEscapedPlayerIds().size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(NAMES[sr.getEscapedPlayerIds().get(i)]);
            }
            sb.append(sr.isRefundEscapees() ? " (베팅금 환급)" : " (환급 없음)").append("\n");
        }

        textResult.setText(sb.toString());
    }
}
