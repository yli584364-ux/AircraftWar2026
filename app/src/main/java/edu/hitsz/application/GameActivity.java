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

/**
 * 协调单机与联机的页面状态，接收 BaseGame 的游戏事件和 Network.Match 的对战回复。
 * 绘制线程推进一局游戏，网络线程等待服务器响应，控件与音频操作统一交给主线程。
 */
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
    // -1 表示本机仍未结算，0 也是有效成绩。联机时本人阵亡与整场结束由两个变量分别表示。
    private int finalScore = -1;
    private Network.Match match;
    private boolean matchEnded;
    private TextView matchStatus;

    /**
     * 读取主菜单传来的难度和声音开关，绑定画面上层的暂停、结算和返回按钮。
     * 联机先等待服务端开局；单机立即建立游戏画面，再按保存状态恢复暂停或结算提示。
     */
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
        // 创建房间时 ROOM 的值为空串，但键依然存在，所以要判断参数是否存在。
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

    /** 为本局创建一个 BaseGame，并把它插到容器底层，使暂停和结算控件始终能覆盖画面。 */
    private void createBoard() {
        FrameLayout board = findViewById(R.id.game_board);
        game = new BaseGame(this, difficulty, this);
        board.addView(game, 0, new FrameLayout.LayoutParams(-1, -1));
    }

    /**
     * 把游戏页切换到房间等待状态，创建一个管理连接的 Match，并启动网络线程。
     * @param state 系统重建页面时传入的旧状态。已有连接无法从这里恢复，需要重新入房。
     */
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
        // 旧连接绑定着服务端席位。页面重建后直接重放创建请求可能产生另一个房间。
        if (state != null) {
            endMatch("对局已结束，请返回菜单重新连接");
            return;
        }
        primaryAction.setText(R.string.ready);
        // 点击只设置准备标志，下一轮网络请求负责发送。禁用按钮表示本方已经确认。
        primaryAction.setOnClickListener(view -> {
            match.ready();
            primaryAction.setEnabled(false);
            primaryAction.setText(R.string.waiting);
        });
        new Thread(match, "AircraftWar-Network").start();
    }

    /**
     * 由 BaseGame 在每帧更新后调用。联机时发布本机得分和生命值，供网络线程下次取用。
     * 此回调运行在绘制线程，耗时的 Socket 收发由 Match.run 负责。
     */
    @Override
    public void progress(int score, int hp) {
        if (match != null) match.report(score, hp);
    }

    /**
     * 网络线程收到新状态时调用，交给主线程处理等待、开局、对手信息与最终结果。
     * @param status 服务端返回的本轮状态，包含房主指定的难度和从本方视角看到的比分。
     */
    @Override
    public void update(Network.Status status) {
        main.post(() -> {
            // 消息排队期间页面可能已经退出或结算，迟到的消息不能再次开局。
            if (isFinishing() || isDestroyed() || matchEnded) return;
            difficulty = status.level();
            // 服务端结算时 phase 仍可能是 PLAY，所以先判断结果串，再处理游戏阶段。
            if (!status.result().isEmpty()) {
                endMatch(getString(R.string.duel_end, status.result(), status.myScore(),
                        status.rival(), status.rivalScore()));
                return;
            }
            // 开局前 READY 描述的是对手是否准备。本方准备按钮在点击时单独更新。
            if (!"PLAY".equals(status.phase())) {
                String rival = status.rival().isEmpty() ? "等待对手加入"
                        : status.rival() + ("READY".equals(status.phase()) ? " 已准备" : " 未准备");
                overlayTitle.setText(getString(R.string.room_title, status.code(), difficulty.displayName, rival));
                primaryAction.setVisibility(View.VISIBLE);
                return;
            }
            // 对战期间每轮都可能收到 PLAY。仅在第一轮创建画面，避免每次刷新都重置本局。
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

    /** 网络线程报告入房失败或连接中断时，将可读的原因送回仍有效的页面。 */
    @Override
    public void failed(String message) {
        main.post(() -> {
            if (!isFinishing() && !isDestroyed() && !matchEnded) endMatch(message);
        });
    }

    /**
     * 在主线程结束联机流程，关闭连接、停止游戏和背景音乐，并展示结算或异常原因。
     * @param message 正常结算时包含胜负和双方成绩，连接失败时显示失败原因。
     */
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

    /** 在玩家主动退出对战前显示确认框。确认后结束页面，离开流程会关闭当前连接。 */
    private void confirmExit() {
        new AlertDialog.Builder(this).setMessage(R.string.leave_prompt)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.exit_match, (dialog, which) -> finish()).show();
    }

    /** 页面恢复交互时标记进入前台，再根据暂停、阵亡和结算状态决定是否恢复游戏。 */
    @Override
    protected void onResume() {
        super.onResume();
        foreground = true;
        updatePlayback();
    }

    /** 失去前台焦点时暂停绘制和声音。短暂失焦后重新进入页面仍可根据原状态恢复。 */
    @Override
    protected void onPause() {
        foreground = false;
        updatePlayback();
        super.onPause();
    }

    /** 页面完全不可见时结束仍在进行的联机会话，服务端在连接关闭后处理玩家离开。 */
    @Override
    protected void onStop() {
        if (match != null && !matchEnded) endMatch("已离开对局");
        super.onStop();
    }

    /** 保存本机最终分数和手动暂停标志，供页面重建时恢复提示层。此处仅保存这两个状态。 */
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("finalScore", finalScore);
        state.putBoolean("paused", paused);
    }

    /**
     * 页面销毁时回收绘制线程、对战连接、待执行的主线程消息和音频对象。
     * 等待入房时可能还未创建画面，关闭声音时也不会创建音频管理器。
     */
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

    /**
     * 统一判断当前是否应运行本局。只有前台、未暂停、本人未阵亡且对战尚未结束时才运行。
     * 恢复时根据当前场上是否有 Boss 选择背景乐，停止时保留单机对局的引擎状态。
     */
    private void updatePlayback() {
        // 等待房间期间还没有 BaseGame，收到首个 PLAY 后再进入启动流程。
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

    /** 暂停尚未结束的单机游戏，复用浮层提供继续和返回菜单两种操作。 */
    private void showPause() {
        if (finalScore >= 0) {
            return;
        }
        paused = true;
        overlayTitle.setText(R.string.paused);
        primaryAction.setText(R.string.resume_game);
        // 继续时复用已有画面与引擎，恢复之前的分数、敌机位置和射击状态。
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

    /** 处理系统返回键。联机中要求确认退出，单机进行中先暂停，已暂停或结算时退出页面。 */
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

    /**
     * 将引擎发出的命中、拾取、爆炸和 Boss 事件转换成主线程上的音效或背景乐切换。
     * 如果事件送达时游戏已经暂停、结束或进入后台，就忽略这次播放请求。
     */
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

    /**
     * 本机生命归零时由绘制线程通知。主线程在单机模式显示最终成绩，在联机模式等待裁决。
     * @param score 本机阵亡帧已完成碰撞与奖励处理后的累计得分。
     */
    @Override
    public void gameOver(int score) {
        main.post(() -> {
            if (isFinishing() || matchEnded) return;
            if (match != null) {
                // 本人阵亡只停本地游戏，保留 Match 继续接收对方成绩。关闭连接会被判为退出。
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

    /**
     * 展示单机结算浮层，关闭暂停入口并停止背景音乐。
     * 点击排行榜时把难度和最终得分传给 ScoreBoardActivity，由该页询问玩家是否保存。
     */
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
