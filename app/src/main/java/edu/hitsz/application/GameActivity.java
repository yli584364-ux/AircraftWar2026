package edu.hitsz.application;

import android.app.Activity;
import android.app.AlertDialog;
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

public final class GameActivity extends Activity implements BaseGame.Listener, Network.Listener {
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
    private Network.Match match;
    private boolean matchEnded;
    private TextView matchStatus;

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
        if (getIntent().hasExtra(Network.ROOM)) {
            startLobby(state);
            return;
        }
        createBoard();
        if (state != null && state.getInt("finalScore", -1) >= 0) {
            showResult(state.getInt("finalScore"));
        } else if (state != null && state.getBoolean("paused")) {
            showPause();
        }
    }

    private void createBoard() {
        FrameLayout board = findViewById(R.id.game_board);
        game = new BaseGame(this, difficulty, this);
        board.addView(game, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    private void startLobby(Bundle state) {
        matchStatus = findViewById(R.id.match_status);
        matchStatus.setTextSize(16);
        matchStatus.setTextColor(getColor(R.color.teal));
        matchStatus.setText(R.string.duel);
        pauseButton.setText(R.string.exit_match);
        pauseButton.setOnClickListener(view -> confirmExit());
        overlay.setVisibility(View.VISIBLE);
        overlayTitle.setTextSize(23);
        overlayTitle.setText(R.string.connecting);
        primaryAction.setVisibility(View.GONE);
        match = new Network.Match(Network.host(this), Network.settings(this).getString(Network.NAME, ""),
                getIntent().getStringExtra(Network.ROOM), difficulty, this);
        if (state != null) {
            endMatch("对局已结束，请返回菜单重新连接");
            return;
        }
        primaryAction.setText(R.string.ready);
        primaryAction.setOnClickListener(view -> {
            match.ready();
            primaryAction.setEnabled(false);
            primaryAction.setText(R.string.waiting);
        });
        new Thread(match, "AircraftWar-Network").start();
    }

    @Override
    public void progress(int score, int hp) {
        if (match != null) match.report(score, hp);
    }

    @Override
    public void update(Network.Status status) {
        main.post(() -> {
            if (isFinishing() || isDestroyed() || matchEnded) return;
            difficulty = status.level();
            if (!status.result().isEmpty()) {
                endMatch(getString(R.string.duel_end, status.result(), status.myScore(),
                        status.rival(), status.rivalScore()));
                return;
            }
            if (!"PLAY".equals(status.phase())) {
                String rival = status.rival().isEmpty() ? "等待对手加入"
                        : status.rival() + ("READY".equals(status.phase()) ? " 已准备" : " 未准备");
                overlayTitle.setText(getString(R.string.room_title, status.code(), difficulty.displayName, rival));
                primaryAction.setVisibility(View.VISIBLE);
                return;
            }
            if (game == null) {
                overlay.setVisibility(View.GONE);
                createBoard();
                updatePlayback();
            }
            String health = status.rivalHp() > 0 ? "生命 " + status.rivalHp() : "已阵亡";
            matchStatus.setText(getString(R.string.duel_hud, status.rival(),
                    status.rivalScore(), health, status.seconds()));
        });
    }

    @Override
    public void failed(String message) {
        main.post(() -> {
            if (!isFinishing() && !isDestroyed() && !matchEnded) endMatch(message);
        });
    }

    private void endMatch(String message) {
        matchEnded = true;
        match.close();
        updatePlayback();
        matchStatus.setText(R.string.duel);
        overlayTitle.setText(message);
        primaryAction.setVisibility(View.GONE);
        overlay.setVisibility(View.VISIBLE);
        pauseButton.setEnabled(false);
        if (audio != null) {
            audio.stopMusic();
            if (foreground) audio.playEffect(R.raw.game_over);
        }
    }

    private void confirmExit() {
        new AlertDialog.Builder(this).setMessage(R.string.leave_prompt)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.exit_match, (dialog, which) -> finish()).show();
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
    protected void onStop() {
        if (match != null && !matchEnded) endMatch("已离开对局");
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("finalScore", finalScore);
        state.putBoolean("paused", paused);
    }

    @Override
    protected void onDestroy() {
        if (game != null) game.setActive(false);
        if (match != null) match.close();
        main.removeCallbacksAndMessages(null);
        if (audio != null) {
            audio.close();
        }
        super.onDestroy();
    }

    private void updatePlayback() {
        if (game == null) return;
        boolean live = foreground && !paused && finalScore < 0 && !matchEnded;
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
        if (match != null && !matchEnded) {
            confirmExit();
        } else if (paused || finalScore >= 0 || matchEnded) {
            super.onBackPressed();
        } else {
            showPause();
        }
    }

    @Override
    public void play(GameEngine.Effect effect) {
        main.post(() -> {
            if (!foreground || paused || matchEnded || finalScore >= 0 || audio == null) {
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
            if (isFinishing() || matchEnded) return;
            if (match != null) {
                finalScore = score;
                updatePlayback();
                overlayTitle.setText(R.string.duel_out);
                primaryAction.setVisibility(View.GONE);
                overlay.setVisibility(View.VISIBLE);
            } else {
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
