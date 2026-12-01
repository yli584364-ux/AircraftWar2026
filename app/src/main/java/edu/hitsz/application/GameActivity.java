package edu.hitsz.application;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import edu.hitsz.aircraftwar.R;

public final class GameActivity extends Activity implements BaseGame.Listener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Difficulty difficulty;
    private BaseGame game;
    private edu.hitsz.sound.AudioManager audio;
    private LinearLayout overlay;
    private TextView overlayTitle;
    private Button primaryAction;
    private Button pauseButton;
    private boolean foreground;
    private boolean paused;
    private int finalScore = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_game);
        difficulty = Difficulty.fromName(getIntent().getStringExtra(MainActivity.EXTRA_DIFFICULTY));
        if (getIntent().getBooleanExtra(MainActivity.EXTRA_SOUND, true)) {
            setVolumeControlStream(AudioManager.STREAM_MUSIC);
            audio = new edu.hitsz.sound.AudioManager(this);
        }
        overlay = findViewById(R.id.game_overlay);
        overlayTitle = findViewById(R.id.overlay_title);
        primaryAction = findViewById(R.id.overlay_primary);
        pauseButton = findViewById(R.id.pause_game);
        pauseButton.setOnClickListener(view -> showPause());
        findViewById(R.id.leave_game).setOnClickListener(view -> finish());
        FrameLayout board = findViewById(R.id.game_board);
        game = new BaseGame(this, difficulty, this);
        board.addView(game, 0, new FrameLayout.LayoutParams(-1, -1));
        if (state != null && state.getInt("finalScore", -1) >= 0) {
            showResult(state.getInt("finalScore"));
        } else if (state != null && state.getBoolean("paused")) {
            showPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        updatePlayback();
    }

    @Override
    protected void onPause() {
        foreground = false;
        updatePlayback();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("finalScore", finalScore);
        state.putBoolean("paused", paused);
    }

    @Override
    protected void onDestroy() {
        game.setActive(false);
        main.removeCallbacksAndMessages(null);
        if (audio != null) {
            audio.close();
        }
        super.onDestroy();
    }

    private void updatePlayback() {
        boolean live = foreground && !paused && finalScore < 0;
        if (live) {
            if (audio != null) {
                audio.playMusic(game.hasBoss());
            }
            game.setActive(true);
        } else {
            game.setActive(false);
            if (audio != null) {
                audio.pause();
            }
        }
    }

    private void showPause() {
        if (finalScore >= 0) {
            return;
        }
        paused = true;
        overlayTitle.setText(R.string.paused);
        primaryAction.setText(R.string.resume_game);
        primaryAction.setOnClickListener(view -> {
            paused = false;
            overlay.setVisibility(View.GONE);
            pauseButton.setEnabled(true);
            updatePlayback();
        });
        overlay.setVisibility(View.VISIBLE);
        pauseButton.setEnabled(false);
        updatePlayback();
    }

    @Override
    public void onBackPressed() {
        if (paused || finalScore >= 0) {
            super.onBackPressed();
        } else {
            showPause();
        }
    }

    @Override
    public void play(GameEngine.Effect effect) {
        main.post(() -> {
            if (!foreground || paused || finalScore >= 0 || audio == null) {
                return;
            }
            switch (effect) {
                case HIT -> audio.playEffect(R.raw.bullet_hit);
                case SUPPLY -> audio.playEffect(R.raw.get_supply);
                case BOMB -> audio.playEffect(R.raw.bomb_explosion);
                case BOSS_ENTER -> audio.playMusic(true);
                case BOSS_DEFEATED -> audio.playMusic(false);
            }
        });
    }

    @Override
    public void gameOver(int score) {
        main.post(() -> {
            if (!isFinishing()) {
                showResult(score);
                if (foreground && audio != null) {
                    audio.playEffect(R.raw.game_over);
                }
            }
        });
    }

    private void showResult(int score) {
        finalScore = score;
        overlayTitle.setText(getString(R.string.final_score, score));
        primaryAction.setText(R.string.open_scores);
        primaryAction.setOnClickListener(view -> {
            startActivity(new Intent(this, ScoreBoardActivity.class)
                    .putExtra(MainActivity.EXTRA_DIFFICULTY, difficulty.name())
                    .putExtra(ScoreBoardActivity.EXTRA_SCORE, finalScore));
            finish();
        });
        pauseButton.setEnabled(false);
        overlay.setVisibility(View.VISIBLE);
        updatePlayback();
        if (audio != null) {
            audio.stopMusic();
        }
    }
}
