package edu.hitsz.application;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Spinner;
import android.widget.Switch;

import edu.hitsz.aircraftwar.R;

public final class MainActivity extends Activity {
    static final String EXTRA_DIFFICULTY = "difficulty";
    static final String EXTRA_SOUND = "sound";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        SharedPreferences preferences = getSharedPreferences("preferences", MODE_PRIVATE);
        Spinner modes = findViewById(R.id.difficulty);
        modes.setSelection(Difficulty.fromName(preferences.getString(EXTRA_DIFFICULTY, null)).ordinal());
        Switch sound = findViewById(R.id.sound);
        sound.setChecked(preferences.getBoolean(EXTRA_SOUND, true));
        sound.setOnCheckedChangeListener((view, enabled) ->
                preferences.edit().putBoolean(EXTRA_SOUND, enabled).apply());

        findViewById(R.id.start_game).setOnClickListener(view -> {
            Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
            startActivity(new Intent(this, GameActivity.class)
                    .putExtra(EXTRA_DIFFICULTY, difficulty.name())
                    .putExtra(EXTRA_SOUND, sound.isChecked()));
        });
        findViewById(R.id.open_duel).setOnClickListener(view -> {
            Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
            startActivity(new Intent(this, LobbyActivity.class)
                    .putExtra(EXTRA_DIFFICULTY, difficulty.name())
                    .putExtra(EXTRA_SOUND, sound.isChecked()));
        });
        findViewById(R.id.open_scores).setOnClickListener(view -> {
            Difficulty difficulty = Difficulty.values()[modes.getSelectedItemPosition()];
            startActivity(new Intent(this, ScoreBoardActivity.class)
                    .putExtra(EXTRA_DIFFICULTY, difficulty.name()));
        });
    }

    @Override
    protected void onPause() {
        Spinner modes = findViewById(R.id.difficulty);
        getSharedPreferences("preferences", MODE_PRIVATE).edit().putString(EXTRA_DIFFICULTY,
                Difficulty.values()[modes.getSelectedItemPosition()].name()).apply();
        super.onPause();
    }
}
