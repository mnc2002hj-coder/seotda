package com.seotda.godhand.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;

import androidx.appcompat.app.AppCompatActivity;

import com.seotda.godhand.R;

public class MainMenuActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main_menu);

        Button start = findViewById(R.id.buttonStart);
        start.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));

        Button settings = findViewById(R.id.buttonSettings);
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        Button demo = findViewById(R.id.buttonRulesDemo);
        demo.setOnClickListener(v -> startActivity(new Intent(this, RulesDemoActivity.class)));
    }
}
